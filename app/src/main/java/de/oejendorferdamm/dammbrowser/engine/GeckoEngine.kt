package de.oejendorferdamm.dammbrowser.engine

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.View
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebResponse

/** GeckoView von Mozilla (Firefox-Engine) – bringt die Engine selbst mit, auch auf Android 8 aktuell */
class GeckoEngine(context: Context, private val e: Ereignisse) : Engine {
    override val name = "Gecko"
    private val laufzeit = runtime(context)
    private val sitzung = GeckoSession(GeckoSessionSettings.Builder().allowJavascript(true).build())
    private val view = GeckoView(context)
    override val ansicht: View get() = view
    private var zurueckGeht = false
    private var vorGeht = false
    private val haupt = Handler(Looper.getMainLooper())
    private var letzteAdresse: String? = null
    private var letzterTitel: String? = null

    init {
        sitzung.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(session: GeckoSession, url: String?, perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>, hasUserGesture: Boolean) {
                if (url != null) { letzteAdresse = url; e.adresse(url) }
            }
            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) { zurueckGeht = canGoBack; e.navigation(zurueckGeht, vorGeht) }
            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) { vorGeht = canGoForward; e.navigation(zurueckGeht, vorGeht) }
            override fun onLoadRequest(session: GeckoSession, request: GeckoSession.NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny> {
                val url = request.uri
                val ok = (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("about:") || url.startsWith("data:") || url.startsWith("blob:")) && e.darf(url)
                return GeckoResult.fromValue(if (ok) AllowOrDeny.ALLOW else AllowOrDeny.DENY)
            }
            // Neues Fenster/Pop-up → im selben Fenster öffnen
            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? { session.loadUri(uri); return null }
        }
        sitzung.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onProgressChange(session: GeckoSession, progress: Int) = e.fortschritt(progress)
            override fun onPageStop(session: GeckoSession, success: Boolean) { e.fortschritt(100); letzteAdresse?.let { e.fertig(it, letzterTitel) } }
        }
        sitzung.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) { letzterTitel = title; title?.let(e.titel) }
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val body = response.body ?: return
                val mime = response.headers["Content-Type"]?.substringBefore(';')?.trim()
                val name = dateiname(response.uri, response.headers["Content-Disposition"])
                haupt.post { e.download(DownloadQuelle(name, mime) { body }) }
            }
        }
        sitzung.open(laufzeit)
        view.setSession(sitzung)
    }

    override fun laden(url: String) { letzteAdresse = url; sitzung.loadUri(url) }
    override fun zurueck() = sitzung.goBack()
    override fun vor() = sitzung.goForward()
    override fun neuLaden() = sitzung.reload()
    override fun zoom(faktor: Float) { laufzeit.settings.setFontSizeFactor(faktor) }

    override fun bild(fertig: (Bitmap?) -> Unit) {
        view.capturePixels().accept({ b -> haupt.post { fertig(b) } }, { _ -> haupt.post { fertig(null) } })
    }

    override fun abmelden() {
        laufzeit.storageController.clearData(StorageController.ClearFlags.ALL)
        sitzung.purgeHistory()
    }

    override fun zerstoeren() { view.releaseSession(); sitzung.close() }

    companion object {
        @Volatile private var rt: GeckoRuntime? = null
        /** Es darf nur eine Laufzeit je Prozess geben */
        fun runtime(c: Context): GeckoRuntime = rt ?: synchronized(this) {
            rt ?: GeckoRuntime.create(c.applicationContext, GeckoRuntimeSettings.Builder()
                .consoleOutput(false)
                .aboutConfigEnabled(false)
                .build()).also { rt = it }
        }

        fun dateiname(url: String, disposition: String?): String =
            disposition?.let { Regex("filename\\*?=(?:UTF-8'')?\"?([^\";]+)").find(it)?.groupValues?.get(1) }
                ?.let { java.net.URLDecoder.decode(it, "UTF-8") }
                ?: url.substringBefore('?').substringAfterLast('/').ifBlank { "download" }
    }
}
