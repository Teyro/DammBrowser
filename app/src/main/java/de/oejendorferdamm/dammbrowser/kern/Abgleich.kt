package de.oejendorferdamm.dammbrowser.kern

import android.content.Context
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

/**
 * Abgleich mit der Nextcloud der Schule (Zugang aus DammTable):
 *  DammBrowser/Alle/favoriten.json + regeln.json         – von der Schule, am Board nur lesen
 *  DammBrowser/Klasse 2b/favoriten.json + regeln.json    – Favoriten teilen alle Boards der Klasse
 * Klassen-Favoriten: am Board geändert → mit der Nextcloud-Fassung zusammenführen und hochladen, sonst gilt die Nextcloud.
 * Erst alles lesen, dann übernehmen: Bei Netzfehlern bleiben die bisherigen Regeln (Sperren!) und Favoriten stehen.
 */
object Abgleich {
    const val WURZEL = "DammBrowser"

    fun klassenOrdner(klasse: String) = "$WURZEL/Klasse ${klasse.trim().replace('/', '-')}"

    /** Läuft im Hintergrund, nie zweimal gleichzeitig; gibt eine kurze Meldung für die Oberfläche zurück */
    @Synchronized
    fun los(c: Context, s: Speicher): String {
        val z = Zugang.lese(c) ?: return "Kein Nextcloud-Zugang (DammTable fehlt)"
        return try { abgleichen(Nextcloud(z), z.klasse, s); "Abgeglichen" }
        catch (_: JSONException) { "regeln.json ist fehlerhaft – bisherige Regeln gelten weiter" }
        catch (_: IOException) { "Nextcloud nicht erreichbar" }
    }

    private fun abgleichen(nc: Nextcloud, klasse: String, s: Speicher) {
        val alleFav = nc.lies("$WURZEL/Alle/favoriten.json")
        val alleRegeln = nc.lies("$WURZEL/Alle/regeln.json")
        val ordner = klasse.takeIf { it.isNotBlank() }?.let(::klassenOrdner)
        val klasseFav = ordner?.let { nc.lies("$it/favoriten.json") }
        val klasseRegeln = ordner?.let { nc.lies("$it/regeln.json") }
        listOfNotNull(alleRegeln, klasseRegeln).forEach { JSONObject(it) }   // Tippfehler darf keine Sperre aufheben

        // Fehlt die Datei der Schule: Vorlage anlegen, damit klar ist, wohin (ohne Schreibrecht geht es auch so weiter)
        try {
            if (alleFav == null) nc.schreibe("$WURZEL/Alle/favoriten.json", Favorit.json(Speicher.VORGABE))
            if (alleRegeln == null) nc.schreibe("$WURZEL/Alle/regeln.json", Regeln().json())
        } catch (_: IOException) {}
        Favorit.liste(alleFav, Favorit.SCHULE).takeIf { it.isNotEmpty() }?.let { s.favSchule = it }
        s.regeln = Regeln.aus(alleRegeln) + Regeln.aus(klasseRegeln)

        if (s.klasse.isNotBlank() && s.klasse != klasse) s.klasseVergessen()   // Board gehört jetzt einer anderen Klasse
        s.klasse = klasse
        if (ordner != null) klassenFavoriten(nc, "$ordner/favoriten.json", klasseFav, s)
        s.letzterAbgleich = System.currentTimeMillis()
    }

    private fun klassenFavoriten(nc: Nextcloud, pfad: String, json: String?, s: Speicher) {
        val lokal = s.favKlasse
        val neu = when {
            json == null -> lokal
            s.favKlasseOffen -> Favorit.vereinen(s.favKlasseBasis, lokal, Favorit.liste(json, Favorit.KLASSE))
            else -> Favorit.liste(json, Favorit.KLASSE)
        }
        if (s.favKlasseOffen) nc.schreibe(pfad, Favorit.json(neu))
        s.favKlasseUebernehmen(vorher = lokal, neu = neu)
    }

    /** Datei in die Nextcloud der Klasse (DammBrowser/Klasse 2b/Downloads) */
    fun hochladen(c: Context, datei: java.io.File, mime: String?): String? {
        val z = Zugang.lese(c) ?: return null
        val ziel = (if (z.klasse.isBlank()) "$WURZEL/Alle" else klassenOrdner(z.klasse)) + "/Downloads/" + datei.name
        return try { Nextcloud(z).lade(ziel, datei, mime); ziel } catch (_: IOException) { null }
    }
}
