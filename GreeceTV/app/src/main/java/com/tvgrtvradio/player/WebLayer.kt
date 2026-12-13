package com.tvgrtvradio.player

import android.annotation.SuppressLint
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayInputStream
import java.util.Locale

/** A web source being opened in the player: invisible while digging, full screen in page mode. */
data class WebSession(
    val id: Int,
    val url: String,
    val desktop: Boolean,
    /** Looking for the video address (true) or showing the page itself (false). */
    val sniff: Boolean,
    /** YouTube embed: loaded inside a small HTML page so the player gets a referrer. */
    val embed: Boolean = false,
)

/**
 * Hosts the WebView used for web sources. While [WebSession.sniff] is on it catches the first
 * stream request (HLS/DASH/MP4) and reports it; ad and tracker hosts are blocked in every mode.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebLayer(session: WebSession?, onFound: (Int, String, Map<String, String>) -> Unit, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(Color.BLACK)
                isFocusable = false
                isFocusableInTouchMode = false
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                webChromeClient = WebChromeClient()
                tag = Holder(this, onFound)
            }
        },
        update = { view -> (view.tag as Holder).apply(session, onFound) },
        onRelease = { view ->
            (view.tag as Holder).stop()
            view.stopLoading()
            view.loadUrl("about:blank")
            view.destroy()
        },
    )
}

private class Holder(private val web: WebView, var onFound: (Int, String, Map<String, String>) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val defaultUa = web.settings.userAgentString
    @Volatile private var current: WebSession? = null
    @Volatile private var reported = false

    private val nudge = object : Runnable {
        override fun run() {
            val s = current ?: return
            web.evaluateJavascript(if (s.sniff) AUTOPLAY_JS else ISOLATE_JS, null)
            main.postDelayed(this, if (s.sniff) 1_500 else 3_000)
        }
    }

    init {
        web.addJavascriptInterface(Bridge(), "GTV")
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val url = request.url
                if (isAd(url)) return EMPTY()
                val s = current
                if (s != null && s.sniff && !reported && isStream(url)) {
                    val headers = HashMap(request.requestHeaders ?: emptyMap())
                    CookieManager.getInstance().getCookie(url.toString())?.let { headers["Cookie"] = it }
                    if (headers.keys.none { it.equals("User-Agent", true) }) headers["User-Agent"] = web.settings.userAgentString
                    if (headers.keys.none { it.equals("Referer", true) }) headers["Referer"] = s.url
                    report(s.id, url.toString(), headers)
                }
                return null
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                // Block pop-up / redirect ads to other apps (intent:, market: …).
                request.url.scheme !in setOf("http", "https")
        }
    }

    fun apply(session: WebSession?, callback: (Int, String, Map<String, String>) -> Unit) {
        onFound = callback
        val previous = current
        if (session?.id == previous?.id) {
            // Same session switched from digging to showing the page.
            if (session != null && previous != null && session.sniff != previous.sniff) {
                current = session
                web.visibility = View.VISIBLE
            }
            return
        }
        stop()
        current = session
        reported = false
        if (session == null) {
            web.loadUrl("about:blank")
            return
        }
        web.settings.userAgentString = if (session.desktop) YouTubeLive.DESKTOP_UA else defaultUa
        if (session.embed) {
            val html = """<html><body style="margin:0;background:#000"><iframe src="${session.url}"
                |style="position:fixed;inset:0;width:100%;height:100%;border:0" allow="autoplay; encrypted-media"
                |allowfullscreen></iframe></body></html>""".trimMargin()
            web.loadDataWithBaseURL("https://tvgrtvradio.app/", html, "text/html", "utf-8", null)
        } else {
            web.loadUrl(session.url)
        }
        main.postDelayed(nudge, 1_500)
    }

    fun stop() {
        main.removeCallbacks(nudge)
        current = null
    }

    private fun report(id: Int, url: String, headers: Map<String, String>) {
        reported = true
        main.post { if (current?.id == id) onFound(id, url, headers) }
    }

    inner class Bridge {
        /** Called by the page script when a <video> has a direct http(s) stream source. */
        @JavascriptInterface
        fun found(src: String) {
            val s = current ?: return
            val uri = Uri.parse(src)
            if (s.sniff && !reported && uri.scheme in setOf("http", "https") && isStream(uri)) {
                report(s.id, src, mapOf("Referer" to s.url, "User-Agent" to web.settings.userAgentString))
            }
        }
    }

    companion object {
        private val EMPTY = { WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0))) }

        private val adHosts = listOf(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google",
            "google-analytics.com", "googletagmanager.com", "googletagservices.com", "imasdk.googleapis.com",
            "adnxs.com", "taboola.com", "outbrain.com", "criteo.", "amazon-adsystem.com", "pubmatic.com",
            "rubiconproject.com", "openx.net", "scorecardresearch.com", "facebook.net", "connect.facebook",
            "popads", "propellerads", "onclickads", "exoclick", "juicyads", "adsterra", "adcash", "hilltopads",
            "popcash", "mgid.com", "teads.tv", "smartadserver", "adform.net", "yieldlove", "quantserve",
            "hotjar", "clarity.ms", "onesignal", "pushwoosh", "a-ads.com", "monetag", "highperformanceformat",
        )

        fun isAd(url: Uri): Boolean {
            val host = url.host?.lowercase(Locale.ROOT) ?: return false
            return adHosts.any { host.contains(it) }
        }

        fun isStream(url: Uri): Boolean {
            val host = url.host?.lowercase(Locale.ROOT) ?: return false
            if (isAd(url) || host.contains("googlevideo") || host.contains("youtube")) return false
            val path = url.path?.lowercase(Locale.ROOT) ?: return false
            return path.endsWith(".m3u8") || path.endsWith(".mpd") || path.contains(".m3u8") ||
                path.endsWith("/manifest") || path.endsWith(".flv") ||
                (path.endsWith(".mp4") && "live" in (url.toString().lowercase(Locale.ROOT)))
        }

        /** Mute-free autoplay nudge: press common play buttons, start videos, report direct sources. */
        private const val AUTOPLAY_JS = """
            (function(){try{
              var docs=[document];document.querySelectorAll('iframe').forEach(function(f){try{if(f.contentDocument)docs.push(f.contentDocument)}catch(e){}});
              docs.forEach(function(d){
                d.querySelectorAll('.vjs-big-play-button,.jw-icon-display,.plyr__control--overlaid,.fp-play,.play-button,.ytp-large-play-button,[aria-label*=Play],[class*=play-btn],[class*=playbtn]').forEach(function(b){try{b.click()}catch(e){}});
                d.querySelectorAll('video').forEach(function(v){try{v.play();var s=v.currentSrc||v.src;if(s&&s.indexOf('http')==0)GTV.found(s)}catch(e){}});
                d.querySelectorAll('video source').forEach(function(s){if(s.src&&s.src.indexOf('http')==0)GTV.found(s.src)});
              });
            }catch(e){}})();"""

        /** Page mode: make the biggest video (or player iframe) fill the screen and hide the rest. */
        private const val ISOLATE_JS = """
            (function(){try{
              document.querySelectorAll('button,a,[role=button]').forEach(function(b){var t=(b.innerText||'').trim().toLowerCase();
                if(/^(απόρριψη όλων|απόρριψη|reject all|reject|ablehnen|alle ablehnen|decline)$/.test(t)){try{b.click()}catch(e){}}});
              var best=null,area=0;
              document.querySelectorAll('video,iframe').forEach(function(e){var r=e.getBoundingClientRect();var a=r.width*r.height;if(a>area){area=a;best=e}});
              if(!best||best.dataset.gtv)return;
              best.dataset.gtv='1';
              var css='position:fixed!important;left:0!important;top:0!important;width:100vw!important;height:100vh!important;z-index:2147483647!important;background:#000!important;border:0!important;margin:0!important;max-width:none!important;max-height:none!important';
              best.setAttribute('style',css);
              var p=best.parentElement;while(p&&p!==document.body){p.style.setProperty('transform','none','important');p.style.setProperty('overflow','visible','important');p=p.parentElement}
              document.documentElement.style.setProperty('overflow','hidden','important');
              if(best.tagName==='VIDEO'){best.controls=false;try{best.play()}catch(e){}}
            }catch(e){}})();"""
    }
}
