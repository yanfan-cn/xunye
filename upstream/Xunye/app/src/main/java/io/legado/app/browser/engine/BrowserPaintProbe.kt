package io.legado.app.browser.engine

import org.json.JSONObject
import org.json.JSONTokener

/**
 * SPEC-301: 「DOM 上有内容」的判定。
 *
 * SPEC-282/300 用「文本 <8 字且无 img/video/iframe」来判定空白页，遇到
 * “DOM 有内容但一帧都没画上屏”的页面永远不成立（现场页面里就有 img）。
 * 这里只回答一个问题：页面在 DOM 上确实有实质内容吗？是否绘制由像素采样回答。
 */
object BrowserPaintProbe {

    /**
     * 读取当前文档是否有实质内容。只读 DOM，不修改页面、不恢复滚动位置。
     * 返回 JSON 字符串：readyState / body.scrollHeight / 正文长度 / 是否有媒体元素。
     */
    val CONTENT_PROBE_JS: String = """
        (function(){
          try{
            var b=document.body;
            var t=b?(b.innerText||'').trim():'';
            var m=b?b.querySelector('img,video,canvas,svg,iframe'):null;
            return JSON.stringify({r:document.readyState,sh:b?b.scrollHeight:0,t:t.length,m:m?1:0});
          }catch(e){return ''}
        })()
    """.trimIndent()

    /**
     * true = 页面在 DOM 上确实有内容。
     * 回调拿到的是 JS 返回值原文（字符串结果带引号），这里先解一层 JSON 字符串。
     */
    fun hasContent(raw: String?): Boolean {
        val payload = unwrapJsonString(raw) ?: return false
        val json = runCatching { JSONObject(payload) }.getOrNull() ?: return false
        if (json.optString("r") == "loading") return false
        val scrollHeight = json.optInt("sh", 0)
        val textLength = json.optInt("t", 0)
        val hasMedia = json.optInt("m", 0) == 1
        return scrollHeight >= 400 || textLength >= 200 || hasMedia
    }

    /** Chromium 把 JS 字符串结果包成 JSON 字符串字面量；这里去掉外层引号与转义。 */
    private fun unwrapJsonString(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val value = runCatching { JSONTokener(text).nextValue() }.getOrNull()
        if (value is String) return value
        // 兜底：已是裸 JSON 对象（部分内核直接返回对象原文）。
        return text.takeIf { it.startsWith("{") }
    }
}
