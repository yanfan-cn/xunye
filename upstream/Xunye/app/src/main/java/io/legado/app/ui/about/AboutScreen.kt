package io.legado.app.ui.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.constant.AppConst.appInfo
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.AppScaffold
import io.legado.app.ui.widget.components.SettingItemWithDivider
import io.legado.app.ui.widget.components.SplicedColumnGroup
import io.legado.app.ui.widget.components.card.TextCard
import io.legado.app.ui.widget.components.log.CrashLogSheet
import io.legado.app.ui.widget.components.settingItem.SettingItem
import io.legado.app.ui.widget.components.text.AppText
import io.legado.app.ui.widget.components.topbar.GlassMediumFlexibleTopAppBar
import io.legado.app.ui.widget.components.topbar.GlassTopAppBarDefaults
import io.legado.app.ui.widget.components.topbar.TopBarNavigationButton
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AboutScreen(
    state: AboutUiState,
    onIntent: (AboutIntent) -> Unit,
    onBack: () -> Unit = {},
    versionName: String = appInfo.versionName,
) {
    MaterialAboutScreen(
            state = state,
            onIntent = onIntent,
            onBack = onBack,
            versionName = versionName,
        )

    AboutOverlays(
        state = state,
        onIntent = onIntent,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MaterialAboutScreen(
    state: AboutUiState,
    onIntent: (AboutIntent) -> Unit,
    onBack: () -> Unit,
    versionName: String,
) {
    val scrollBehavior = GlassTopAppBarDefaults.defaultScrollBehavior()
    val privacyPolicyTitle = stringResource(R.string.about_privacy_policy_title)
    val licenseTitle = stringResource(R.string.about_license_title)
    val disclaimerTitle = stringResource(R.string.about_disclaimer_title)
    val contributorsUrl = stringResource(R.string.contributors_url)

    AppScaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            GlassMediumFlexibleTopAppBar(
                title = stringResource(R.string.about),
                navigationIcon = {
                    TopBarNavigationButton(onClick = onBack)
                },
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            // Logo already includes navy rounded plate; no cream backing.
            Image(
                painter = painterResource(R.drawable.ic_launcher),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .size(120.dp)
                    .align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(24.dp)),
            )
            TextCard(
                text = versionName,
                cornerRadius = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentWidth(Alignment.CenterHorizontally)
                    .padding(top = 12.dp, bottom = 4.dp),
            )
            AppText(
                text = stringResource(R.string.about_description),
                style = LegadoTheme.typography.bodyLarge,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 0.dp)
                    .padding(bottom = 12.dp),
            )

            // SPEC-281 R2: public profiles live below the legal/settings rows.
            SplicedColumnGroup(
                modifier = Modifier.padding(horizontal = 16.dp),
                title = ""
            ) {
                SettingItemWithDivider {
                    SettingItem(
                        title = stringResource(R.string.contributors),
                        onClick = { onIntent(AboutIntent.OpenUrl(contributorsUrl)) }
                    )
                }
                SettingItemWithDivider {
                    SettingItem(
                        title = stringResource(R.string.privacy_policy),
                        onClick = {
                            onIntent(
                                AboutIntent.ShowMdFile(
                                    privacyPolicyTitle,
                                    "privacyPolicy.md"
                                )
                            )
                        }
                    )
                }
                SettingItemWithDivider {
                    SettingItem(
                        title = stringResource(R.string.license),
                        onClick = { onIntent(AboutIntent.ShowMdFile(licenseTitle, "LICENSE.md")) }
                    )
                }
                SettingItemWithDivider {
                    SettingItem(
                        title = stringResource(R.string.disclaimer),
                        onClick = { onIntent(AboutIntent.ShowMdFile(disclaimerTitle, "disclaimer.md")) }
                    )
                }
            }

            // SPEC-281 R2: public profiles are the last content row.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(
                    20.dp,
                    Alignment.CenterHorizontally,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AboutSocialPlatform.entries.forEach { platform ->
                    SocialIconButton(platform) {
                        onIntent(AboutIntent.OpenSocial(platform))
                    }
                }
            }
        }
    }
}

@Composable
private fun SocialIconButton(
    platform: AboutSocialPlatform,
    onClick: () -> Unit,
) {
    val label = stringResource(platform.labelRes)
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(platform.iconRes),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape),
        )
    }
}

@Composable
private fun AboutOverlays(
    state: AboutUiState,
    onIntent: (AboutIntent) -> Unit,
) {
    val currentSheet = state.sheet
    var renderedSheet by remember { mutableStateOf<AboutSheet>(AboutSheet.None) }
    LaunchedEffect(currentSheet) {
        if (currentSheet is AboutSheet.None) {
            delay(300)
            renderedSheet = AboutSheet.None
        } else {
            renderedSheet = currentSheet
        }
    }

    when (val sheet = renderedSheet) {
        is AboutSheet.None -> Unit
        is AboutSheet.Markdown -> MarkdownSheet(
            show = currentSheet is AboutSheet.Markdown,
            title = sheet.title,
            content = sheet.content,
            onDismissRequest = { onIntent(AboutIntent.DismissSheet) },
        )

        is AboutSheet.CrashLogs -> CrashLogSheet(
            show = currentSheet is AboutSheet.CrashLogs,
            logFiles = state.crashLogFiles,
            onDismissRequest = { onIntent(AboutIntent.DismissSheet) },
            onReadFile = { onIntent(AboutIntent.ReadCrashFile(it)) },
            onClear = { onIntent(AboutIntent.ClearCrashLogs) },
        )
    }
}
