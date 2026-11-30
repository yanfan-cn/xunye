package io.legado.app.model.translation

import android.os.Build
import io.github.yinvoker.foxlet.Foxlet
import io.github.yinvoker.foxlet.FoxletConfig
import io.github.yinvoker.foxlet.LanguagePair
import io.github.yinvoker.foxlet.ModelSource
import io.github.yinvoker.foxlet.ModelsConfig
import io.github.yinvoker.foxlet.TextFormat
import io.github.yinvoker.foxlet.Threading
import io.github.yinvoker.foxlet.TranslationConfig
import io.github.yinvoker.foxlet.UnsupportedLanguagePairException
import io.github.yinvoker.foxlet.Workload
import io.legado.app.R
import io.legado.app.domain.model.TranslationConstants
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import splitties.init.appCtx

/**
 * SPEC-251/254: process-wide Foxlet (Bergamot) client.
 * Models download on first use; Bergamot path keeps text on-device.
 * SPEC-254: richer TranslationConfig, Plain format, batch pivot, stronger lang guess.
 * SPEC-273: Foxlet requires API 28; the system-WebView line runs on Android 8, where
 * every entry point must fail fast without loading the native library.
 */
object FoxletTranslateClient {

    private val mutex = Mutex()
    @Volatile
    private var client: Foxlet? = null

    suspend fun get(): Foxlet = mutex.withLock {
        check(TranslationConstants.isBergamotSupported(Build.VERSION.SDK_INT)) {
            appCtx.getString(R.string.x_translation_requires_android9)
        }
        client ?: Foxlet.create(
            appCtx,
            FoxletConfig(
                models = ModelsConfig(source = ModelSource.Mozilla),
                translation = TranslationConfig(
                    threading = Threading.Auto(Workload.BATCH),
                    // Larger mini-batches + prefix table → better sentence splits.
                    miniBatchWords = 1024,
                    cacheSize = 2048,
                    nonbreakingPrefixes = true,
                ),
            ),
        ).also { client = it }
    }

    suspend fun translateText(
        text: String,
        sourceAppLang: String,
        targetAppLang: String,
        onStatus: ((String) -> Unit)? = null,
    ): String {
        if (text.isBlank()) return text
        return translateBatch(listOf(text), sourceAppLang, targetAppLang, onStatus).first()
    }

    suspend fun translateBatch(
        texts: List<String>,
        sourceAppLang: String,
        targetAppLang: String,
        onStatus: ((String) -> Unit)? = null,
    ): List<String> {
        if (texts.isEmpty()) return texts
        val source = TranslationLang.toFoxletTag(sourceAppLang)
        val target = TranslationLang.toFoxletTag(targetAppLang)
        if (source.equals(target, ignoreCase = true)) return texts
        val foxlet = get()
        return try {
            onStatus?.invoke(appCtx.getString(R.string.x_translation_prepare_model, source, target))
            val model = foxlet.models.prepare(LanguagePair(source, target))
            foxlet.translator.translate(texts, model, TextFormat.Plain)
        } catch (e: UnsupportedLanguagePairException) {
            if (source == "en" || target == "en") throw e
            onStatus?.invoke(appCtx.getString(R.string.x_translation_prepare_pivot, source, target))
            val first = foxlet.models.prepare(LanguagePair(source, "en"))
            val second = foxlet.models.prepare(LanguagePair("en", target))
            // SPEC-254: batch pivot keeps list alignment and is faster than per-line.
            foxlet.translator.translatePivot(texts, first, second, TextFormat.Plain)
        }
    }
}
