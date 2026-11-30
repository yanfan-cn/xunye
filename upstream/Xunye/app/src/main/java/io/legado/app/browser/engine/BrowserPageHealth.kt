package io.legado.app.browser.engine

/**
 * SPEC-282: one-shot blank page watchdog. It only decides whether an already
 * finished http(s) page is empty enough to justify a single automatic reload.
 */
object BrowserPageHealth {
    const val BLANK_PREFIX = "BROWSESTH_BLANK:"

    /**
     * Delayed probe: a page with no visible text and no media/iframe is treated as
     * blank. Runs once after load, never on hidden documents.
     */
    val BLANK_PROBE_JS: String = """
        (function(){
          setTimeout(function(){
            try{
              if(document.visibilityState==='hidden')return;
              var b=document.body;
              var text=b?(b.innerText||'').trim():'';
              var media=b?b.querySelector('img,video,canvas,svg,iframe'):null;
              if(text.length<8 && !media){
                console.log('$BLANK_PREFIX'+encodeURIComponent(location.href||''));
              }
            }catch(e){}
          },1200);
        })();
    """.trimIndent()

    fun isEligibleUrl(url: String?): Boolean {
        val value = url?.trim().orEmpty()
        if (!value.startsWith("http://") && !value.startsWith("https://")) return false
        if (value == "about:blank") return false
        return true
    }

    /** True only once per URL; the caller owns the last-retried value. */
    fun shouldAutoReload(url: String?, lastRetriedUrl: String?): Boolean {
        if (!isEligibleUrl(url)) return false
        return url != lastRetriedUrl
    }
}
