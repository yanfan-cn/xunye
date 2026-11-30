package io.legado.app.ui.browser

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.browser.engine.BrowseStore
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.AppScaffold
import io.legado.app.ui.widget.components.icon.Symbols
import io.legado.app.ui.widget.components.topbar.TopBarActionButton
import io.legado.app.ui.widget.components.topbar.TopBarNavigationButton
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import splitties.init.appCtx

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BrowserHistoryScreen(
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    /** SPEC-082: open clear-browsing-data page (replaces instant clear dialog). */
    onOpenClearData: () -> Unit = {},
    /** SPEC-238: 平板侧栏内已处于浏览器 chrome 下方，不再吃 statusBars inset。 */
    inSidePanel: Boolean = false,
) {
    BrowserTheme {
        BrowserHistoryBody(
            onBack = onBack,
            onOpenUrl = onOpenUrl,
            onOpenClearData = onOpenClearData,
            inSidePanel = inSidePanel,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BrowserHistoryBody(
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenClearData: () -> Unit,
    inSidePanel: Boolean,
) {
    val context = LocalContext.current
    val store = remember { BrowseStore(context) }
    var items by remember { mutableStateOf(store.history()) }
    var query by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<BrowseStore.Entry?>(null) }
    val scheme = LegadoTheme.colorScheme
    // SPEC-274: 日期分组按当前应用语言格式化（中文「2026年1月1日 星期四」，其他语言英文）。
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val dayFmt = remember(locale) {
        val pattern = if (locale.language == Locale.CHINESE.language) {
            "yyyy年M月d日 EEEE"
        } else {
            "EEEE, MMM d, yyyy"
        }
        SimpleDateFormat(pattern, locale)
    }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    fun reload() {
        items = store.history()
    }

    val filtered = remember(items, query) {
        val q = query.trim()
        if (q.isEmpty()) items
        else items.filter {
            it.title.contains(q, true) || it.url.contains(q, true)
        }
    }
    val groups = remember(filtered) { groupHistoryByDay(filtered, dayFmt) }

    AppScaffold(
        topBar = {
            // SPEC-127: top bar content row = TopBarHeight (54dp); was 32dp in SPEC-121.
            val scheme = LegadoTheme.colorScheme
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(scheme.surface)
                    // SPEC-238: 平板侧栏已在浏览器 chrome 下方，statusBars 避让只留给手机全屏。
                    .then(
                        if (inSidePanel) Modifier
                        else Modifier.windowInsetsPadding(WindowInsets.statusBars),
                    ),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(BrowserUiTokens.TopBarHeight)
                        .padding(end = BrowserUiTokens.PagePaddingH),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TopBarNavigationButton(onClick = onBack)
                    Text(
                        stringResource(R.string.x_browser_a_history_desc),
                        Modifier.weight(1f),
                        color = scheme.onSurface,
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                    TopBarActionButton(
                        onClick = onOpenClearData,
                        symbol = Symbols.DeleteSweep,
                        contentDescription = stringResource(R.string.x_browser_clear_title),
                    )
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            BrowserListSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.x_browser_c_search_history),
            )
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.x_browser_c_no_history), color = scheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    groups.forEach { (dayLabel, entries) ->
                        item(key = "h-$dayLabel") {
                            Text(
                                dayLabel,
                                modifier = Modifier.padding(
                                    horizontal = BrowserUiTokens.PagePaddingH,
                                    vertical = BrowserUiTokens.SpaceMd,
                                ),
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        items(entries, key = { "${it.url}-${it.at}" }) { entry ->
                            HistoryRow(
                                entry = entry,
                                timeLabel = timeFmt.format(Date(entry.at)),
                                onOpen = { onOpenUrl(entry.url) },
                                onDelete = { pendingDelete = entry },
                            )
                            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.x_browser_c_delete_history_record)) },
            text = { Text(entry.title.ifBlank { entry.url }) },
            confirmButton = {
                TextButton(
                    onClick = {
                        store.removeHistory(entry.url)
                        reload()
                        pendingDelete = null
                    },
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryRow(
    entry: BrowseStore.Entry,
    timeLabel: String,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = LegadoTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onOpen, onLongClick = onDelete)
            .padding(
                horizontal = BrowserUiTokens.PagePaddingH,
                vertical = BrowserUiTokens.SpaceMd,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // SPEC-071: NTP-style favicon candidates + letter fallback.
        SiteFaviconIcon(
            pageUrl = entry.url,
            title = entry.title.ifBlank { entry.url },
            size = BrowserUiTokens.ControlSmall,
            bubbleColor = scheme.surfaceVariant,
            letterColor = scheme.primary,
        )
        Spacer(modifier = Modifier.width(BrowserUiTokens.SpaceMd))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                entry.title.ifBlank { entry.url },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 16.sp,
                color = scheme.onSurface,
            )
            Text(
                entry.url,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 12.sp,
                color = scheme.onSurfaceVariant,
            )
        }
        Text(timeLabel, fontSize = 12.sp, color = scheme.onSurfaceVariant)
    }
}

private fun groupHistoryByDay(
    items: List<BrowseStore.Entry>,
    dayFmt: SimpleDateFormat,
): List<Pair<String, List<BrowseStore.Entry>>> {
    val cal = Calendar.getInstance()
    val todayStart = cal.apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val yesterdayStart = todayStart - 24L * 60 * 60 * 1000
    val map = linkedMapOf<String, MutableList<BrowseStore.Entry>>()
    items.forEach { e ->
        val label = when {
            e.at >= todayStart -> appCtx.getString(R.string.x_browser_c_today)
            e.at >= yesterdayStart -> appCtx.getString(R.string.x_browser_c_yesterday)
            else -> dayFmt.format(Date(e.at))
        }
        map.getOrPut(label) { mutableListOf() }.add(e)
    }
    return map.map { it.key to it.value }
}
