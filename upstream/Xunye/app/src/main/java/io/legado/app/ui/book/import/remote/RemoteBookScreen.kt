package io.legado.app.ui.book.import.remote

import io.legado.app.ui.widget.components.icon.SymbolIcon
import io.legado.app.ui.widget.components.icon.Symbols
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.data.entities.Server
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.dialogs.selector
import io.legado.app.model.remote.RemoteBook
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.ActionItem
import io.legado.app.ui.widget.components.AppPullToRefresh
import io.legado.app.ui.widget.components.AppRadioButton
import io.legado.app.ui.widget.components.AppTextField
import io.legado.app.ui.widget.components.EmptyMessage
import io.legado.app.ui.widget.components.SelectionActions
import io.legado.app.ui.widget.components.alert.AppAlertDialog
import io.legado.app.ui.widget.components.button.ConfirmDismissButtonsRow
import io.legado.app.ui.widget.components.button.series.MediumPlainButton
import io.legado.app.ui.widget.components.button.series.SmallPlainButton
import io.legado.app.ui.widget.components.button.series.SmallTonalButton
import io.legado.app.ui.widget.components.card.GlassCard
import io.legado.app.ui.widget.components.card.SelectionItemCard
import io.legado.app.ui.widget.components.card.TextCard
import io.legado.app.ui.widget.components.list.ListScaffold
import io.legado.app.ui.widget.components.menuItem.RoundDropdownMenuItem
import io.legado.app.ui.widget.components.modalBottomSheet.AppModalBottomSheet
import io.legado.app.ui.widget.components.progressIndicator.AppCircularProgressIndicator
import io.legado.app.ui.widget.components.text.AppText
import io.legado.app.ui.widget.components.topbar.GlassTopAppBarDefaults
import io.legado.app.ui.widget.components.topbar.TopBarActionButton
import io.legado.app.utils.ConvertUtils
import io.legado.app.utils.startActivityForBook
import io.legado.app.utils.toastOnUi
import org.json.JSONObject
import org.koin.androidx.compose.koinViewModel

sealed class RemoteBookDialog {
    data class DownloadArchive(val remoteBook: RemoteBook) : RemoteBookDialog()
    data class ReImport(val remoteBook: RemoteBook) : RemoteBookDialog()
}

sealed class RemoteBookSheet {
    data object Servers : RemoteBookSheet()
    data class ServerConfig(val server: Server?) : RemoteBookSheet()
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RemoteBookRouteScreen(
    viewModel: RemoteBookViewModel = koinViewModel(),
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var dialogState by remember { mutableStateOf<RemoteBookDialog?>(null) }
    var showSheet by remember { mutableStateOf<RemoteBookSheet?>(null) }
    val selectDocTree = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        viewModel.dispatch(RemoteBookIntent.BookFolderPicked(uri))
    }

    AppAlertDialog(
        data = dialogState as? RemoteBookDialog.DownloadArchive,
        onDismissRequest = { dialogState = null },
        title = stringResource(R.string.draw),
        content = {
            AppText(stringResource(R.string.archive_not_found))
        },
        confirmText = stringResource(android.R.string.ok),
        onConfirm = { state ->
            viewModel.dispatch(RemoteBookIntent.AddBooks(setOf(state.remoteBook)))
            dialogState = null
        },
        dismissText = stringResource(android.R.string.cancel),
        onDismiss = { dialogState = null }
    )

    AppAlertDialog(
        data = dialogState as? RemoteBookDialog.ReImport,
        onDismissRequest = { dialogState = null },
        title = stringResource(R.string.x_book_import_reimport_title),
        content = {
            AppText(stringResource(R.string.x_book_import_reimport_message))
        },
        confirmText = stringResource(android.R.string.ok),
        onConfirm = { state ->
            viewModel.dispatch(RemoteBookIntent.AddBooks(setOf(state.remoteBook)))
            dialogState = null
        },
        dismissText = stringResource(android.R.string.cancel),
        onDismiss = { dialogState = null }
    )

    AppModalBottomSheet(
        show = showSheet != null,
        onDismissRequest = { showSheet = null },
        title = when (val state = showSheet) {
            is RemoteBookSheet.Servers -> stringResource(R.string.server_config)
            is RemoteBookSheet.ServerConfig -> {
                val actionText =
                    if (state.server == null) stringResource(R.string.add)
                    else stringResource(R.string.edit)
                "$actionText ${stringResource(R.string.server_config)}"
            }
            else -> null
        },
        endAction = if (showSheet is RemoteBookSheet.Servers) {
            {
                MediumPlainButton(
                    onClick = { showSheet = RemoteBookSheet.ServerConfig(null) },
                    icon = Symbols.Add,
                    contentDescription = stringResource(R.string.add)
                )
            }
        } else {
            null
        }
    ) {
        when (val state = showSheet) {
            is RemoteBookSheet.Servers -> {
                ServersSheetContent(
                    servers = uiState.servers,
                    selectedServerId = uiState.selectedServerId,
                    onSelect = {
                        viewModel.dispatch(RemoteBookIntent.SelectServer(it))
                        showSheet = null
                    },
                    onEdit = { showSheet = RemoteBookSheet.ServerConfig(it) },
                    onDelete = { viewModel.dispatch(RemoteBookIntent.DeleteServer(it)) },
                    onDefault = {
                        viewModel.dispatch(RemoteBookIntent.SelectServer(AppConst.DEFAULT_WEBDAV_ID))
                        showSheet = null
                    }
                )
            }

            is RemoteBookSheet.ServerConfig -> {
                ServerConfigSheetContent(
                    server = state.server,
                    onSave = {
                        viewModel.dispatch(RemoteBookIntent.SaveServer(it))
                        showSheet = RemoteBookSheet.Servers
                    },
                    onCancel = { showSheet = RemoteBookSheet.Servers }
                )
            }

            else -> {}
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.dispatch(RemoteBookIntent.Initialize)
        viewModel.effects.collect { effect ->
            when (effect) {
                is RemoteBookEffect.OpenBook -> context.startActivityForBook(effect.book)
                is RemoteBookEffect.RequestBookFolderPicker -> {
                    selectDocTree.launch(effect.initialUri)
                }

                is RemoteBookEffect.ShowArchiveEntries -> {
                    context.selector(R.string.start_read, effect.fileNames) { _, name, _ ->
                        viewModel.dispatch(
                            RemoteBookIntent.ArchiveEntrySelected(effect.fileDoc, name)
                        )
                    }
                }

                is RemoteBookEffect.ShowImportArchiveDialog -> {
                    context.alert(R.string.draw, R.string.no_book_found_bookshelf) {
                        okButton {
                            viewModel.dispatch(
                                RemoteBookIntent.ImportArchiveConfirmed(
                                    effect.fileDoc,
                                    effect.fileName
                                )
                            )
                        }
                        noButton()
                    }
                }

                is RemoteBookEffect.ShowDownloadArchiveDialog -> {
                    dialogState = RemoteBookDialog.DownloadArchive(effect.remoteBook)
                }

                is RemoteBookEffect.ShowToast -> context.toastOnUi(effect.message)
            }
        }
    }

    RemoteBookScreen(
        state = uiState,
        onIntent = viewModel::dispatch,
        onBackClick = onBackClick,
        onOpenServers = { showSheet = RemoteBookSheet.Servers },
        onRequestReimport = { dialogState = RemoteBookDialog.ReImport(it) },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RemoteBookScreen(
    state: RemoteBookUiState,
    onIntent: (RemoteBookIntent) -> Unit,
    onBackClick: () -> Unit,
    onOpenServers: () -> Unit,
    onRequestReimport: (RemoteBook) -> Unit,
) {
    val scrollBehavior = GlassTopAppBarDefaults.defaultScrollBehavior()

    ListScaffold(
        title = stringResource(R.string.x_book_import_remote_books),
        state = state,
        scrollBehavior = scrollBehavior,
        onBackClick = onBackClick,
        onSearchToggle = { onIntent(RemoteBookIntent.SearchToggle(it)) },
        onSearchQueryChange = { onIntent(RemoteBookIntent.SearchChange(it)) },
        searchPlaceholder = stringResource(R.string.x_rss_search),
        topBarActions = {
            TopBarActionButton(
                onClick = onOpenServers,
                symbol = Symbols.Storage,
                contentDescription = stringResource(R.string.a11y_server_list)
            )
        },
        dropDownMenuContent = { dismiss ->
            RoundDropdownMenuItem(
                text = stringResource(R.string.x_book_import_sort_by_name),
                onClick = {
                    onIntent(RemoteBookIntent.SortToggle(RemoteBookSort.Name))
                    dismiss()
                },
                trailingIcon = {
                    if (state.sortKey == RemoteBookSort.Name) {
                        SymbolIcon(Symbols.Check, null)
                    }
                }
            )
            RoundDropdownMenuItem(
                text = stringResource(R.string.x_book_import_sort_by_time),
                onClick = {
                    onIntent(RemoteBookIntent.SortToggle(RemoteBookSort.Default))
                    dismiss()
                },
                trailingIcon = {
                    if (state.sortKey == RemoteBookSort.Default) {
                        SymbolIcon(Symbols.Check, null)
                    }
                }
            )
        },
        bottomContent = {
            PathNavigationBar(
                pathNames = state.pathNames,
                canGoBack = state.canGoBack,
                onNavigateBack = { onIntent(RemoteBookIntent.NavigateBack) },
                onNavigateToLevel = { onIntent(RemoteBookIntent.NavigateToLevel(it)) }
            )
        },
        selectionActions = SelectionActions(
            onClearSelection = { onIntent(RemoteBookIntent.ClearSelection) },
            onSelectAll = { onIntent(RemoteBookIntent.SelectAll) },
            onSelectInvert = { onIntent(RemoteBookIntent.SelectInvert) },
            primaryAction = ActionItem(
                text = stringResource(R.string.x_book_import_add_to_reading_list),
                icon = Symbols.CloudDownload,
                onClick = {
                    val selectedBooks = state.items
                        .filter { it.id in state.selectedIds }
                        .map { it.remoteBook }
                        .toSet()
                    onIntent(RemoteBookIntent.AddBooks(selectedBooks))
                }
            ),
            secondaryActions = emptyList()
        ),
        onAddClick = null,
    ) { paddingValues ->
        AppPullToRefresh(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            isRefreshing = state.isLoading,
            onRefresh = { onIntent(RemoteBookIntent.Refresh) },
            topPadding = paddingValues.calculateTopPadding(),
            scrollBehavior = scrollBehavior
        ) {
            if (state.items.isEmpty()) {
                if (state.isLoading) {
                    AppCircularProgressIndicator(modifier = Modifier
                        .fillMaxSize()
                        .wrapContentSize(Alignment.Center))
                } else {
                    EmptyMessage(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        message = stringResource(R.string.x_book_import_no_content)
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.items, key = { it.id }) { itemUi ->
                        val book = itemUi.remoteBook
                        RemoteBookItem(
                            modifier = Modifier.animateItem(),
                            book = book,
                            isSelected = itemUi.id in state.selectedIds,
                            onClick = {
                                onIntent(RemoteBookIntent.OpenItem(book))
                            },
                            onAddClick = { remoteBook ->
                                onIntent(RemoteBookIntent.AddBooks(setOf(remoteBook)))
                            },
                            onUpdateClick = { remoteBook ->
                                onRequestReimport(remoteBook)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServersSheetContent(
    servers: List<Server>,
    selectedServerId: Long,
    onSelect: (Long) -> Unit,
    onEdit: (Server) -> Unit,
    onDelete: (Server) -> Unit,
    onDefault: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 8.dp)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item {
                ServerItem(
                    name = stringResource(R.string.x_browser_a_default),
                    url = stringResource(R.string.x_book_import_backup_webdav_config),
                    isSelected = selectedServerId == AppConst.DEFAULT_WEBDAV_ID,
                    onClick = onDefault
                )
            }
            items(servers, key = { it.id }) { server ->
                ServerItem(
                    name = server.name,
                    url = server.getConfigJsonObject()?.optString("url"),
                    isSelected = server.id == selectedServerId,
                    onClick = { onSelect(server.id) },
                    onEdit = { onEdit(server) },
                    onDelete = { onDelete(server) }
                )
            }
        }
    }
}

@Composable
private fun ServerItem(
    name: String,
    url: String?,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    SelectionItemCard(
        title = name,
        subtitle = url,
        isSelected = isSelected,
        onToggleSelection = onClick,
        leadingContent = {
            AppRadioButton(
                selected = isSelected,
                onClick = null
            )
        },
        trailingAction = if (onEdit != null || onDelete != null) {
            {
                Row {
                    onEdit?.let {
                        SmallPlainButton(
                            onClick = it,
                            icon = Symbols.Edit,
                            contentDescription = stringResource(R.string.edit)
                        )
                    }
                    onDelete?.let {
                        SmallPlainButton(
                            onClick = it,
                            icon = Symbols.Delete,
                            contentDescription = stringResource(R.string.delete)
                        )
                    }
                }
            }
        } else {
            null
        },
        containerColor = LegadoTheme.colorScheme.onSheetContent,
        selectedContainerColor = LegadoTheme.colorScheme.secondaryContainer,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    )
}

@Composable
private fun ServerConfigSheetContent(
    server: Server?,
    onSave: (Server) -> Unit,
    onCancel: () -> Unit
) {
    var name by remember { mutableStateOf(server?.name ?: "") }
    val configJson = remember { server?.getConfigJsonObject() ?: JSONObject() }
    var url by remember { mutableStateOf(configJson.optString("url")) }
    var username by remember { mutableStateOf(configJson.optString("username")) }
    var password by remember { mutableStateOf(configJson.optString("password")) }
    var passwordVisible by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
    ) {
        AppTextField(
            value = name,
            onValueChange = { name = it },
            backgroundColor = LegadoTheme.colorScheme.onSheetContent,
            label = stringResource(R.string.x_book_import_name),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Spacer(modifier = Modifier.height(8.dp))
        AppTextField(
            value = url,
            onValueChange = { url = it },
            backgroundColor = LegadoTheme.colorScheme.onSheetContent,
            label = "URL",
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Spacer(modifier = Modifier.height(8.dp))
        AppTextField(
            value = username,
            onValueChange = { username = it },
            backgroundColor = LegadoTheme.colorScheme.onSheetContent,
            label = stringResource(R.string.x_book_import_username),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Spacer(modifier = Modifier.height(8.dp))
        AppTextField(
            value = password,
            onValueChange = { password = it },
            backgroundColor = LegadoTheme.colorScheme.onSheetContent,
            label = stringResource(R.string.x_book_import_password),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    SymbolIcon(
                        if (passwordVisible) Symbols.Visibility else Symbols.VisibilityOff,
                        contentDescription = stringResource(
                            if (passwordVisible) R.string.hide_password else R.string.show_password
                        )
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(24.dp))

        ConfirmDismissButtonsRow(
            modifier = Modifier.fillMaxWidth(),
            onDismiss = onCancel,
            onConfirm = {
                val newServer = server?.copy(name = name) ?: Server(name = name)
                val newConfig = JSONObject().apply {
                    put("url", url)
                    put("username", username)
                    put("password", password)
                }
                newServer.config = newConfig.toString()
                onSave(newServer)
            },
            dismissText = stringResource(android.R.string.cancel),
            confirmText = stringResource(R.string.x_book_import_save),
            confirmEnabled = name.isNotBlank() && url.isNotBlank()
        )
    }
}

@Composable
private fun PathNavigationBar(
    pathNames: List<String>,
    canGoBack: Boolean,
    onNavigateBack: () -> Unit,
    onNavigateToLevel: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 4.dp)
            .animateContentSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GlassCard(
            modifier = Modifier.weight(1f),
            containerColor = LegadoTheme.colorScheme.surfaceContainer,
            cornerRadius = 12.dp,
        ) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(pathNames) { index, name ->
                    val isLast = index == pathNames.lastIndex

                    AppText(
                        text = name,
                        style = LegadoTheme.typography.labelSmall,
                        fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isLast)
                            LegadoTheme.colorScheme.primary
                        else
                            LegadoTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .then(
                                if (!isLast)
                                    Modifier.clickable { onNavigateToLevel(index) }
                                else Modifier
                            )
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    )

                    if (!isLast) {
                        SymbolIcon(symbol = Symbols.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = LegadoTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        }

        if (canGoBack) {
            SmallTonalButton(
                onClick = onNavigateBack,
                icon = Symbols.ArrowBack,
                contentDescription = stringResource(R.string.a11y_parent_folder)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RemoteBookItem(
    modifier: Modifier = Modifier,
    book: RemoteBook,
    isSelected: Boolean,
    onClick: () -> Unit,
    onAddClick: (RemoteBook) -> Unit,
    onUpdateClick: (RemoteBook) -> Unit
) {
    val containerColor = if (isSelected) {
        LegadoTheme.colorScheme.secondaryContainer
    } else {
        LegadoTheme.colorScheme.surfaceContainer
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        onClick = onClick,
        containerColor = containerColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            SymbolIcon(symbol = when {
                    book.isDir -> Symbols.Folder
                    book.isOnBookShelf -> Symbols.Book
                    else -> Symbols.Description
                },
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (book.isDir) {
                    LegadoTheme.colorScheme.primary
                } else {
                    LegadoTheme.colorScheme.onSurfaceVariant
                }
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {

                AppText(
                    text = book.filename.substringBeforeLast("."),
                    style = LegadoTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (!book.isDir) {

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        if (book.contentType.isNotEmpty()) {
                            TextCard(
                                text = book.contentType.uppercase(),
                                textStyle = LegadoTheme.typography.labelSmall,
                                horizontalPadding = 4.dp,
                                verticalPadding = 2.dp,
                                cornerRadius = 4.dp,
                                icon = null,
                                backgroundColor = LegadoTheme.colorScheme.surfaceContainerHighest
                            )

                            Spacer(modifier = Modifier.width(6.dp))
                        }

                        AppText(
                            text = "${ConvertUtils.formatFileSize(book.size)} • ${
                                AppConst.dateFormat.format(book.lastModify)
                            }",
                            style = LegadoTheme.typography.labelMedium,
                            color = LegadoTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!book.isDir) {
                Spacer(modifier = Modifier.width(8.dp))

                SmallPlainButton(
                    onClick = {
                        if (book.isOnBookShelf) {
                            onUpdateClick(book)
                        } else {
                            onAddClick(book)
                        }
                    },
                    icon = if (book.isOnBookShelf)
                        Symbols.CloudSync
                    else
                        Symbols.AddCircleOutline,
                    contentDescription = if (book.isOnBookShelf) {
                        stringResource(R.string.x_book_import_update)
                    } else {
                        stringResource(R.string.x_book_import_add)
                    },
                )
            }
        }
    }
}
