package io.legado.app.ui.browser

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.browser.engine.BrowserScrollIndicatorPolicy

private val TrackWidth = 16.dp
private val ThumbHeight = 44.dp
private val ThumbCorner = 8.dp
private val ThumbColor = Color(0xFFBFBFBF)
private const val ThumbAlpha = 0.45f

/**
 * SPEC-280 R2: UI state lives outside BrowserSessionScreen so a scroll sample
 * only invalidates the handle subtree, never the whole browser page.
 */
@Stable
class BrowserScrollIndicatorState {
    var fraction by mutableFloatStateOf(0f)
    var visible by mutableStateOf(false)
    var dragging by mutableStateOf(false)
}

/**
 * SPEC-280: a 16dp x 44dp thumb on a full-height invisible track.
 *
 * [fraction] changes are read in [graphicsLayer] and animated by [Animatable],
 * so samples do not trigger layout/recomposition of the parent screen. The
 * drag target is absolute; the host coalesces it to one JS call per frame.
 */
@Composable
fun BrowserScrollIndicator(
    state: BrowserScrollIndicatorState,
    enabled: Boolean,
    onDragFraction: (Float) -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val thumbPx = with(density) { ThumbHeight.toPx() }
    var trackPx by remember { mutableFloatStateOf(0f) }
    val animatedFraction = remember { Animatable(0f) }
    val description = stringResource(R.string.x_browser_b_scroll_handle)
    val visible = enabled && state.visible
    val targetFraction = state.fraction.coerceIn(0f, 1f)

    // Appearing must snap to the live page position; otherwise the thumb
    // would animate from its previous (possibly stale) position.
    LaunchedEffect(visible) {
        if (visible) animatedFraction.snapTo(targetFraction)
    }
    LaunchedEffect(targetFraction, state.dragging, visible) {
        if (!visible) return@LaunchedEffect
        if (state.dragging) {
            animatedFraction.snapTo(targetFraction)
        } else {
            // Bridge ~30fps samples into 60fps rendering without a visual jump.
            animatedFraction.animateTo(
                targetValue = targetFraction,
                animationSpec = tween(durationMillis = 48, easing = LinearEasing),
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(TrackWidth)
            .onSizeChanged { trackPx = it.height.toFloat() }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.TopCenter,
    ) {
        val dragModifier = if (visible) {
            Modifier.pointerInput(Unit) {
                var startFraction = 0f
                var draggedPx = 0f
                detectDragGestures(
                    onDragStart = {
                        startFraction = state.fraction.coerceIn(0f, 1f)
                        draggedPx = 0f
                        onDragStart()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        draggedPx += dragAmount.y
                        onDragFraction(
                            BrowserScrollIndicatorPolicy.dragFraction(
                                startFraction = startFraction,
                                dragDistancePx = draggedPx,
                                draggableTrackPx = trackPx - thumbPx,
                            ),
                        )
                    },
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragEnd,
                )
            }
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                // GPU translation: does not relayout the browser page per sample.
                .graphicsLayer {
                    val travel = (trackPx - thumbPx).coerceAtLeast(0f)
                    translationY = travel * animatedFraction.value
                }
                .then(dragModifier),
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(animationSpec = tween(140)),
                exit = fadeOut(animationSpec = tween(220)),
            ) {
                Box(
                    modifier = Modifier
                        .width(TrackWidth)
                        .height(ThumbHeight)
                        .clip(RoundedCornerShape(ThumbCorner))
                        .background(ThumbColor.copy(alpha = ThumbAlpha)),
                )
            }
        }
    }
}
