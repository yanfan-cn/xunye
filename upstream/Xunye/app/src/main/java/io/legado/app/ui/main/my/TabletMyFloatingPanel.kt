package io.legado.app.ui.main.my

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import io.legado.app.browser.engine.BrowserTabThumbnailStore
import io.legado.app.ui.browser.TabletBrowserLayout
import io.legado.app.ui.theme.LegadoTheme
import kotlinx.coroutines.delay

// Material 3 EmphasizedDecelerate / EmphasizedAccelerate.
private val MyPanelEnterEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val MyPanelExitEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

/**
 * SPEC-286: tablet "My" as a left floating panel instead of a full pager page.
 * SPEC-289: same width as the toolbox (40% of the tablet long edge), content-sized height,
 * and top starts below the browser chrome (or below the status bar when chrome is hidden).
 * SPEC-290: no scrim — short left slide + fade, shadow + hairline instead.
 */
@Composable
fun TabletMyFloatingPanel(
    show: Boolean,
    onDismiss: () -> Unit,
    topInset: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    var composed by remember { mutableStateOf(show) }
    var contentVisible by remember { mutableStateOf(show) }
    var exiting by remember { mutableStateOf(false) }

    LaunchedEffect(show) {
        if (show) {
            composed = true
            exiting = false
            contentVisible = true
        } else if (composed) {
            exiting = true
            contentVisible = false
        }
    }
    LaunchedEffect(exiting) {
        if (exiting) {
            delay(300)
            composed = false
        }
    }
    if (!composed) return

    DisposableEffect(Unit) {
        BrowserTabThumbnailStore.beginCaptureOverlay()
        onDispose { BrowserTabThumbnailStore.endCaptureOverlay() }
    }

    val scheme = LegadoTheme.colorScheme
    val panelShape = RoundedCornerShape(24.dp)
    BackHandler(onBack = onDismiss)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        // SPEC-290: remove the platform dialog dim as well as our own scrim.
        val dialogView = LocalView.current
        LaunchedEffect(dialogView) {
            (dialogView.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onDismiss),
        ) {
            val configuration = LocalConfiguration.current
            val panelWidth = TabletBrowserLayout.tabletPanelWidthDp(
                screenWidthDp = configuration.screenWidthDp,
                screenHeightDp = configuration.screenHeightDp,
            )
            AnimatedVisibility(
                visible = contentVisible,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .windowInsetsPadding(
                        WindowInsets.statusBars.union(WindowInsets.navigationBars),
                    )
                    .padding(start = 16.dp, top = 16.dp + topInset, bottom = 16.dp),
                enter = fadeIn(tween(180)) + slideInHorizontally(
                    animationSpec = tween(220, easing = MyPanelEnterEasing),
                    initialOffsetX = { -it / 4 },
                ),
                exit = fadeOut(tween(140)) + slideOutHorizontally(
                    animationSpec = tween(180, easing = MyPanelExitEasing),
                    targetOffsetX = { -it / 4 },
                ),
            ) {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopStart,
                ) {
                    Box(
                        modifier = Modifier
                            .width(panelWidth.coerceAtMost(maxWidth))
                            .heightIn(max = maxHeight)
                            // SPEC-290: no scrim — shadow + hairline instead.
                            .shadow(
                                elevation = 8.dp,
                                shape = panelShape,
                                ambientColor = Color.Transparent,
                                spotColor = scheme.scrim.copy(alpha = 0.30f),
                            )
                            .clip(panelShape)
                            .background(scheme.surface)
                            .border(
                                width = 1.dp,
                                color = scheme.outlineVariant.copy(alpha = 0.55f),
                                shape = panelShape,
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {},
                    ) {
                        content()
                    }
                }
            }
        }
    }
}
