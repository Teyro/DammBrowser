/*
 * DammBrowser – Copyright (C) 2026 Teyro – GNU GPL v3 oder neuer, siehe LICENSE
 */
package de.oejendorferdamm.dammbrowser

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import de.oejendorferdamm.dammbrowser.engine.Engine
import de.oejendorferdamm.dammbrowser.engine.Ereignisse
import de.oejendorferdamm.dammbrowser.engine.Variante
import de.oejendorferdamm.dammbrowser.kern.Abgleich
import de.oejendorferdamm.dammbrowser.kern.Adresse
import de.oejendorferdamm.dammbrowser.kern.Besuch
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
    private var letzteBeruehrung = SystemClock.elapsedRealtime()
    /** Die Engine hat noch keine Seite geladen */
    private var frisch = true
    /** Zählt die Engines: Nachzügler einer verworfenen Engine zählen nicht mehr */
    private var engineNr = 0
    private var dateiAntwort: ((List<Uri>) -> Unit)? = null
    private val dateiwahl = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val clip = r.data?.clipData
        val l = if (clip != null) (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri } else listOfNotNull(r.data?.data)
        dateiAntwort?.invoke(if (r.resultCode == RESULT_OK) l else emptyList()); dateiAntwort = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        s = Speicher(this)
        z.favSchule.addAll(s.favSchule); z.favHaus.addAll(s.favHaus); z.verlauf.addAll(s.verlauf); z.gruppe = s.gruppe
        z.downloads.addAll(Downloads.vorhandene(this))
        // Der Rahmen nimmt den Fokus, den Android beim Start vergibt – sonst bekäme ihn das Adressfeld samt Tastatur.
        // Nicht als focusable in Compose: das verschluckt den ersten Zurück-Druck.
        findViewById<View>(android.R.id.content).apply {
            isFocusableInTouchMode = true
            if (Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
        }
        setContent { Oberflaeche(z, this) }
        // nur beim echten Start, nicht nach einem Neuaufbau (Sprache, Schriftgröße geändert)
        if (savedInstanceState == null) intent?.dataString?.let { if (it.startsWith("http")) oeffne(it) }
        engineVorbereiten()
        Variante.warnung()?.let(z::melde)
        lifecycleScope.launch { while (true) { abgleich(); delay(Random.nextLong(30, 46) * 60_000L) } }   // wie der Launcher: 30–45 min
        lifecycleScope.launch { while (true) { delay(30_000); ruhePruefen() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.dataString?.let { if (it.startsWith("http")) oeffne(it) }
    }

    override fun onUserInteraction() { letzteBeruehrung = SystemClock.elapsedRealtime() }

    override fun onDestroy() { engine?.zerstoeren(); super.onDestroy() }

    // ---------- Engine ----------

    /** Erst wenn die Startseite steht: So ist die App sofort da und die erste Seite trotzdem schnell */
    private fun engineVorbereiten() = Looper.myQueue().addIdleHandler { if (engine == null && !isDestroyed) engineStarten(); false }

    private fun engineStarten() {
        val nr = ++engineNr
        fun gilt() = nr == engineNr && !z.aufStart
        val e = Ereignisse(
            adresse = { if (gilt() && it.startsWith("http")) z.adresse = it },
            titel = { if (gilt()) z.titel = it },
            fortschritt = { if (gilt()) z.fortschritt = it },
            navigation = { zur, vor -> if (gilt()) { z.kannZurueck = zur; z.kannVor = vor } },
            fertig = { url, titel -> if (gilt()) besucht(titel, url) },
            download = { q ->
                val d = Downloads.starte(this, q) { runOnUiThread { z.melde(if (it.fertig) "Download fertig: ${it.datei.name}" else "Download fehlgeschlagen") } }
                z.downloads.add(0, d); z.neuerDownload = true; z.melde("Download läuft: ${d.datei.name}")
            },
            darf = { url -> darf(url) },
            vollbild = { an, ansicht -> if (nr == engineNr) vollbild(an, ansicht) },
            dateien = ::dateiWaehlen,
            abgestuerzt = {
                if (nr == engineNr) {
                    if (!z.aufStart) z.melde("Die Seite ist abgestürzt – bitte noch einmal öffnen")
                    frisch = false; start()
                }
            },
        )
        frisch = true
        engine = try { Variante.engine(this, e).also { it.zoom(ZOOM[z.zoomStufe]) } } catch (_: Throwable) { null }
        z.ansicht = engine?.ansicht
    }

    private fun engineVerwerfen() {
        engineNr++
        vollbild(false, null)
        z.ansicht = null; z.kannZurueck = false; z.kannVor = false; z.fortschritt = 100; z.titel = ""
        engine?.zerstoeren(); engine = null
    }

    private fun vollbild(an: Boolean, ansicht: View?) {
        if (an == z.vollbild && ansicht == z.vollbildAnsicht) return
        z.vollbild = an; z.vollbildAnsicht = ansicht
        WindowCompat.getInsetsController(window, window.decorView).run {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (an) hide(WindowInsetsCompat.Type.systemBars()) else show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun vollbildAus() { if (z.vollbild) { engine?.vollbildAus(); vollbild(false, null) } }

    private fun dateiWaehlen(typen: List<String>, mehrere: Boolean, fertig: (List<Uri>) -> Unit) {
        dateiAntwort?.invoke(emptyList())
        dateiAntwort = fertig
        // Seiten nennen Typen („image/*“) oder Endungen („.pdf“)
        val mimes = typen.flatMap { it.split(',') }.map { it.trim() }.mapNotNull {
            if (it.startsWith(".")) android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.drop(1).lowercase()) else it.takeIf { t -> '/' in t }
        }
        val i = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mimes.singleOrNull() ?: "*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, mehrere)
        if (mimes.size > 1) i.putExtra(Intent.EXTRA_MIME_TYPES, mimes.toTypedArray())
        try { dateiwahl.launch(i) } catch (_: ActivityNotFoundException) { dateiAntwort = null; fertig(emptyList()); z.melde("Keine Dateiauswahl auf diesem Gerät") }
    }

    private fun darf(url: String): Boolean = s.regeln.darf(url, s.nurErlaubte).also { if (!it) z.melde("Diese Seite ist an der Schule gesperrt") }

    private fun besucht(titel: String?, url: String) {
        val alt = z.verlauf.toList()
        val neu = Besuch.dazu(alt, titel, url, System.currentTimeMillis())
        if (neu === alt) return
        z.verlauf.clear(); z.verlauf.addAll(neu)
        s.verlauf = neu
        if (Abgleich.teiltVerlauf(s.gruppe)) s.hausOffenAendern { Besuch.sammle(it, neu.first(), neu = alt.firstOrNull()?.url != url) }
    }

    // ---------- Steuerung aus der Oberfläche ----------

    override fun eingabe(text: String) { if (text.isNotBlank()) oeffne(Adresse.ausEingabe(text, s.suche)) }

    override fun oeffne(url: String) {
        if (!darf(url)) return
        if (engine == null) engineStarten()
        val e = engine ?: return z.melde("Browser-Engine fehlt – Android-WebView aktualisieren")
        vollbildAus()
        z.aufStart = false; z.reiter = null; z.menue = false; z.dialog = null
        z.adresse = url; frisch = false
        if (!s.benutzt) s.benutzt = true
        e.laden(url)
    }

    override fun zurueck() { if (z.kannZurueck) engine?.zurueck() else start() }
    override fun vor() { engine?.vor() }
    override fun neuLaden() { if (!z.aufStart) engine?.neuLaden() }
    /** Zur Startseite. Die Engine wird verworfen: Töne und Skripte der Seite enden, „Zurück“ beginnt neu, der Speicher wird frei */
    override fun start() {
        z.aufStart = true; z.adresse = ""; z.reiter = null; z.menue = false
        if (!frisch) { engineVerwerfen(); engineVorbereiten() }
    }

    override fun zoom() {
        z.zoomStufe = (z.zoomStufe + 1) % ZOOM.size
        engine?.zoom(ZOOM[z.zoomStufe])
        z.melde("Tafel-Zoom ${(ZOOM[z.zoomStufe] * 100).toInt()} %")
    }

    override fun darfZeigen(url: String) = s.regeln.darf(url, s.nurErlaubte)

    override fun istFavorit(url: String) = (z.favSchule + z.favHaus).any { it.url == url }

    override fun favoritUmschalten() {
        val url = z.adresse.takeIf { !z.aufStart && it.startsWith("http") } ?: return z.melde("Erst eine Seite öffnen")
        if (z.favSchule.any { it.url == url }) return z.melde("Favorit der Schule – nur im DammDashboard änderbar")
        val war = z.favHaus.any { it.url == url }
        favHausAendern { l -> if (war) l.filter { it.url != url } else l + Favorit(z.titel.ifBlank { Adresse.kurz(url) }.take(40), url) }
        z.melde(if (war) "Favorit entfernt" else "Favorit gespeichert – gilt für alle Boards im Haus")
    }

    override fun favoritEntfernen(f: Favorit) { if (f.herkunft == Favorit.HAUS) favHausAendern { l -> l.filter { it.url != f.url } } }

    private fun favHausAendern(aendern: (List<Favorit>) -> List<Favorit>) {
        val neu = s.favHausAendern(aendern)
        z.favHaus.clear(); z.favHaus.addAll(neu)
        lifecycleScope.launch { abgleich() }
    }

    override fun verlaufLeeren() { s.verlauf = emptyList(); z.verlauf.clear() }

    override fun abmelden() {
        // erst die Seite beenden, dann löschen – sonst legt sie ihre Cookies gleich wieder an
        z.zoomStufe = 0; z.dialog = null
        start()
        if (engine == null) engineStarten()
        engine?.zoom(ZOOM[0])
        engine?.abmelden()
        s.verlauf = emptyList(); z.verlauf.clear()
        s.benutzt = false
        z.melde("Alles abgemeldet – bereit für die nächste Klasse")
    }

    private fun ruhePruefen() {
        if (s.ruhe <= 0 || !s.benutzt) return
        // Film oder Hörspiel läuft: die Klasse schaut zu, ohne die Tafel zu berühren
        if (getSystemService(AudioManager::class.java).isMusicActive) letzteBeruehrung = SystemClock.elapsedRealtime()
        if (SystemClock.elapsedRealtime() - letzteBeruehrung >= s.ruhe * 60_000L) abmelden()
    }

    private suspend fun abgleich() {
        val text = withContext(Dispatchers.IO) { try { Abgleich.los(this@MainActivity, s) } catch (_: Exception) { "Abgleich fehlgeschlagen" } }
        z.favSchule.clear(); z.favSchule.addAll(s.favSchule)
        z.favHaus.clear(); z.favHaus.addAll(s.favHaus)
        z.gruppe = s.gruppe; z.hausVerlauf = s.hausVerlauf
        val zeit = if (s.letzterAbgleich > 0) java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(s.letzterAbgleich)) else "–"
        z.abgleichText = if (text == "Abgeglichen") "Nextcloud ${s.gruppe} · $zeit" else "$text · zuletzt $zeit"
    }

    // ---------- Bild, Downloads ----------

    override fun bildSpeichern() {
        if (z.aufStart) return z.melde("Erst eine Seite öffnen")
        engine?.bild { b ->
            if (b == null) return@bild z.melde("Bild ging nicht")
            lifecycleScope.launch {
                val f = withContext(Dispatchers.IO) {
                    try { Downloads.freieDatei(Downloads.ordner(this@MainActivity), "Seite " + java.text.SimpleDateFormat("d.M. HH-mm", java.util.Locale.GERMANY).format(java.util.Date()) + ".png")
                        .also { d -> d.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } }
                    catch (_: java.io.IOException) { null }
                } ?: return@launch z.melde("Bild ging nicht – Speicher voll?")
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

    override fun dialog(d: Dialog?) { z.dialog = d; z.menue = false }

    companion object {
        val ZOOM = floatArrayOf(1f, 1.25f, 1.5f)
    }
}

