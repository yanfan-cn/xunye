package io.legado.app.data.entities

import android.content.Context
import android.os.Parcelable
import androidx.annotation.StringRes
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import io.legado.app.R
import kotlinx.parcelize.Parcelize

@Suppress("ConstPropertyName")
@Parcelize
@Entity(tableName = "book_groups")
data class BookGroup(
    @PrimaryKey
    val groupId: Long = 0b1,
    var groupName: String = "",
    var cover: String? = null,
    var order: Int = 0,
    @ColumnInfo(defaultValue = "1")
    var enableRefresh: Boolean = true,
    @ColumnInfo(defaultValue = "1")
    var show: Boolean = true,
    @ColumnInfo(defaultValue = "-1")
    var bookSort: Int = -1,
    @ColumnInfo(defaultValue = "0")
    var isPrivate: Boolean = false
) : Parcelable {

    companion object {
        const val IdRoot = -100L
        const val IdAll = -1L
        const val IdLocal = -2L
        const val IdAudio = -3L
        const val IdNetNone = -4L
        const val IdLocalNone = -5L
        const val IdManga = -7L
        const val IdText = -8L
        const val IdError = -11L
        const val IdReading = -20L
        const val IdUnread = -21L
        const val IdReadFinished = -22L
        const val IdReadFinishedUpdate = -23L
        const val IdReadFinishedComplete = -24L

        /**
         * SPEC-276: 内置分组 id → 名称字符串资源；用户自建分组返回 null。
         */
        @StringRes
        fun builtInNameRes(groupId: Long): Int? = when (groupId) {
            IdAll -> R.string.all
            IdAudio -> R.string.audio
            IdLocal -> R.string.local
            IdNetNone -> R.string.net_no_group
            IdLocalNone -> R.string.local_no_group
            IdManga -> R.string.manga
            IdText -> R.string.noval
            IdError -> R.string.update_book_fail
            IdReading -> R.string.is_reading
            IdUnread -> R.string.is_unread
            IdReadFinished -> R.string.is_read_finished
            IdReadFinishedUpdate -> R.string.is_read_finished_update
            IdReadFinishedComplete -> R.string.is_read_finished_complete
            else -> null
        }
    }

    data class GroupNameInfo(
        val groupName: String,
        val suffix: String? = null
    )

    fun getManageName(context: Context): GroupNameInfo {
        return GroupNameInfo(groupName, builtInNameRes(groupId)?.let(context::getString))
    }

    /**
     * SPEC-276: 内置分组名按当前语言显示；用户自建分组（groupId > 0）保持用户输入的名称。
     */
    fun getDisplayName(context: Context): String {
        return builtInNameRes(groupId)?.let(context::getString) ?: groupName
    }

    fun getRealBookSort(defaultBookSort: Int): Int {
        if (bookSort < 0) {
            return defaultBookSort
        }
        return bookSort
    }

    override fun hashCode(): Int {
        return groupId.hashCode()
    }

    override fun equals(other: Any?): Boolean {
        if (other is BookGroup) {
            return other.groupId == groupId
                    && other.groupName == groupName
                    && other.cover == cover
                    && other.bookSort == bookSort
                    && other.enableRefresh == enableRefresh
                    && other.show == show
                    && other.order == order
                    && other.isPrivate == isPrivate
        }
        return false
    }

}
