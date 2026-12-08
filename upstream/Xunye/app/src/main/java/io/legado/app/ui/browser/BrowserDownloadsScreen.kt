package io.legado.app.ui.browser

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import io.legado.app.R
import io.legado.app.browser.engine.BrowserChromePrefs
import io.legado.app.browser.engine.BrowserDownloadItem
import io.legado.app.browser.engine.BrowserDownloadKind
import io.legado.app.browser.engine.BrowserDownloadPaths
import io.legado.app.browser.engine.BrowserDownloadRepository
import io.legado.app.browser.engine.BrowserDownloadStatus
import io.legado.app.browser.engine.formatDownloadBytes
import io.legado.app.browser.engine.BrowserMediaStorePublisher
import io.legado.app.constant.AppConst
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.AppScaffold
import io.legado.app.ui.widget.components.icon.SymbolIcon
import io.legado.app.ui.widget.components.icon.Symbols
import io.legado.app.ui.widget.components.topbar.GlassSmallTopAppBar
import io.legado.app.ui.widget.components.topbar.TopBarActionButton
import io.legado.app.ui.widget.components.topbar.TopBarNavigationButton
import io.legado.app.utils.toastOnUi
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BrowserDownloadsScreen(
    onBack: () -> Unit,
    onOpenPageArchive: (path: String, baseUrl: String, title: String) -> Unit = { _, _, _ -> },
) {
    BrowserTheme {
        BrowserDownloadsBody(onBack = onBack, onOpenPageArchive = onOpenPageArchive)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BrowserDownloadsBody(
    onBack: () -> Unit,
    onOpenPageArchive: (path: String, baseUrl: String, title: String) -> Unit,
) {
    val context = LocalContext.current
    val repo = remember { BrowserDownloadRepository.get(context) }
    val chromePrefs = remember { BrowserChromePrefs(context) }
    val items by repo.items.collectAsState()
    var query by remember { mutableStateOf("") }
    var selecting by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    var showSettings by remember { mutableStateOf(false) }
    var askBefore by remember { mutableStateOf(chromePrefs.askBeforeDownload) }
    var preferAllFiles by remember { mutableStateOf(chromePrefs.preferAllFilesVideoDownload) }
    var hasAllFiles by remember { mutableStateOf(BrowserDownloadPaths.hasAllFilesAccess()) }
    var customPath by remember {
        mutableStateOf(
            chromePrefs.downloadDirPath.ifBlank {
                BrowserDownloadPaths.defaultRootDir().absolutePath
            },
        )
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAllFiles = BrowserDownloadPaths.hasAllFilesAccess()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val scheme = LegadoTheme.colorScheme
    val filtered = remember(items, query) {
        val q = query.trim()
        if (q.isEmpty()) items
        else items.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.fileName.contains(q, ignoreCase = true) ||
                it.url.contains(q, ignoreCase = true)
        }
    }
    val dirPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        // Prefer resolvable filesystem path when available; else keep tree URI string.
        val path = uri.path?.let { p ->
            if (p.contains(":")) {
                val after = p.substringAfterLast(':')
                "/storage/emulated/0/$after"
            } else p
        }.orEmpty()
        if (path.isNotBlank()) {
            customPath = path
            chromePrefs.downloadDirPath = path
            BrowserDownloadPaths.ensureRoot(context)
            context.toastOnUi(context.getString(R.string.x_browser_d_download_path_set))
        } else {
            context.toastOnUi(context.getString(R.string.x_browser_d_path_unresolved))
        }
    }

    AppScaffold(
        topBar = {
            GlassSmallTopAppBar(
                title = if (selecting) {
                    stringResource(R.string.x_browser_d_selected_count, selectedIds.size)
                } else {
                    stringResource(R.string.action_download)
                },
                navigationIcon = {
                    TopBarNavigationButton(
                        onClick = {
                            if (selecting) {
                                selecting = false
                                selectedIds = emptySet()
                            } else {
                                onBack()
                            }
                        },
                    )
                },
                actions = {
                    if (selecting) {
                        TopBarActionButton(
                            onClick = {
                                selectedIds.forEach { id ->
                                    repo.remove(id, deleteFile = true)
                                }
                                selectedIds = emptySet()
                                selecting = false
                                context.toastOnUi(context.getString(R.string.x_browser_d_deleted))
                            },
                            symbol = Symbols.Delete,
                            contentDescription = stringResource(R.string.x_browser_d_delete_selected),
                        )
                    } else {
                        // SPEC-119: same icon as history clear (DeleteSweep).
                        TopBarActionButton(
                            onClick = {
                                selecting = true
                                selectedIds = emptySet()
                            },
                            symbol = Symbols.DeleteSweep,
                            contentDescription = stringResource(R.string.x_browser_d_multi_select_delete),
                        )
                        TopBarActionButton(
                            onClick = { showSettings = true },
                            symbol = Symbols.Settings,
                            contentDescription = stringResource(R.string.x_browser_d_download_settings),
                        )
                    }
                },
            )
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
                placeholder = stringResource(R.string.x_browser_d_search_files),
            )
            if (filtered.isEmpty()) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(BrowserUiTokens.SpaceXl),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    SymbolIcon(
                        Symbols.Download,
                        contentDescription = null,
                        modifier = Modifier.size(BrowserUiTokens.ReaderFabSize - BrowserUiTokens.SpaceSm),
                        tint = scheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.size(BrowserUiTokens.SpaceMd))
                    Text(
                        stringResource(R.string.x_browser_d_empty_title),
                        color = scheme.onSurfaceVariant,
                        fontSize = 16.sp,
                    )
                    Text(
                        stringResource(R.string.x_browser_d_empty_hint),
                        color = scheme.onSurfaceVariant,
                        fontSize = 14.sp,
                    )
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = BrowserUiTokens.PagePaddingH,
                        vertical = BrowserUiTokens.SpaceSm,
                    ),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(filtered, key = { it.id }) { item ->
                        DownloadRow(
                            item = item,
                            selecting = selecting,
                            selected = item.id in selectedIds,
                            onToggleSelect = {
                                selectedIds = if (item.id in selectedIds) {
                                    selectedIds - item.id
                                } else {
                                    selectedIds + item.id
                                }
                            },
                            onLongPress = {
                                selecting = true
                                selectedIds = selectedIds + item.id
                            },
                            onOpen = {
                                when {
                                    selecting -> {
                                        selectedIds = if (item.id in selectedIds) {
                                            selectedIds - item.id
                                        } else {
                                            selectedIds + item.id
                                        }
                                    }
                                    item.status != BrowserDownloadStatus.COMPLETED -> {
                                        context.toastOnUi(
                                            context.getString(R.string.x_browser_d_not_completed),
                                        )
                                    }
                                    item.kind == BrowserDownloadKind.PAGE -> {
                                        onOpenPageArchive(
                                            item.absolutePath,
                                            item.url,
                                            item.title,
                                        )
                                    }
                                    else -> openDownloadedFile(context, item)
                                }
                            },
                            onPause = { repo.pause(item.id) },
                            onResume = { repo.resume(item.id) },
                            onDelete = {
                                repo.remove(item.id, deleteFile = true)
                                context.toastOnUi(context.getString(R.string.x_browser_d_deleted))
                            },
                        )
                    }
                }
            }
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text(stringResource(R.string.x_browser_d_download_settings)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(R.string.x_browser_d_default_path),
                        fontSize = 13.sp,
                        color = scheme.onSurfaceVariant,
                    )
                    Text(
                        customPath,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                // Open path in system file manager when possible.
                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(
                                            Uri.parse("content://com.android.externalstorage.documents/document/primary:Download%2F$FOLDER_SAFE"),
                                            "vnd.android.document/directory",
                                        )
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(intent)
                                }.onFailure {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW).setDataAndType(
                                                Uri.fromFile(File(customPath)),
                                                "*/*",
                                            ),
                                        )
                                    }.onFailure {
                                        context.toastOnUi(customPath)
                                    }
                                }
                            }
                            .padding(vertical = 4.dp),
                        color = scheme.primary,
                        fontSize = 14.sp,
                    )
                    TextButton(onClick = { dirPicker.launch(null) }) {
                        Text(stringResource(R.string.x_browser_d_custom_path))
                    }
                    TextButton(
                        onClick = {
                            chromePrefs.downloadDirPath = ""
                            customPath = BrowserDownloadPaths.defaultRootDir().absolutePath
                            context.toastOnUi(
                                context.getString(R.string.x_browser_d_default_path_restored),
                            )
                        },
                    ) {
                        Text(stringResource(R.string.x_browser_d_restore_default_path))
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(stringResource(R.string.x_browser_d_ask_before_download), modifier = Modifier.weight(1f))
                        Switch(
                            checked = askBefore,
                            onCheckedChange = {
                                askBefore = it
                                chromePrefs.askBeforeDownload = it
                            },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.x_browser_d_mediastore_hint),
                        color = scheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(stringResource(R.string.x_browser_d_all_files_access))
                            Text(
                                if (hasAllFiles) {
                                    stringResource(R.string.x_browser_d_all_files_granted)
                                } else {
                                    stringResource(R.string.x_browser_d_all_files_denied)
                                },
                                color = scheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                        Switch(
                            checked = preferAllFiles && hasAllFiles,
                            onCheckedChange = { want ->
                                if (want) {
                                    chromePrefs.preferAllFilesVideoDownload = true
                                    preferAllFiles = true
                                    if (!BrowserDownloadPaths.hasAllFilesAccess()) {
                                        openManageAllFilesSettings(context)
                                        context.toastOnUi(
                                            context.getString(R.string.x_browser_d_grant_all_files_prompt),
                                        )
                                    } else {
                                        hasAllFiles = true
                                    }
                                } else {
                                    preferAllFiles = false
                                    chromePrefs.preferAllFilesVideoDownload = false
                                }
                            },
                        )
                    }
                    if (preferAllFiles && !hasAllFiles) {
                        TextButton(onClick = { openManageAllFilesSettings(context) }) {
                            Text(stringResource(R.string.x_browser_d_open_settings_grant))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettings = false }) {
                    Text(stringResource(R.string.complete))
                }
            },
        )
    }
}

private fun openManageAllFilesSettings(context: android.content.Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
        context.toastOnUi(context.getString(R.string.x_browser_d_no_permission_needed))
        return
    }
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.onFailure {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { err ->
            context.toastOnUi(
                context.getString(R.string.x_browser_d_cannot_open_settings, err.message ?: ""),
            )
        }
    }
}

private val FOLDER_SAFE = BrowserDownloadPaths.FOLDER_NAME

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DownloadRow(
    item: BrowserDownloadItem,
    selecting: Boolean,
    selected: Boolean,
    onToggleSelect: () -> Unit,
    onLongPress: () -> Unit,
    onOpen: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = LegadoTheme.colorScheme
    val speed = item.speedLabel
    val statusLabel = when (item.status) {
        BrowserDownloadStatus.QUEUED -> stringResource(R.string.x_browser_d_queued)
        // SPEC-298: running downloads only show the live speed, not "downloading".
        BrowserDownloadStatus.RUNNING -> speed
        BrowserDownloadStatus.PAUSED -> stringResource(R.string.download_paused)
        BrowserDownloadStatus.COMPLETED ->
            if (item.kind == BrowserDownloadKind.PAGE) {
                stringResource(R.string.x_browser_d_page_saved)
            } else {
                // SPEC-298: completed file downloads only show the final size.
                formatDownloadBytes(item.bytesDownloaded).ifEmpty {
                    stringResource(R.string.x_browser_d_finished)
                }
            }
        BrowserDownloadStatus.FAILED ->
            stringResource(R.string.x_browser_d_failed_reason, item.error ?: "")
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onOpen,
                onLongClick = onLongPress,
            )
            .padding(vertical = 10.dp, horizontal = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selecting) {
                Checkbox(checked = selected, onCheckedChange = { onToggleSelect() })
            }
            SymbolIcon(
                if (item.kind == BrowserDownloadKind.PAGE) Symbols.Language else Symbols.Download,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(28.dp),
            )
            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    item.title.ifBlank { item.fileName },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = scheme.onSurface,
                    fontSize = 15.sp,
                )
                // SPEC-313: 下载中实时显示大小（原来只在暂停/排队时显示）。
                val showInlineSize = item.status == BrowserDownloadStatus.RUNNING ||
                    item.status == BrowserDownloadStatus.PAUSED ||
                    item.status == BrowserDownloadStatus.QUEUED
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        statusLabel,
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = scheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                    if (showInlineSize) {
                        val size = item.sizeLabel
                        if (size.isNotEmpty()) {
                            Text(
                                size,
                                modifier = Modifier.padding(start = 6.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = scheme.onSurfaceVariant,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
                if (item.status == BrowserDownloadStatus.COMPLETED &&
                    item.kind == BrowserDownloadKind.PAGE ||
                    item.status == BrowserDownloadStatus.FAILED
                ) {
                    val size = item.sizeLabel
                    if (size.isNotEmpty()) {
                        Text(
                            size,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = scheme.onSurfaceVariant,
                            fontSize = 11.sp,
                        )
                    }
                }
            }
            if (!selecting) {
                when (item.status) {
                    BrowserDownloadStatus.RUNNING, BrowserDownloadStatus.QUEUED -> {
                        TextButton(onClick = onPause) { Text(stringResource(R.string.pause)) }
                    }
                    BrowserDownloadStatus.PAUSED, BrowserDownloadStatus.FAILED -> {
                        TextButton(onClick = onResume) { Text(stringResource(R.string.x_browser_d_continue)) }
                    }
                    BrowserDownloadStatus.COMPLETED -> {
                        TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
                    }
                }
            }
        }
        if (item.status == BrowserDownloadStatus.RUNNING ||
            item.status == BrowserDownloadStatus.PAUSED ||
            item.status == BrowserDownloadStatus.QUEUED
        ) {
            Spacer(modifier = Modifier.height(6.dp))
            val p = item.progressPercent
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (p >= 0) {
                    LinearProgressIndicator(
                        progress = { p / 100f },
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "$p%",
                        color = scheme.onSurfaceVariant,
                        fontSize = 11.sp,
                    )
                } else {
                    // SPEC-313: 服务器未给总长度时不再只给“流水线”进度：右侧显示已下载量。
                    LinearProgressIndicator(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

private fun openDownloadedFile(context: android.content.Context, item: BrowserDownloadItem) {
    runCatching {
        val uri = if (BrowserMediaStorePublisher.isContentUri(item.absolutePath)) {
            BrowserMediaStorePublisher.parseUri(item.absolutePath)
                ?: error(context.getString(R.string.x_browser_d_invalid_media_uri))
        } else {
            val file = File(item.absolutePath)
            if (!file.exists()) error(context.getString(R.string.x_browser_d_file_not_found))
            FileProvider.getUriForFile(context, AppConst.authority, file)
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType ?: "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        context.toastOnUi(
            context.getString(R.string.x_browser_d_cannot_open, it.message ?: ""),
        )
    }
}
