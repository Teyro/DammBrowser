package de.oejendorferdamm.dammbrowser.engine

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import java.net.HttpURLConnection
import java.net.URL

/** Die eingebaute Android-WebView (Chromium) – klein und schnell, wenn sie aktuell ist */
@SuppressLint("SetJavaScriptEnabled")
class WebViewEngine(a: Activity, private val e: Ereignisse) : Engine {
    private val web = WebView(a)
    override val ansicht: View get() = web
    private var vollbildEnde: WebChromeClient.CustomViewCallback? = null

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
                return request.isForMainFrame && !e.darf(url)   // eingebettete Rahmen: wie in der Firefox-Variante nicht prüfen
            }
            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) { e.titel(""); e.adresse(url); nav() }
            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) { e.adresse(url); nav() }
            override fun onPageFinished(view: WebView, url: String) { nav(); e.fertig(url, view.title) }
            // Ohne true beendet Android die ganze App
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                Handler(Looper.getMainLooper()).post { e.abgestuerzt() }
                return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) = e.fortschritt(newProgress)
            override fun onReceivedTitle(view: WebView, title: String?) { title?.let(e.titel) }
            override fun onShowCustomView(view: View, callback: CustomViewCallback) { vollbildEnde = callback; e.vollbild(true, view) }
            override fun onHideCustomView() { vollbildEnde = null; e.vollbild(false, null) }
            override fun onShowFileChooser(view: WebView, fertig: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                e.dateien(p.acceptTypes.toList(), p.mode == FileChooserParams.MODE_OPEN_MULTIPLE) { l -> fertig.onReceiveValue(if (l.isEmpty()) null else l.toTypedArray()) }
                return true
            }
        }
        web.setDownloadListener { url, agent, disposition, mime, _ ->
            val name = URLUtil.guessFileName(url, disposition, mime)
            e.download(DownloadQuelle(name, mime) {
                (URL(url).openConnection() as HttpURLConnection).run {
                    connectTimeout = 30_000
                    readTimeout = 60_000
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
    override fun vollbildAus() { vollbildEnde?.onCustomViewHidden() }

    override fun bild(fertig: (Bitmap?) -> Unit) = fertig(try {
        Bitmap.createBitmap(web.width.coerceAtLeast(1), web.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888).also { web.draw(Canvas(it)) }
    } catch (_: Throwable) { null })

    private fun logins() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
    }

    override fun abmelden() {
        logins()
        // Die eben verworfene Seite endet erst kurz danach und kann bis dahin noch ein Cookie ablegen
        Handler(Looper.getMainLooper()).postDelayed(::logins, 1000)
        web.clearCache(true)
        web.clearFormData()
    }

    override fun zerstoeren() {
        web.stopLoading()
        (web.parent as? ViewGroup)?.removeView(web)   // destroy() nur ausgehängt erlaubt
        web.destroy()
    }
}
