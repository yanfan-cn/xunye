package io.legado.app.browser.reader

import android.content.Context
import io.legado.app.R
import io.legado.app.constant.BookType
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.addType
import io.legado.app.ui.widget.components.image.cover.CoverPaletteStore
import io.legado.app.utils.GSON
import io.legado.app.utils.HtmlFormatter
import io.legado.app.utils.fromJsonObject
import com.google.gson.annotations.SerializedName
import splitties.init.appCtx
import java.net.URL
import java.security.MessageDigest

/**
 * Turns extracted web article text into an ephemeral text book for
 * [io.legado.app.ui.book.read.ReadBookActivity] (SPEC-010/014/015, SPEC-190).
 */
object WebArticleBookFactory {

    const val ORIGIN = "browsesth://web-novel"

    data class Extracted(val title: String, val text: String, val coverUrl: String? = null)

    // SPEC-151: JS 结果经 GSON 反射按字段名解析，R8 混淆会重命名字段导致键失配（1.5.3/1.5.4 归根因），故全部显式注解。
    private data class ExtractDto(
        @SerializedName("title") val title: String? = null,
        @SerializedName("html") val html: String? = null,
        @SerializedName("text") val text: String? = null,
        @SerializedName("cover") val cover: String? = null,
    )

    fun parseExtractResult(raw: String?): Extracted? {
        if (raw.isNullOrBlank() || raw == "null") return null
        val json = unwrapJsString(raw) ?: return null
        return try {
            val o = GSON.fromJsonObject<ExtractDto>(json).getOrNull() ?: return null
            val title = o.title?.trim().orEmpty()
            // SPEC-041: prefer HTML (paragraphs + in-body images) over plain text.
            val html = o.html?.trim().orEmpty()
            val text = o.text?.trim().orEmpty()
            val bodyRaw = when {
                html.length >= 40 -> html
                text.length >= 40 -> text
                else -> ""
            }
            // SPEC-057: strip website chrome from mixed HTML / plain text.
            val body = when {
                bodyRaw.contains('<') -> WebArticleChromeFilter.filterHtml(bodyRaw)
                else -> WebArticleChromeFilter.filter(bodyRaw)
            }
            // SPEC-228: cover must be a real image URL (not the article page).
            val cover = o.cover?.trim()
                ?.takeIf { WebArticleVideoThumb.isLikelyImageUrl(it) }
            val sanitizedBody = if (body.contains("<img", ignoreCase = true)) {
                WebArticleVideoThumb.sanitizeContentImages(body)
            } else {
                body
            }
            if (sanitizedBody.length < 40) null else {
                Extracted(
                    title.ifBlank {
                        appCtx.getString(R.string.x_web_reader_default_article_title)
                    },
                    sanitizedBody,
                    cover,
                )
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun createEphemeralBook(
        context: Context,
        pageUrl: String,
        extracted: Extracted,
        seriesKey: String = pageUrl,
        tocChapters: List<WebChapterHttpFetcher.TocChapter> = emptyList(),
    ): Book {
        val identity = seriesKey.ifBlank { pageUrl }.ifBlank { extracted.title }
        val hash = sha1(identity).take(16)
        val bookUrl = "browsesth-novel://$hash"
        appDb.bookDao.getBook(bookUrl)?.delete()

        val chapters = buildChapterList(pageUrl, extracted.title, tocChapters)
        val durIndex = chapters.indexOfFirst { it.url == pageUrl }.coerceAtLeast(0)

        val book = Book(
            bookUrl = bookUrl,
            name = extracted.title,
            author = appCtx.getString(R.string.x_web_reader_author_web),
            origin = ORIGIN,
            originName = appCtx.getString(R.string.x_web_reader_origin_browser),
            tocUrl = identity,
            // SPEC-160/164: no webpage image → color cover from enabled palette pool.
            coverUrl = extracted.coverUrl
                ?: CoverPaletteStore.pickForSeed(
                    appCtx,
                    extracted.title.ifBlank { pageUrl },
                ),
            customIntro = pageUrl,
            totalChapterNum = chapters.size,
            durChapterIndex = durIndex,
            durChapterPos = 0,
            durChapterTime = System.currentTimeMillis(),
            type = 0,
        )
        // SPEC-117: stay on reading list (已读); do not mark notShelf.
        book.addType(BookType.text)
        // SPEC-046: full-width in-body images for mixed article layout.
        book.setImageStyle(Book.imgStyleFull)
        // SPEC-210: do not force book-level scroll — global config + orientation
        // dual-page auto (SPEC-208) must be able to switch to slide in landscape.
        book.save()

        val entities = chapters.mapIndexed { index, ch ->
            BookChapter(
                url = ch.url,
                title = ch.title.ifBlank {
                    appCtx.getString(R.string.x_web_reader_chapter_index, index + 1)
                },
                bookUrl = bookUrl,
                index = index,
            )
        }
        appDb.bookChapterDao.insert(*entities.toTypedArray())
        // SPEC-044/216: normalize kept <img src>; drop image-dimension debug lines.
        val body = WebArticleDebugLineFilter.stripLines(
            WebArticleVideoThumb.sanitizeContentImages(
                normalizeMixedHtml(extracted.text, pageUrl),
            ),
        )
        BookHelp.saveText(book, entities[durIndex], body)
        prefetchNeighborChapters(book)
        return book
    }

    fun normalizeMixedHtml(raw: String, pageUrl: String): String {
        if (raw.isBlank()) return raw
        if (!raw.contains("<img", ignoreCase = true) && !raw.contains("<p", ignoreCase = true)) {
            return raw
        }
        val base = runCatching { URL(pageUrl) }.getOrNull()
        // SPEC-228: HtmlFormatter resolves relative srcs via java.net.URL, which throws
        // "unknown protocol: browsesth-jingshi" on our pseudo-scheme thumbs and aborts book
        // creation. Mask them, format, then restore.
        val masked = raw.replace(JINGSHI_SCHEME, JINGSHI_MASK)
        val formatted = runCatching {
            HtmlFormatter.formatKeepImg(masked, base)
        }.getOrDefault(masked)
        return formatted.replace(JINGSHI_MASK, JINGSHI_SCHEME).ifBlank { raw }
    }

    private const val JINGSHI_SCHEME = "browsesth-jingshi://"
    private const val JINGSHI_MASK = "https://jingshi.browsesth.invalid/"

    fun prefetchNeighborChapters(book: Book) {
        val chapters = appDb.bookChapterDao.getChapterList(book.bookUrl)
        if (chapters.size < 2) return
        val center = book.durChapterIndex.coerceIn(0, chapters.lastIndex)
        listOf(center - 1, center + 1).forEach { idx ->
            val ch = chapters.getOrNull(idx) ?: return@forEach
            if (BookHelp.getContent(book, ch) != null) return@forEach
            val text = runCatching {
                WebChapterHttpFetcher.fetchNovelChapterHtml(ch.url)
            }.getOrNull().orEmpty()
            if (text.length >= 40) {
                BookHelp.saveText(book, ch, normalizeMixedHtml(text, ch.url))
            }
        }
    }

    private fun buildChapterList(
        pageUrl: String,
        title: String,
        tocChapters: List<WebChapterHttpFetcher.TocChapter>,
    ): List<WebChapterHttpFetcher.TocChapter> {
        val pageKey = WebMangaImageFilter.normalizeUrl(pageUrl)
        if (tocChapters.size < 2) {
            return listOf(
                WebChapterHttpFetcher.TocChapter(
                    title.ifBlank { appCtx.getString(R.string.x_web_reader_chapter_body) },
                    pageUrl,
                ),
            )
        }
        val normalized = tocChapters
            .map { it.copy(url = it.url.trim()) }
            .filter { it.url.startsWith("http") }
            .distinctBy { WebMangaImageFilter.normalizeUrl(it.url) }
        val hasCurrent = normalized.any {
            WebMangaImageFilter.normalizeUrl(it.url) == pageKey
        }
        return if (!hasCurrent) {
            listOf(
                WebChapterHttpFetcher.TocChapter(
                    title.ifBlank { appCtx.getString(R.string.x_web_reader_current_chapter) },
                    pageUrl,
                ),
            ) + normalized
        } else {
            normalized.map {
                if (WebMangaImageFilter.normalizeUrl(it.url) == pageKey) {
                    it.copy(url = pageUrl, title = title.ifBlank { it.title })
                } else {
                    it
                }
            }
        }
    }

    private fun unwrapJsString(raw: String): String? {
        val s = raw.trim()
        if (s.startsWith("\"") && s.endsWith("\"")) {
            return try {
                GSON.fromJson(s, String::class.java)
            } catch (_: Throwable) {
                s.trim('"')
            }
        }
        return s
    }

    private fun sha1(s: String): String {
        val d = MessageDigest.getInstance("SHA-1").digest(s.toByteArray())
        return d.joinToString("") { "%02x".format(it) }
    }
}
