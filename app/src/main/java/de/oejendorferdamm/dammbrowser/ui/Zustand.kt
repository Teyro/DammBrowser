package de.oejendorferdamm.dammbrowser.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.oejendorferdamm.dammbrowser.kern.Besuch
import de.oejendorferdamm.dammbrowser.kern.Download
import de.oejendorferdamm.dammbrowser.kern.Favorit

enum class Reiter { FAVORITEN, VERLAUF, DOWNLOADS }
enum class Dialog { QR, EINSTELLUNGEN, ABMELDEN }

/** Was die Oberfläche anzeigt – die Engine schreibt hinein, Compose liest */
class Zustand {
    var adresse by mutableStateOf("")
    var titel by mutableStateOf("")
    var fortschritt by mutableIntStateOf(100)
    var kannZurueck by mutableStateOf(false)
    var kannVor by mutableStateOf(false)
    var aufStart by mutableStateOf(true)
    var zoomStufe by mutableIntStateOf(0)
    /** Ansicht der aktuellen Engine (neue nach jeder Rückkehr zur Startseite) */
    var ansicht by mutableStateOf<android.view.View?>(null)
    /** Seite im Vollbild (Video): Leiste weg; [vollbildAnsicht] liegt dann über der Seite (nur WebView) */
    var vollbild by mutableStateOf(false)
    var vollbildAnsicht by mutableStateOf<android.view.View?>(null)
    var reiter by mutableStateOf<Reiter?>(null)
    var menue by mutableStateOf(false)
    var dialog by mutableStateOf<Dialog?>(null)
    var meldung by mutableStateOf<String?>(null)
    var neuerDownload by mutableStateOf(false)
    var abgleichText by mutableStateOf("")

    val favSchule = mutableStateListOf<Favorit>()
    val favKlasse = mutableStateListOf<Favorit>()
    val verlauf = mutableStateListOf<Besuch>()
    val downloads = mutableStateListOf<Download>()

    fun melde(text: String) { meldung = text }
}
