package de.oejendorferdamm.dammbrowser.engine

import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import java.io.InputStream

/**
 * Was die Oberfläche von einer Browser-Engine braucht. Jede Variante (src/firefox, src/webview) bringt genau eine mit,
 * erzeugt über [Variante]. Eine Engine lebt von der Startseite bis zur nächsten Startseite.
 */
interface Engine {
    val ansicht: View
    fun laden(url: String)
    /** false = eine andere App liegt davor: Seite nicht weiter zeichnen und rechnen lassen (Ton läuft weiter) */
    fun aktiv(an: Boolean) {}
    fun zurueck()
    fun vor()
    fun neuLaden()
    /** 1.0 = normal, 1.25, 1.5 = Tafel-Zoom */
    fun zoom(faktor: Float)
    fun vollbildAus()
    /** Sichtbarer Ausschnitt als Bild (null = ging nicht) */
    fun bild(fertig: (Bitmap?) -> Unit)
    /** Logins, Cookies und Speicher aller Seiten löschen */
    fun abmelden()
    fun zerstoeren()
}

/** Download, den die Engine übergibt: Name, Typ und wie man an die Daten kommt (läuft im Hintergrund) */
class DownloadQuelle(val name: String, val mime: String?, val oeffnen: () -> InputStream)

/** Rückmeldungen der Engine an die Oberfläche – immer auf dem Haupt-Thread */
class Ereignisse(
    val adresse: (String) -> Unit,
    val titel: (String) -> Unit,
    val fortschritt: (Int) -> Unit,
    val navigation: (kannZurueck: Boolean, kannVor: Boolean) -> Unit,
    val fertig: (url: String, titel: String?) -> Unit,
    val download: (DownloadQuelle) -> Unit,
    /** false = Seite gesperrt (Regeln der Schule); die Engine lädt sie dann nicht */
    val darf: (String) -> Boolean,
    /** Vollbild an/aus; [View] = eigene Ansicht dafür (nur WebView) */
    val vollbild: (Boolean, View?) -> Unit,
    /** Dateiauswahl für „Hochladen“ auf einer Seite; leere Liste = abgebrochen */
    val dateien: (typen: List<String>, mehrere: Boolean, fertig: (List<Uri>) -> Unit) -> Unit,
    /** Der Seiten-Prozess ist weg (Absturz, Speicher knapp) – diese Engine ist unbrauchbar */
    val abgestuerzt: () -> Unit,
)
