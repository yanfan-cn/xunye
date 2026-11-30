package io.legado.app.ui.config.translation

import android.os.Build
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.domain.model.TranslationConstants
import io.legado.app.ui.theme.adaptiveContentPadding
import io.legado.app.ui.widget.components.AppScaffold
import io.legado.app.ui.widget.components.SplicedColumnGroup
import io.legado.app.ui.widget.components.settingItem.ClickableSettingItem
import io.legado.app.ui.widget.components.settingItem.DropdownListSettingItem
import io.legado.app.ui.widget.components.settingItem.SliderSettingItem
import io.legado.app.ui.widget.components.settingItem.SwitchSettingItem
import io.legado.app.ui.widget.components.topbar.GlassMediumFlexibleTopAppBar
import io.legado.app.ui.widget.components.topbar.GlassTopAppBarDefaults
import io.legado.app.ui.widget.components.topbar.TopBarNavigationButton
import org.koin.androidx.compose.koinViewModel

@Composable
fun TranslationConfigRouteScreen(
    onBackClick: () -> Unit,
    onNavigateToAi: () -> Unit,
    viewModel: TranslationConfigViewModel = koinViewModel(),
) {
    TranslationConfigScreen(
        state = viewModel.uiState.collectAsStateWithLifecycle().value,
        onIntent = viewModel::onIntent,
        onBackClick = onBackClick,
        onNavigateToAi = onNavigateToAi,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslationConfigScreen(
    state: TranslationConfigUiState,
    onIntent: (TranslationConfigIntent) -> Unit,
    onBackClick: () -> Unit,
    onNavigateToAi: () -> Unit,
) {
    val settings = state.settings
    val providerEntries = TranslationConstants.providerEntries(Build.VERSION.SDK_INT)
    // SPEC-274: provider / target-language labels come from resources so English users see English.
    val providerLabels = providerEntries.map { (value, fallback) ->
        when (value) {
            TranslationConstants.PROVIDER_BERGAMOT -> stringResource(R.string.x_translation_provider_bergamot)
            TranslationConstants.PROVIDER_APP_AI -> stringResource(R.string.x_translation_provider_app_ai)
            else -> fallback
        }
    }
    val targetLanguageLabels = TranslationConstants.targetLanguages.map { (code, fallback) ->
        if (code == "zh") stringResource(R.string.x_translation_lang_zh_simplified) else fallback
    }
    val scrollBehavior = GlassTopAppBarDefaults.defaultScrollBehavior()
    AppScaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            GlassMediumFlexibleTopAppBar(
                title = stringResource(R.string.translation_config),
                scrollBehavior = scrollBehavior,
                navigationIcon = { TopBarNavigationButton(onClick = onBackClick) },
            )
        },
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = adaptiveContentPadding(
                top = paddingValues.calculateTopPadding(),
                bottom = 120.dp,
            ),
        ) {
            item {
                SplicedColumnGroup(title = stringResource(R.string.translation_provider)) {
                    DropdownListSettingItem(
                        title = stringResource(R.string.llm_provider),
                        selectedValue = settings.provider,
                        displayEntries = providerLabels.toTypedArray(),
                        entryValues = providerEntries.map { it.first }.toTypedArray(),
                        onValueChange = { onIntent(TranslationConfigIntent.SetProvider(it)) },
                    )
                }
            }
            if (!TranslationConstants.isBergamotSupported(Build.VERSION.SDK_INT)) {
                item {
                    Text(
                        text = stringResource(R.string.x_settings_bergamot_unsupported),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            item {
                SplicedColumnGroup(title = stringResource(R.string.translation_options)) {
                    DropdownListSettingItem(
                        title = stringResource(R.string.llm_target_language),
                        selectedValue = settings.targetLanguage,
                        displayEntries = targetLanguageLabels.toTypedArray(),
                        entryValues = TranslationConstants.targetLanguages.map { it.first }.toTypedArray(),
                        onValueChange = { onIntent(TranslationConfigIntent.SetTargetLanguage(it)) },
                    )
                    SwitchSettingItem(
                        title = stringResource(R.string.x_settings_webpage_auto_translate),
                        description = stringResource(R.string.x_settings_webpage_auto_translate_desc),
                        checked = settings.autoTranslateWebpage,
                        onCheckedChange = {
                            onIntent(TranslationConfigIntent.SetAutoTranslateWebpage(it))
                        },
                    )
                    SwitchSettingItem(
                        title = stringResource(R.string.x_settings_reader_fulltext_auto_translate),
                        description = stringResource(R.string.x_settings_reader_fulltext_auto_translate_desc),
                        checked = settings.autoTranslateJingdu,
                        onCheckedChange = {
                            onIntent(TranslationConfigIntent.SetAutoTranslateJingdu(it))
                        },
                    )
                    SliderSettingItem(
                        title = stringResource(R.string.llm_max_chars_per_chunk),
                        value = settings.maxCharsPerChunk.toFloat(),
                        defaultValue = 10000f,
                        valueRange = 1000f..10000f,
                        steps = 17,
                        onValueChange = {
                            onIntent(TranslationConfigIntent.SetMaxCharsPerChunk(it.toInt()))
                        },
                    )
                }
            }
            if (settings.provider == TranslationConstants.PROVIDER_APP_AI) {
                item {
                    SplicedColumnGroup(title = stringResource(R.string.ai_config)) {
                        ClickableSettingItem(
                            title = stringResource(R.string.translation_app_ai_provider),
                            description = stringResource(R.string.translation_app_ai_provider_summary),
                            onClick = onNavigateToAi,
                        )
                    }
                }
            }
        }
    }
}
