package io.legado.app.ui.book.changesource

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.domain.usecase.ChangeSourceMigrationOptions
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.button.ConfirmDismissButtonsRow
import io.legado.app.ui.widget.components.checkBox.CheckboxItem
import io.legado.app.ui.widget.components.modalBottomSheet.AppModalBottomSheet
import io.legado.app.ui.widget.components.text.AppText

@Composable
fun ChangeSourceMigrationOptionsSheet(
    show: Boolean,
    title: String,
    subtitle: String? = null,
    initialOptions: ChangeSourceMigrationOptions = ChangeSourceMigrationOptions(),
    /** 是否展示「删除已下载章节」。共存场景两本书都留在书架，删缓存没有意义。 */
    showDeleteDownloaded: Boolean = true,
    onDismissRequest: () -> Unit,
    onConfirm: (ChangeSourceMigrationOptions) -> Unit,
) {
    var migrateReadingProgress by rememberSaveable(show) {
        mutableStateOf(initialOptions.migrateReadingProgress)
    }
    var migrateGroup by rememberSaveable(show) {
        mutableStateOf(initialOptions.migrateGroup)
    }
    var migrateCover by rememberSaveable(show) {
        mutableStateOf(initialOptions.migrateCover)
    }
    var migrateCategory by rememberSaveable(show) {
        mutableStateOf(initialOptions.migrateCategory)
    }
    var migrateRemark by rememberSaveable(show) {
        mutableStateOf(initialOptions.migrateRemark)
    }
    var migrateReadConfig by rememberSaveable(show) {
        mutableStateOf(initialOptions.migrateReadConfig)
    }
    var deleteDownloadedChapters by rememberSaveable(show) {
        mutableStateOf(initialOptions.deleteDownloadedChapters)
    }

    AppModalBottomSheet(
        show = show,
        onDismissRequest = onDismissRequest,
        title = title,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            subtitle?.takeIf { it.isNotBlank() }?.let {
                AppText(
                    text = it,
                    style = LegadoTheme.typography.bodySmall,
                    color = LegadoTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            CheckboxItem(
                stringResource(R.string.x_book_import_migrate_reading_progress),
                checked = migrateReadingProgress
            ) {
                migrateReadingProgress = it
            }
            if (migrateReadingProgress) {
                AppText(
                    text = stringResource(R.string.x_book_import_migrate_reading_progress_desc),
                    style = LegadoTheme.typography.bodySmall,
                    color = LegadoTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
            CheckboxItem(
                stringResource(R.string.x_book_import_migrate_group_sort),
                checked = migrateGroup
            ) { migrateGroup = it }
            CheckboxItem(
                stringResource(R.string.x_book_import_migrate_cover),
                checked = migrateCover
            ) { migrateCover = it }
            CheckboxItem(
                stringResource(R.string.x_book_import_migrate_category_tags),
                checked = migrateCategory
            ) { migrateCategory = it }
            CheckboxItem(
                stringResource(R.string.x_book_import_migrate_remark),
                checked = migrateRemark
            ) { migrateRemark = it }
            CheckboxItem(
                stringResource(R.string.x_book_import_migrate_read_settings),
                checked = migrateReadConfig
            ) { migrateReadConfig = it }
            if (showDeleteDownloaded) {
                CheckboxItem(
                    stringResource(R.string.x_book_import_migrate_delete_downloaded),
                    checked = deleteDownloadedChapters
                ) {
                    deleteDownloadedChapters = it
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            ConfirmDismissButtonsRow(
                onDismiss = onDismissRequest,
                onConfirm = {
                    onConfirm(
                        ChangeSourceMigrationOptions(
                            migrateChapters = true,
                            migrateReadingProgress = migrateReadingProgress,
                            migrateGroup = migrateGroup,
                            migrateCover = migrateCover,
                            migrateCategory = migrateCategory,
                            migrateRemark = migrateRemark,
                            migrateReadConfig = migrateReadConfig,
                            deleteDownloadedChapters = deleteDownloadedChapters,
                        )
                    )
                },
                dismissText = stringResource(R.string.cancel),
                confirmText = stringResource(android.R.string.ok),
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
