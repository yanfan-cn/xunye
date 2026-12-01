package io.legado.app.ui.book.info

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookInfoIntroLinkTest {

    @Test
    fun singleHttpUrlIsTappable() {
        assertEquals(
            "https://example.com/book/1",
            bookIntroWebLink("https://example.com/book/1"),
        )
        assertEquals(
            "http://example.com/a?b=1",
            bookIntroWebLink("  http://example.com/a?b=1  "),
        )
    }

    @Test
    fun proseOrMultipleUrlsAreNotTappable() {
        assertNull(bookIntroWebLink("这是一本书的简介"))
        assertNull(bookIntroWebLink("https://a.example/ https://b.example/"))
        assertNull(bookIntroWebLink("ftp://example.com/file"))
        assertNull(bookIntroWebLink(""))
    }
}
