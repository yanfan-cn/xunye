package io.legado.app.feature.onboarding

import androidx.compose.runtime.Stable
import io.legado.app.domain.model.settings.ThemeSettings

/**
 * SPEC-223: two-page onboarding — privacy + features, then personalize.
 */
@Stable
data class OnboardingUiState(
    val page: Int = 0,
    val pageCount: Int = 2,
    val privacyPolicy: String = "",
    val featuresIntro: String = "",
    val theme: ThemeSettings = ThemeSettings(),
    val themeMode: String = "0",
    // SPEC-275: 引导第一页左下角的语言入口；auto/zh/tw/en。
    val language: String = "auto",
)

sealed interface OnboardingIntent {
    data object Next : OnboardingIntent
    data object Prev : OnboardingIntent
    data class SelectTheme(val value: String) : OnboardingIntent
    data class SetThemeMode(val value: String) : OnboardingIntent
    data class SetPureBlack(val enabled: Boolean) : OnboardingIntent
    data class SetLiquidGlass(val enabled: Boolean) : OnboardingIntent
    data class SetLanguage(val value: String) : OnboardingIntent
}

sealed interface OnboardingEffect {
    data object NavigateHome : OnboardingEffect
    data object Finish : OnboardingEffect
    data object ApplyDayNight : OnboardingEffect
    data class ShowToast(val resId: Int) : OnboardingEffect
}
