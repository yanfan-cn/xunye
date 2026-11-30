package io.legado.app.ui.browser.video

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import io.legado.app.R
import io.legado.app.browser.engine.BrowserDownloadPaths
import io.legado.app.utils.ImageSaveUtils
import splitties.init.appCtx
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * SPEC-136/147/283: capture one video frame into the system gallery.
 *
 * PixelCopy scales the Surface buffer into the destination bitmap. ExoMedia keeps
 * the SurfaceView at screen size and corrects the display with view scale, so a
 * screen-sized destination would bake in that stretch. The destination is therefore
 * the current video's encoded geometry; rotation is applied afterwards.
 */
object BrowserVideoCapture {

    private const val MAX_EDGE_PX = 2560
    private const val JPEG_QUALITY = 92

    fun captureToPictures(
        root: View,
        @Suppress("UNUSED_PARAMETER") titleHint: String,
        captureWidth: Int,
        captureHeight: Int,
        rotationDegrees: Int = 0,
        onDone: (Result<Unit>) -> Unit,
    ) {
        fun finish(result: Result<Unit>) {
            Handler(Looper.getMainLooper()).post { onDone(result) }
        }
        val target = fitWithin(captureWidth, captureHeight, MAX_EDGE_PX)
        if (target == null) {
            finish(Result.failure(IllegalStateException(
                appCtx.getString(R.string.x_browser_d_capture_no_ratio),
            )))
            return
        }
        tryCapture(root, target.first, target.second) { bitmap ->
            if (bitmap == null) {
                finish(Result.failure(IllegalStateException(
                    appCtx.getString(R.string.x_browser_d_capture_failed),
                )))
                return@tryCapture
            }
            val rotated = rotate(bitmap, rotationDegrees)
            Thread {
                val result = runCatching {
                    val bytes = ByteArrayOutputStream().use { out ->
                        check(rotated.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                            "jpeg compress failed"
                        }
                        out.toByteArray()
                    }
                    check(
                        ImageSaveUtils.saveImageToGallery(
                            context = appCtx,
                            byteArray = bytes,
                            prefix = "shot_",
                            folderName = BrowserDownloadPaths.FOLDER_NAME,
                        ),
                    ) { "MediaStore insert failed" }
                }
                rotated.recycle()
                finish(result)
            }.start()
        }
    }

    /** Preserve aspect ratio and cap the long edge to avoid 4K bitmap peaks. */
    internal fun fitWithin(width: Int, height: Int, maxEdge: Int): Pair<Int, Int>? {
        if (width <= 0 || height <= 0 || maxEdge <= 0) return null
        val longEdge = maxOf(width, height)
        if (longEdge <= maxEdge) return width to height
        val scale = maxEdge.toDouble() / longEdge
        return (width * scale).roundToInt().coerceAtLeast(1) to
            (height * scale).roundToInt().coerceAtLeast(1)
    }

    private fun rotate(bitmap: Bitmap, degrees: Int): Bitmap {
        val normalized = ((degrees % 360) + 360) % 360
        if (normalized == 0) return bitmap
        val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) bitmap.recycle()
        return rotated
    }

    private fun tryCapture(root: View, width: Int, height: Int, done: (Bitmap?) -> Unit) {
        val texture = findChild<TextureView>(root)
        if (texture != null) {
            val raw = texture.bitmap ?: run {
                done(null)
                return
            }
            done(scaleTo(raw, width, height))
            return
        }
        val surface = findChild<SurfaceView>(root)
        if (surface != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
                PixelCopy.request(surface, bitmap, { result ->
                    if (result == PixelCopy.SUCCESS) {
                        done(bitmap)
                    } else {
                        bitmap.recycle()
                        done(null)
                    }
                }, Handler(Looper.getMainLooper()))
            } catch (_: Throwable) {
                bitmap.recycle()
                done(drawFallback(root, width, height))
            }
            return
        }
        done(drawFallback(root, width, height))
    }

    private fun drawFallback(view: View, width: Int, height: Int): Bitmap? {
        if (view.width <= 0 || view.height <= 0) return null
        return runCatching {
            val raw = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(raw))
            scaleTo(raw, width, height)
        }.getOrNull()
    }

    private fun scaleTo(source: Bitmap, width: Int, height: Int): Bitmap {
        if (source.width == width && source.height == height) return source
        val scaled = Bitmap.createScaledBitmap(source, width, height, true)
        if (scaled != source) source.recycle()
        return scaled
    }

    private fun <T : View> findChild(root: View, clazz: Class<T>): T? {
        if (clazz.isInstance(root)) {
            @Suppress("UNCHECKED_CAST")
            return root as T
        }
        if (root !is ViewGroup) return null
        for (i in 0 until root.childCount) {
            findChild(root.getChildAt(i), clazz)?.let { return it }
        }
        return null
    }

    private inline fun <reified T : View> findChild(root: View): T? =
        findChild(root, T::class.java)
}
