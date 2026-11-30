package io.legado.app.ui.main.bookshelf

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.res.stringResource
import io.legado.app.data.entities.BookGroup

@Stable
data class BookGroupUi(
    val groupId: Long,
    val groupName: String,
    val cover: String?,
    val order: Int,
    val enableRefresh: Boolean,
    val show: Boolean,
    val bookSort: Int,
    val isPrivate: Boolean,
    /** SPEC-276: 内置分组的本地化名称资源；用户自建分组为 null。 */
    val nameRes: Int? = BookGroup.builtInNameRes(groupId),
)

fun BookGroup.toBookGroupUi() = BookGroupUi(
    groupId = groupId,
    groupName = groupName,
    cover = cover,
    order = order,
    enableRefresh = enableRefresh,
    show = show,
    bookSort = bookSort,
    isPrivate = isPrivate,
    nameRes = BookGroup.builtInNameRes(groupId),
)

/**
 * SPEC-276: 内置分组按当前语言显示，用户自建分组保持原名。
 */
@Composable
fun BookGroupUi.displayName(): String =
    nameRes?.let { stringResource(it) } ?: groupName

/**
 * SPEC-276: 非 Compose 场景（ViewModel 标题）使用同一套分组名规则。
 */
fun BookGroupUi.displayName(context: Context): String =
    nameRes?.let(context::getString) ?: groupName
