package io.legado.app.ui.about

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SPEC-281: fixed profile destinations and ordering. */
class AboutSocialLinksTest {

    @Test
    fun orderIsFixed() {
        assertEquals(
            listOf("Douyin", "Xiaohongshu", "Coolapk", "Bilibili"),
            AboutSocialPlatform.entries.map { it.name },
        )
    }

    @Test
    fun profileIdsMatchTheConfirmedLinks() {
        assertEquals(
            "snssdk1128://user/profile/" +
                "MS4wLjABAAAA7GN77MEcXZP95eNhxvgaoNkweZeOufgegd_34lIC1Y6vLnb1lLaVRIuUxKq31YIy",
            AboutSocialPlatform.Douyin.appUri,
        )
        assertEquals(
            "xhsdiscover://user/68c0d554000000001900c9bf",
            AboutSocialPlatform.Xiaohongshu.appUri,
        )
        assertEquals("coolmarket://u/33979031", AboutSocialPlatform.Coolapk.appUri)
        assertEquals("bilibili://space/109045145", AboutSocialPlatform.Bilibili.appUri)
    }

    @Test
    fun webFallbacksAreHttpsAndNonEmpty() {
        AboutSocialPlatform.entries.forEach { platform ->
            assertTrue(platform.webUrl.startsWith("https://"))
            assertTrue(platform.appUri.isNotBlank())
            assertTrue(platform.labelRes != 0)
            assertTrue(platform.iconRes != 0)
        }
    }
}
