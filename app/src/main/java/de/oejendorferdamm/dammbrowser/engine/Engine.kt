package de.oejendorferdamm.dammbrowser.engine

import android.graphics.Bitmap
import android.view.View
import java.io.InputStream

/**
 * Was die Oberfläche von einer Browser-Engine braucht – WebView und GeckoView setzen es gleich um,
 * die Oberfläche merkt keinen Unterschied.
 */
interface Engine {
    val name: String
    val ansicht: View
    fun laden(url: String)
    fun zurueck()
    fun vor()
    fun neuLaden()
    /** 1.0 = normal, 1.25, 1.5 = Tafel-Zoom */
    fun zoom(faktor: Float)
    /** Sichtbarer Ausschnitt als Bild (null = ging nicht) */
    fun bild(fertig: (Bitmap?) -> Unit)
    /** Logins, Cookies, Speicher und Verlauf der Engine löschen */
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
)
