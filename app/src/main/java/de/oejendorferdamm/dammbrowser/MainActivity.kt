/*
 * DammBrowser – Copyright (C) 2026 Teyro – GNU GPL v3 oder neuer, siehe LICENSE
 */
package de.oejendorferdamm.dammbrowser

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import de.oejendorferdamm.dammbrowser.engine.Engine
import de.oejendorferdamm.dammbrowser.engine.Ereignisse
import de.oejendorferdamm.dammbrowser.engine.GeckoEngine
import de.oejendorferdamm.dammbrowser.engine.WebViewEngine
import de.oejendorferdamm.dammbrowser.kern.Abgleich
import de.oejendorferdamm.dammbrowser.kern.Adresse
import de.oejendorferdamm.dammbrowser.kern.Download
import de.oejendorferdamm.dammbrowser.kern.Downloads
import de.oejendorferdamm.dammbrowser.kern.Favorit
import de.oejendorferdamm.dammbrowser.kern.Speicher
import de.oejendorferdamm.dammbrowser.kern.Suche
import de.oejendorferdamm.dammbrowser.ui.Dialog
import de.oejendorferdamm.dammbrowser.ui.Oberflaeche
import de.oejendorferdamm.dammbrowser.ui.Steuerung
import de.oejendorferdamm.dammbrowser.ui.Zustand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

class MainActivity : ComponentActivity(), Steuerung {
    private lateinit var s: Speicher
    private val z = Zustand()
    private var engine: Engine? = null
    private var letzteBeruehrung = System.currentTimeMillis()
    /** Seit dem letzten Zurücksetzen wurde gesurft → nach der Ruhezeit aufräumen */
    private var benutzt = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        s = Speicher(this)
        z.favSchule.addAll(s.favSchule); z.favKlasse.addAll(s.favKlasse); z.verlauf.addAll(s.verlauf)
        z.downloads.addAll(Downloads.vorhandene(this))
        engineStarten()
        setContent { Oberflaeche(z, this) }
        intent?.dataString?.let { if (it.startsWith("http")) oeffne(it) }
        lifecycleScope.launch { while (true) { abgleich(); delay(Random.nextLong(30, 46) * 60_000L) } }   // wie der Launcher: 30–45 min
        lifecycleScope.launch { while (true) { delay(30_000); ruhePruefen() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.dataString?.let { if (it.startsWith("http")) oeffne(it) }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        letzteBeruehrung = System.currentTimeMillis()
        return super.dispatchTouchEvent(ev)
    }

    override fun onDestroy() { engine?.zerstoeren(); super.onDestroy() }

    // ---------- Engine ----------

    /** "auto": ab Android 10 mit aktueller WebView die WebView, sonst Gecko */
    private fun engineArt(): String = when (s.engine) {
        "webview", "gecko" -> s.engine
        else -> if (Build.VERSION.SDK_INT >= 29 && WebViewEngine.version() >= MIN_WEBVIEW) "webview" else "gecko"
    }

    private fun engineStarten() {
        val e = Ereignisse(
            adresse = { z.adresse = it },
            titel = { z.titel = it },
            fortschritt = { z.fortschritt = it },
            navigation = { zur, vor -> z.kannZurueck = zur; z.kannVor = vor },
            fertig = { url, titel -> if (!z.aufStart) { s.besucht(titel, url); z.verlauf.clear(); z.verlauf.addAll(s.verlauf) } },
            download = { q ->
                val d = Downloads.starte(this, q) { runOnUiThread { z.downloadTakt++ ; if (it.fertig) z.melde("Download fertig: ${it.datei.name}") else if (it.fehler) z.melde("Download fehlgeschlagen") } }
                z.downloads.add(0, d); z.neuerDownload = true; z.melde("Download läuft: ${d.datei.name}")
            },
            darf = { url -> s.regeln.darf(url, s.nurErlaubte).also { if (!it) runOnUiThread { z.melde("Diese Seite ist an der Schule gesperrt") } } },
        )
        val art = engineArt()
        engine = try { if (art == "webview") WebViewEngine(this, e) else GeckoEngine(this, e) }
                 catch (_: Throwable) { if (art == "webview") GeckoEngine(this, e) else WebViewEngine(this, e) }   // Rückfall, falls eine Engine fehlt
        z.engineName = engine!!.name
        z.ansicht = engine!!.ansicht
        engine!!.zoom(ZOOM[z.zoomStufe])
    }

    override fun engineWechseln(art: String) {
        s.engine = art
        val url = z.adresse.takeIf { !z.aufStart && it.startsWith("http") }
        engine?.zerstoeren()
        engineStarten()
        url?.let { engine?.laden(it) }
        z.melde("Engine: ${z.engineName}")
    }

    override fun engineWahl() = s.engine
    override fun engineAuto() = if (Build.VERSION.SDK_INT >= 29 && WebViewEngine.version() >= MIN_WEBVIEW) "WebView" else "Gecko"

    // ---------- Steuerung aus der Oberfläche ----------

    override fun eingabe(text: String) { if (text.isNotBlank()) oeffne(Adresse.ausEingabe(text, s.suche)) }

    override fun oeffne(url: String) {
        if (!s.regeln.darf(url, s.nurErlaubte)) { z.melde("Diese Seite ist an der Schule gesperrt"); return }
        z.aufStart = false; z.reiter = null; z.menue = false; z.dialog = null
        z.adresse = url; benutzt = true
        engine?.laden(url)
    }

    override fun zurueck() { if (z.kannZurueck) engine?.zurueck() else start() }
    override fun vor() { engine?.vor() }
    override fun neuLaden() { if (!z.aufStart) engine?.neuLaden() }
    override fun start() { z.aufStart = true; z.adresse = ""; z.reiter = null; z.menue = false }

    override fun zoom() {
        z.zoomStufe = (z.zoomStufe + 1) % ZOOM.size
        engine?.zoom(ZOOM[z.zoomStufe])
        z.melde("Tafel-Zoom ${(ZOOM[z.zoomStufe] * 100).toInt()} %")
    }

    override fun istFavorit(url: String) = (z.favSchule + z.favKlasse).any { it.url == url }

    override fun favoritUmschalten() {
        val url = z.adresse.takeIf { !z.aufStart && it.startsWith("http") } ?: return z.melde("Erst eine Seite öffnen")
        if (z.favSchule.any { it.url == url }) return z.melde("Favorit der Schule – nur in der Nextcloud änderbar")
        val war = z.favKlasse.any { it.url == url }
        favKlasseSetzen(if (war) z.favKlasse.filter { it.url != url } else z.favKlasse + Favorit(z.titel.ifBlank { Adresse.kurz(url) }.take(40), url))
        z.melde(if (war) "Favorit entfernt" else "Favorit gespeichert – gilt für alle Boards der Klasse")
    }

    override fun favoritEntfernen(f: Favorit) { if (f.herkunft == Favorit.KLASSE) favKlasseSetzen(z.favKlasse.filter { it.url != f.url }) }

    private fun favKlasseSetzen(neu: List<Favorit>) {
        s.favKlasse = neu; s.favKlasseOffen = true
        z.favKlasse.clear(); z.favKlasse.addAll(neu)
        lifecycleScope.launch { abgleich() }
    }

    override fun verlaufLeeren() { s.verlauf = emptyList(); z.verlauf.clear() }

    override fun abmelden() {
        engine?.abmelden()
        s.verlauf = emptyList(); z.verlauf.clear()
        z.zoomStufe = 0; engine?.zoom(1f)
        z.dialog = null; benutzt = false
        start()
        z.melde("Alles abgemeldet – bereit für die nächste Klasse")
    }

    private fun ruhePruefen() {
        if (s.ruhe <= 0 || !benutzt) return
        if (System.currentTimeMillis() - letzteBeruehrung >= s.ruhe * 60_000L) abmelden()
    }

    private suspend fun abgleich() {
        val text = withContext(Dispatchers.IO) { try { Abgleich.los(this@MainActivity, s) } catch (_: Exception) { "Abgleich fehlgeschlagen" } }
        z.favSchule.clear(); z.favSchule.addAll(s.favSchule)
        z.favKlasse.clear(); z.favKlasse.addAll(s.favKlasse)
        val zeit = if (s.letzterAbgleich > 0) java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(s.letzterAbgleich)) else "–"
        z.abgleichText = if (text == "Abgeglichen") "Nextcloud ${s.klasse.ifBlank { "Schule" }} · $zeit" else "$text · zuletzt $zeit"
    }

    // ---------- Bild, Downloads ----------

    override fun bildSpeichern() {
        if (z.aufStart) return z.melde("Erst eine Seite öffnen")
        engine?.bild { b ->
            if (b == null) return@bild z.melde("Bild ging nicht")
            lifecycleScope.launch {
                val f = withContext(Dispatchers.IO) {
                    Downloads.freieDatei(Downloads.ordner(this@MainActivity), "Seite " + java.text.SimpleDateFormat("d.M. HH-mm", java.util.Locale.GERMANY).format(java.util.Date()) + ".png")
                        .also { d -> d.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                }
                z.downloads.add(0, Download(f, "image/png", f.length(), fertig = true)); z.neuerDownload = true
                z.melde("Bild gespeichert – in Downloads")
            }
        }
    }

    override fun downloadOeffnen(d: Download) {
        val uri = FileProvider.getUriForFile(this, "$packageName.dateien", d.datei)
        val mime = d.mime ?: android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(d.datei.extension.lowercase()) ?: "*/*"
        try { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
        catch (_: ActivityNotFoundException) { z.melde("Keine App zum Öffnen gefunden") }
    }

    override fun downloadHochladen(d: Download) {
        z.melde("Lade in die Nextcloud …")
        lifecycleScope.launch {
            val ziel = withContext(Dispatchers.IO) { Abgleich.hochladen(this@MainActivity, d.datei, d.mime) }
            z.melde(ziel?.let { "In der Nextcloud: $it" } ?: "Hochladen ging nicht (Zugang aus DammTable?)")
        }
    }

    override fun downloadLoeschen(d: Download) { d.datei.delete(); z.downloads.remove(d) }

    // ---------- Einstellungen ----------

    override fun suche() = s.suche
    override fun sucheSetzen(x: Suche) { s.suche = x }
    override fun ruhe() = s.ruhe
    override fun ruheSetzen(min: Int) { s.ruhe = min }
    override fun nurErlaubte() = s.nurErlaubte
    override fun nurErlaubteSetzen(an: Boolean) { s.nurErlaubte = an }
    override fun schuleSperrt() = s.regeln.nurErlaubte
    override fun webViewVersion() = WebViewEngine.version()

    override fun dialog(d: Dialog?) { z.dialog = d; z.menue = false }

    companion object {
        val ZOOM = floatArrayOf(1f, 1.25f, 1.5f)
        /** Ältere WebView-Versionen bekommen keine Sicherheitsupdates mehr → dann Gecko */
        const val MIN_WEBVIEW = 120
    }
}

