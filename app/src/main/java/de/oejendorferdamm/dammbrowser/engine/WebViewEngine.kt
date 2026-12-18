package de.oejendorferdamm.dammbrowser.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import java.net.HttpURLConnection
import java.net.URL

/** Die eingebaute Android-WebView (Chromium) – klein und schnell, wenn sie aktuell ist */
@SuppressLint("SetJavaScriptEnabled")
class WebViewEngine(context: Context, private val e: Ereignisse) : Engine {
    override val name = "WebView"
    private val web = WebView(context)
    override val ansicht: View get() = web

    init {
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mediaPlaybackRequiresUserGesture = true
            setSupportMultipleWindows(false)   // Pop-ups öffnen im selben Fenster
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (!url.startsWith("http://") && !url.startsWith("https://")) return true   // keine fremden Apps (intent:, market: …)
                return !e.darf(url)
            }
            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) { e.adresse(url); nav() }
            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) { e.adresse(url); nav() }
            override fun onPageFinished(view: WebView, url: String) { nav(); e.fertig(url, view.title) }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) = e.fortschritt(newProgress)
            override fun onReceivedTitle(view: WebView, title: String?) { title?.let(e.titel) }
        }
        web.setDownloadListener { url, agent, disposition, mime, _ ->
            val name = URLUtil.guessFileName(url, disposition, mime)
            e.download(DownloadQuelle(name, mime) {
                (URL(url).openConnection() as HttpURLConnection).run {
                    setRequestProperty("User-Agent", agent)
                    CookieManager.getInstance().getCookie(url)?.let { setRequestProperty("Cookie", it) }
                    inputStream
                }
            })
        }
    }

    private fun nav() = e.navigation(web.canGoBack(), web.canGoForward())

    override fun laden(url: String) = web.loadUrl(url)
    override fun zurueck() { if (web.canGoBack()) web.goBack() }
    override fun vor() { if (web.canGoForward()) web.goForward() }
    override fun neuLaden() = web.reload()
    override fun zoom(faktor: Float) { web.settings.textZoom = (faktor * 100).toInt() }

    override fun bild(fertig: (Bitmap?) -> Unit) = fertig(try {
        Bitmap.createBitmap(web.width.coerceAtLeast(1), web.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888).also { web.draw(Canvas(it)) }
    } catch (_: Throwable) { null })

    override fun abmelden() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        web.clearCache(true)
        web.clearFormData()
        web.clearHistory()
        nav()
    }

    override fun zerstoeren() { web.stopLoading(); web.destroy() }

    companion object {
        /** Hauptversion der eingebauten WebView (0 = unbekannt) */
        fun version(): Int = try {
            WebView.getCurrentWebViewPackage()?.versionName?.substringBefore('.')?.toIntOrNull() ?: 0
        } catch (_: Throwable) { 0 }
    }
}
