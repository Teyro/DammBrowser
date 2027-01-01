package de.oejendorferdamm.dammbrowser.engine

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.View
import de.oejendorferdamm.dammbrowser.kern.Downloads
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse

/** GeckoView von Mozilla (Firefox-Engine) – bringt die Engine selbst mit, auch auf Android 8 aktuell */
class GeckoEngine(a: Activity, private val e: Ereignisse) : Engine {
    private val laufzeit = runtime(a)
    private val sitzung = GeckoSession(GeckoSessionSettings.Builder().allowJavascript(true).useTrackingProtection(true).build())
    private val view = GeckoView(a)
    override val ansicht: View get() = view
    private val fragen = GeckoFragen(a, e)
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
                val ok = ERLAUBT.any { url.startsWith(it) } && e.darf(url)
                return GeckoResult.fromValue(if (ok) AllowOrDeny.ALLOW else AllowOrDeny.DENY)
            }
            // Neues Fenster/Pop-up → im selben Fenster öffnen
            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? { session.loadUri(uri); return null }
            // Ohne eigene Fehlerseite bliebe der Bildschirm weiß
            override fun onLoadError(session: GeckoSession, uri: String?, error: WebRequestError): GeckoResult<String> = GeckoResult.fromValue(FEHLERSEITE)
        }
        sitzung.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) { letzterTitel = null; e.titel("") }
            override fun onProgressChange(session: GeckoSession, progress: Int) = e.fortschritt(progress)
            override fun onPageStop(session: GeckoSession, success: Boolean) { e.fortschritt(100); if (success) letzteAdresse?.let { e.fertig(it, letzterTitel) } }
        }
        sitzung.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) { letzterTitel = title; title?.let(e.titel) }
            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) = e.vollbild(fullScreen, null)
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val body = response.body ?: return
                val mime = response.headers["Content-Type"]?.substringBefore(';')?.trim()
                val name = Downloads.dateiname(response.uri, response.headers["Content-Disposition"])
                haupt.post { e.download(DownloadQuelle(name, mime) { body }) }
            }
            override fun onCrash(session: GeckoSession) { haupt.post { e.abgestuerzt() } }
            override fun onKill(session: GeckoSession) { haupt.post { e.abgestuerzt() } }
        }
        sitzung.promptDelegate = fragen
        sitzung.open(laufzeit)
        view.setSession(sitzung)
    }

    override fun laden(url: String) = sitzung.loadUri(url)
    override fun aktiv(an: Boolean) = sitzung.setActive(an)
    override fun zurueck() = sitzung.goBack()
    override fun vor() = sitzung.goForward()
    override fun neuLaden() = sitzung.reload()
    override fun zoom(faktor: Float) { laufzeit.settings.setFontSizeFactor(faktor) }
    override fun vollbildAus() = sitzung.exitFullScreen()

    override fun bild(fertig: (Bitmap?) -> Unit) {
        try {
            view.capturePixels().accept({ b -> haupt.post { fertig(b) } }, { _ -> haupt.post { fertig(null) } })
        } catch (_: IllegalStateException) { fertig(null) }   // noch nichts gezeichnet
    }

    override fun abmelden() { laufzeit.storageController.clearData(StorageController.ClearFlags.ALL) }

    override fun zerstoeren() { fragen.schliessen(); view.releaseSession(); sitzung.close() }

    companion object {
        private val ERLAUBT = listOf("http://", "https://", "about:", "data:", "blob:")
        private val FEHLERSEITE = "data:text/html;charset=utf-8," + android.net.Uri.encode(
            "<html lang=de><meta name=viewport content='width=device-width'><title>Nicht erreichbar</title>" +
                "<body style='font:22px sans-serif;text-align:center;margin-top:18vh;color:#1F2124'>" +
                "<h1>Seite nicht erreichbar</h1><p>Adresse und Internet prüfen, dann oben auf ↻ tippen.</p></body></html>")

        private var rt: GeckoRuntime? = null
        /** Es darf nur eine Laufzeit je Prozess geben (nur vom Haupt-Thread) */
        private fun runtime(c: Context): GeckoRuntime = rt ?: GeckoRuntime.create(c.applicationContext, GeckoRuntimeSettings.Builder()
            .consoleOutput(false)
            .aboutConfigEnabled(false)
            .fissionEnabled(false)   // keine eigenen Prozesse für eingebettete Seiten
            .contentBlocking(Tempo.werbungWeg())
            .apply { Tempo.vorgaben(c)?.let(::configFilePath) }
            .build()).also { rt = it }
    }
}
