package io.legado.app.browser.engine

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/** SPEC-145 R8/R9：视频嗅探与页面媒体诊断日志。 */
private const val DIAG_TAG = "Diag146"

/**
 * SPEC-132: a playable media URL sniffed from the browser session.
 */
data class BrowserVideoOffer(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val pageUrl: String = "",
    val title: String = "",
    val isHls: Boolean = false,
)

/**
 * Latest detected offer for the active browser session (UI collects this).
 */
object BrowserVideoOfferBus {
    private val _offers = MutableStateFlow<List<BrowserVideoOffer>>(emptyList())

    /** SPEC-143: every media URL sniffed for the current page (newest first,
     *  deduped by URL, capped at 20) — powers the player's picker menu. */
    val offers: StateFlow<List<BrowserVideoOffer>> = _offers.asStateFlow()

    private val _offer = MutableStateFlow<BrowserVideoOffer?>(null)
    val offer: StateFlow<BrowserVideoOffer?> = _offer.asStateFlow()

    @Volatile
    private var lastPublishedUrl: String = ""

    /** SPEC-283: active browser session/page. Offers from other tabs are stale. */
    @Volatile
    private var activeSessionKey: String? = null

    @Volatile
    private var activePageKey: String? = null

    /** SPEC-283: monotonically increasing per page load; lets old callbacks be rejected. */
    @Volatile
    private var pageGeneration: Long = 0L

    /** SPEC-166: best rank already kept for a dedupe key. */
    private val ranks = HashMap<String, Int>()

    /**
     * SPEC-283: start a new page/session and drop every previous offer. Returns the
     * new generation for callers that want to tag asynchronous callbacks.
     */
    fun beginPage(sessionKey: String?, pageUrl: String?): Long {
        synchronized(this) {
            activeSessionKey = sessionKey
            activePageKey = pageKey(pageUrl)
            pageGeneration += 1
            clearLocked()
            return pageGeneration
        }
    }

    fun currentGeneration(): Long = pageGeneration

    fun publish(
        offer: BrowserVideoOffer,
        sessionKey: String? = null,
        generation: Long? = null,
    ) {
        synchronized(this) {
            if (generation != null && generation != pageGeneration) return
            if (!sessionKey.isNullOrBlank() &&
                !activeSessionKey.isNullOrBlank() &&
                sessionKey != activeSessionKey
            ) {
                return
            }
            val offerPage = pageKey(offer.pageUrl)
            if (offerPage != null && activePageKey != null && offerPage != activePageKey) {
                // Same host, different article/route: never leak A's video into B.
                return
            }
            publishLocked(offer)
        }
    }

    private fun publishLocked(offer: BrowserVideoOffer) {
        val raw = offer.url.trim()
        if (raw.isEmpty() || isRejectedMediaUrl(raw)) return
        val url = stripRequestOnlyQuery(raw)
        val sniff = classifyPlayableUrl(url, offer.pageUrl) ?: return
        val key = sniff.dedupeKey
        val rank = sniff.rank
        val prev = ranks[key]
        // SPEC-217: same key + equal/lower rank — still merge Cookie/Referer into the kept offer
        // (JS video-src hooks often publish first with empty headers and would block intercept).
        if (prev != null && rank < prev) {
            mergeHeadersIntoExisting(key, offer.headers)
            return
        }
        if (prev != null && rank == prev) {
            mergeHeadersIntoExisting(key, offer.headers)
            return
        }
        ranks[key] = rank
        val prior = _offers.value.firstOrNull { existing ->
            val existingKey = classifyPlayableUrl(existing.url, existing.pageUrl)?.dedupeKey
                ?: normalizeVideoKey(existing.url)
            existingKey == key
        }
        val published = offer.copy(
            url = url,
            headers = if (prior != null) {
                BrowserVideoMedia.mergeHeaders(prior.headers, offer.headers)
            } else {
                offer.headers
            },
        // SPEC-226: path-only .m3u8（query 内含 tracking beacon）；SPEC-232: 恢复 query
        // 匹配——大量站点流地址写在查询参数里，收窄导致判非视频；trace/beacon 由
        // isRejectedMediaUrl 黑名单挡掉，两不冲突。
        isHls = offer.isHls || sniff.isHls ||
            url.contains(".m3u8", ignoreCase = true),
        )
        // SPEC-143: maintain the per-page list (dedupe, newest first).
        // SPEC-145 R8 / SPEC-166: same normalized key, or the same YouTube watch id.
        val deduped = _offers.value.filterNot { existing ->
            val existingKey = classifyPlayableUrl(existing.url, existing.pageUrl)?.dedupeKey
                ?: normalizeVideoKey(existing.url)
            existingKey == key
        }
        Log.i(
            DIAG_TAG,
            "publish key=$key rank=$rank size=${deduped.size + 1}",
        )
        val next = (listOf(published) + deduped).take(20)
        _offers.value = next
        lastPublishedUrl = url
        // SPEC-226: default capsule/player target = highest rank (腾讯高清优先), not newest.
        _offer.value = bestOffer(next) ?: published
    }

    /** SPEC-226: pick the highest-ranked sniff among current page offers. */
    private fun bestOffer(list: List<BrowserVideoOffer>): BrowserVideoOffer? {
        if (list.isEmpty()) return null
        return list.maxWithOrNull(
            compareBy<BrowserVideoOffer> {
                classifyPlayableUrl(it.url, it.pageUrl)?.rank ?: 0
            }.thenBy { it.url },
        )
    }

    /** SPEC-217: fold useful request headers into the offer already kept for [key]. */
    private fun mergeHeadersIntoExisting(key: String, incoming: Map<String, String>) {
        if (incoming.isEmpty()) return
        val list = _offers.value.toMutableList()
        val idx = list.indexOfFirst { existing ->
            val existingKey = classifyPlayableUrl(existing.url, existing.pageUrl)?.dedupeKey
                ?: normalizeVideoKey(existing.url)
            existingKey == key
        }
        if (idx < 0) return
        val cur = list[idx]
        val merged = BrowserVideoMedia.mergeHeaders(cur.headers, incoming)
        if (merged == cur.headers) return
        val updated = cur.copy(headers = merged)
        list[idx] = updated
        _offers.value = list
        if (_offer.value?.let {
                val k = classifyPlayableUrl(it.url, it.pageUrl)?.dedupeKey
                    ?: normalizeVideoKey(it.url)
                k == key
            } == true
        ) {
            _offer.value = updated
        }
    }

    /** SPEC-145 R8: fragment 去除 + query 参数排序，弱化嗅探双路径的 URL 细节差异。
     * SPEC-147 R1: m3u8 链接再丢 scheme 与整个 query（token/签名参数每次请求都变，
     * 同路径必为同一播放列表），键 = 无 www 主机 + 路径。 */
    internal fun normalizeVideoKey(url: String): String {
        val trimmed = url.trim()
        val noFragment = trimmed.substringBefore('#')
        if (noFragment.contains(".m3u8", ignoreCase = true)) {
            return hlsKeyOf(noFragment)
        }
        val qIdx = noFragment.indexOf('?')
        if (qIdx < 0) return noFragment
        val base = noFragment.substring(0, qIdx)
        val query = noFragment.substring(qIdx + 1)
        val sorted = query.split('&').filter { it.isNotEmpty() }.sorted()
        return "$base?${sorted.joinToString("&")}"
    }

    /** SPEC-147 R1: hls key = lowercase host (strip www) + path, no scheme/query. */
    private fun hlsKeyOf(url: String): String {
        val noScheme = url.substringBefore('?').substringAfter("://")
        val host = noScheme.substringBefore('/').lowercase().removePrefix("www.")
        val rest = noScheme.substringAfter('/', missingDelimiterValue = "")
        return "$host/$rest".lowercase()
    }

    /** SPEC-135: drop stale offer (e.g. main-frame navigation to another site). */
    fun clear() {
        synchronized(this) {
            clearLocked()
        }
    }

    private fun clearLocked() {
        lastPublishedUrl = ""
        ranks.clear()
        _offer.value = null
        _offers.value = emptyList()
    }

    /** SPEC-283: host + path (ignore query/fragment/trailing slash). */
    private fun pageKey(url: String?): String? {
        val raw = url?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return runCatching {
            val u = java.net.URI(raw)
            val scheme = u.scheme?.lowercase()
            if (scheme != "http" && scheme != "https") return null
            val host = u.host?.lowercase()?.removePrefix("www.") ?: return null
            val path = (u.path ?: "/").trimEnd('/').ifBlank { "/" }
            "$host$path"
        }.getOrNull()
    }

    /** True when [offer] still belongs to [currentPageUrl] (same host + path). */
    fun belongsToPage(offer: BrowserVideoOffer?, currentPageUrl: String): Boolean {
        if (offer == null) return false
        val offerKey = pageKey(offer.pageUrl) ?: return false
        val pageKey = pageKey(currentPageUrl) ?: return false
        return offerKey == pageKey
    }

    /** SPEC-283: re-scan an already-loaded document (cache/click-to-play videos). */
    val RESCAN_JS: String = """
        (function(){
          var seen={},count=0;
          function emit(u){
            if(!u||count>=40||seen[u])return;
            seen[u]=1;
            if(u.indexOf('http://')===0||u.indexOf('https://')===0){
              count++;console.log('BROWSESTH_VIDEO:'+u);
            }
          }
          try{
            var vs=document.querySelectorAll('video');
            for(var i=0;i<vs.length;i++){
              emit(vs[i].currentSrc||vs[i].src||'');
              var ss=vs[i].querySelectorAll('source');
              for(var j=0;j<ss.length;j++)emit(ss[j].src||'');
            }
            var entries=performance.getEntriesByType('resource')||[];
            for(var k=0;k<entries.length&&count<40;k++){
              var u=entries[k].name||'';
              if(/\.(m3u8|mp4|webm|mkv|mpd)(\?|$)/i.test(u))emit(u);
            }
          }catch(e){}
        })();
    """.trimIndent()

    /**
     * SPEC-166: a direct media URL worth offering to the native player.
     * [rank] is higher for streams ExoPlayer can play with sound (progressive
     * MP4 / HLS) than for video-only DASH fragments. YouTube streams for the
     * same watch page share one key so the list does not fill with itags.
     */
    internal fun classifyPlayableUrl(url: String, pageUrl: String = ""): VideoSniff? {
        val trimmed = url.trim()
        val u = trimmed.lowercase()
        // SPEC-241: local playlist rebuilt from Tencent .ts segments.
        if (u.startsWith("file:") && (u.contains(".m3u8") || u.endsWith("m3u8"))) {
            return VideoSniff(trimmed, isHls = true, rank = 78, dedupeKey = normalizeVideoKey(trimmed))
        }
        if (!u.startsWith("http://") && !u.startsWith("https://")) return null
        if (isRejectedMediaUrl(u)) return null
        val path = u.substringBefore('#').substringBefore('?')
        val youtube = u.contains("googlevideo.com") && u.contains("videoplayback")
        // SPEC-226: query 曾误报 trace beacon；SPEC-232: 恢复 query 匹配，误报源已入黑名单。
        val isHls = path.contains(".m3u8") || u.contains(".m3u8")
        val isDash = path.endsWith(".mpd") || path.contains(".mpd")
        val isFile = path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".mkv") ||
            u.contains(".mp4") || u.contains(".webm") || u.contains(".mkv")
        val itag = queryParam(trimmed, "itag")
        // SPEC-178: keep listing googlevideo streams (prefer progressive). SPEC-176's
        // "progressive only" filter made ordinary YouTube pages show no capsule.
        if (!youtube && !isHls && !isDash && !isFile) return null
        val tencentFmt = tencentHlsFormatCode(path)
        val rank = when {
            itag == "22" -> 100
            itag == "18" -> 90
            itag != null && itag in PROGRESSIVE_ITAGS -> 80
            // SPEC-226: 腾讯 f307110 > f306110 > f304110 → 默认高清。
            tencentFmt != null -> 70 + (tencentFmt / 1000).coerceIn(0, 99)
            // SPEC-241: prefer local file playlist slightly above remote inferred HLS.
            isHls -> 70
            isDash -> 60
            isFile -> 50
            youtube -> 25
            else -> 20
        }
        val key = if (youtube) {
            val watch = queryParam(pageUrl, "v")
                ?: pageUrl.substringBefore('#').substringBefore('?').ifBlank { queryParam(trimmed, "id").orEmpty() }
            "gv:$watch"
        } else {
            normalizeVideoKey(trimmed)
        }
        return VideoSniff(trimmed, isHls, rank, key)
    }

    /** SPEC-226: `….f307110.ts.m3u8` → 307110；非腾讯档位返回 null。 */
    internal fun tencentHlsFormatCode(pathOrUrl: String): Int? {
        val path = pathOrUrl.lowercase().substringBefore('#').substringBefore('?')
        val m = TENCENT_FMT_REGEX.find(path) ?: return null
        return m.groupValues[1].toIntOrNull()
    }

    internal data class VideoSniff(
        val url: String,
        val isHls: Boolean,
        val rank: Int,
        val dedupeKey: String,
    )

    private val PROGRESSIVE_ITAGS = setOf("18", "22", "37", "38", "59", "78")

    private val TENCENT_FMT_REGEX = Regex("""\.f(\d{5,6})\.(?:ts\.)?m3u8""")

    /** SPEC-241: `07_szg_….f306310.1.ts` or `szg_….f306310.1.ts`. Group1 = stem before `.1.ts`. */
    private val TENCENT_SEGMENT_FILE_REGEX =
        Regex("""^(?:\d+_)?(.+\.f\d{5,6})\.1\.ts$""", RegexOption.IGNORE_CASE)

    private fun isRejectedMediaUrl(url: String): Boolean {
        val u = url.lowercase()
        if (u.contains("mime=audio") || u.contains("mime%3daudio")) return true
        if (u.contains("mime=image") || u.contains("mime%3dimage") || u.contains("mime=text")) return true
        // SPEC-226: Tencent play-beacon returns a 1×1 gif; must never be a 净视 offer.
        if (u.contains("trace.qq.com") || u.contains("/bosskv")) return true
        val path = u.substringBefore('#').substringBefore('?')
        return path.endsWith(".ts") ||
            path.endsWith(".m4s") ||
            path.endsWith(".aac") ||
            path.endsWith(".vtt") ||
            path.endsWith(".jpg") ||
            path.endsWith(".jpeg") ||
            path.endsWith(".png") ||
            path.endsWith(".js") ||
            path.endsWith(".css") ||
            path.endsWith(".gif")
    }

    private fun queryParam(url: String, name: String): String? {
        val query = url.substringBefore('#').substringAfter('?', "")
        if (query.isEmpty()) return null
        for (part in query.split('&')) {
            val eq = part.indexOf('=')
            if (eq <= 0) continue
            if (part.substring(0, eq).equals(name, ignoreCase = true)) {
                return part.substring(eq + 1).takeIf { it.isNotEmpty() }
            }
        }
        return null
    }

    /**
     * SPEC-178: do not strip googlevideo `range`/`rn`/`rbuf` — signatures often
     * cover those keys; removing them caused play/download 403. Sniffed URL is
     * kept as Chromium requested it.
     */
    internal fun stripRequestOnlyQuery(url: String): String = url

    fun looksPlayable(url: String): Boolean {
        val u = url.lowercase()
        if (!u.startsWith("http://") && !u.startsWith("https://")) return false
        return u.contains(".m3u8") ||
            u.contains(".mp4") ||
            u.contains(".webm") ||
            u.contains(".mkv") ||
            u.contains("m3u8") ||
            u.contains("/video") ||
            u.contains("mime=video") ||
            // SPEC-241: Tencent HLS segments (used to infer playlist).
            TENCENT_SEGMENT_FILE_REGEX.containsMatchIn(u.substringBefore('#').substringBefore('?'))
    }

    /**
     * SPEC-241: 腾讯系 HLS 常经 P2P/SDK 拉流，`shouldInterceptRequest` 看不到 `.m3u8`，
     * 只能看到 `07_….f306310.1.ts` 分片。从分片反推远程播放列表（次选；优先本地 m3u8）：
     * `07_szg_….0b53….f306310.1.ts` → `0b53….f306310.ts.m3u8`（对齐 bosskv keyID）。
     */
    fun inferTencentPlaylistFromSegment(segmentUrl: String): String? {
        val trimmed = segmentUrl.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null
        val withoutFrag = trimmed.substringBefore('#')
        val afterScheme = withoutFrag.substringAfter("://")
        val authorityAndPath = afterScheme.substringBefore('?')
        val file = authorityAndPath.substringAfterLast('/')
        val match = TENCENT_SEGMENT_FILE_REGEX.matchEntire(file) ?: return null
        val stem = match.groupValues[1] // may include szg_6172_50001_ prefix
        val videoKey = TencentHlsLocalPlaylist.videoKeyFromStem(stem) ?: return null
        val dir = authorityAndPath.substringBeforeLast('/')
        val scheme = withoutFrag.substringBefore("://")
        return "$scheme://$dir/$videoKey.ts.m3u8"
    }

    fun parseHeaders(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        val trimmed = raw.trim()
        if (trimmed.startsWith("{")) {
            return runCatching {
                val obj = JSONObject(trimmed)
                buildMap {
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = obj.optString(k).trim()
                        if (k.isNotBlank() && v.isNotEmpty()) put(k, v)
                    }
                }
            }.getOrDefault(emptyMap())
        }
        return trimmed.lineSequence()
            .map { it.trim() }
            .filter { it.contains(':') }
            .mapNotNull { line ->
                val idx = line.indexOf(':')
                if (idx <= 0) null
                else line.substring(0, idx).trim() to line.substring(idx + 1).trim()
            }
            .filter { it.first.isNotEmpty() && it.second.isNotEmpty() }
            .toMap()
    }
}
