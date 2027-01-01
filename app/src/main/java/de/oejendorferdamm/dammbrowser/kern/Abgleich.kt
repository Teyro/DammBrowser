package de.oejendorferdamm.dammbrowser.kern

import android.content.Context
import de.oejendorferdamm.dammbrowser.engine.Variante
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

/**
 * Abgleich mit der Nextcloud der Schule (Zugang aus DammTable), alles unter DammBrowser/:
 *  Alle/favoriten.json + regeln.json                 – von der Schule, am Board nur lesen
 *  Haus 4 Jahrgang 2/favoriten.json + regeln.json    – Startseite und Sperren aller Boards von Haus und Jahrgang
 *  Haus 4 Jahrgang 2/Verlauf/<Kennung>.json          – was dieses Board besucht hat (je Board eine Datei, damit sich keine überschreiben)
 *  Klasse 2b/regeln.json                             – zusätzliche Sperren einer Klasse
 *  boards.json                                       – vom DammDashboard: Boards, die zu einer anderen Gruppe gehören als ihre Klasse
 * Haus-Favoriten: am Board geändert → mit der Nextcloud-Fassung zusammenführen und hochladen, sonst gilt die Nextcloud.
 * Erst alles lesen, dann übernehmen: Bei Netzfehlern bleiben die bisherigen Regeln (Sperren!) und Favoriten stehen.
 */
object Abgleich {
    const val WURZEL = "DammBrowser"
    /** Hier arbeiten Erwachsene: Startseite wird geteilt, der Verlauf nicht */
    const val VERWALTUNG = "Verwaltung"
    /** Nur zum Melden – das Dashboard ordnet solche Boards einer Gruppe zu */
    const val OHNE_HAUS = "Ohne Haus"

    fun klassenOrdner(klasse: String) = "$WURZEL/Klasse ${klasse.trim().replace('/', '-')}"

    fun teiltVerlauf(gruppe: String) = gruppe.isNotEmpty() && gruppe != VERWALTUNG && gruppe != OHNE_HAUS

    /** Läuft im Hintergrund, nie zweimal gleichzeitig; gibt eine kurze Meldung für die Oberfläche zurück */
    @Synchronized
    fun los(c: Context, s: Speicher): String {
        val z = Zugang.lese(c) ?: return "Kein Nextcloud-Zugang (DammTable fehlt)"
        return try { abgleichen(Nextcloud(z), z, s); "Abgeglichen" }
        catch (_: JSONException) { "Datei in der Nextcloud ist fehlerhaft – bisherige Regeln gelten weiter" }
        catch (_: IOException) { "Nextcloud nicht erreichbar" }
    }

    private fun abgleichen(nc: Nextcloud, z: Zugang, s: Speicher) {
        val zugeteilt = nc.lies("$WURZEL/boards.json")?.let { JSONObject(it).optJSONObject("boards")?.optString(s.kennung) }.orEmpty()
        val gruppe = zugeteilt.ifBlank { z.gruppe }.ifBlank { OHNE_HAUS }
        val haus = "$WURZEL/$gruppe"
        val alleFav = nc.lies("$WURZEL/Alle/favoriten.json")
        val alleRegeln = nc.lies("$WURZEL/Alle/regeln.json")
        val hausFav = nc.lies("$haus/favoriten.json")
        val hausRegeln = nc.lies("$haus/regeln.json")
        val klasseRegeln = if (z.klasse.isBlank()) null else nc.lies("${klassenOrdner(z.klasse)}/regeln.json")
        listOfNotNull(alleRegeln, hausRegeln, klasseRegeln).forEach { JSONObject(it) }   // Tippfehler darf keine Sperre aufheben
        listOfNotNull(alleFav, hausFav).forEach { JSONArray(it) }   // … und keine Startseite leeren

        // Fehlt die Datei der Schule: Vorlage anlegen, damit klar ist, wohin (ohne Schreibrecht geht es auch so weiter)
        try {
            if (alleFav == null) nc.schreibe("$WURZEL/Alle/favoriten.json", Favorit.json(Speicher.VORGABE))
            if (alleRegeln == null) nc.schreibe("$WURZEL/Alle/regeln.json", Regeln().json())
        } catch (_: IOException) {}
        if (alleFav != null) s.favSchule = Favorit.liste(alleFav, Favorit.SCHULE)
        s.regeln = Regeln.aus(alleRegeln) + Regeln.aus(hausRegeln) + Regeln.aus(klasseRegeln)

        val vorher = s.gruppe
        if (vorher != gruppe) s.gruppeWechseln(gruppe)
        s.klasse = z.klasse
        hausFavoriten(nc, "$haus/favoriten.json", hausFav, s)
        s.letzterAbgleich = System.currentTimeMillis()

        // Huckepack und ohne Folgen für das Übrige: Was hier scheitert, geht beim nächsten Abgleich mit
        try {
            if (vorher.isNotEmpty() && vorher != gruppe) nc.loesche("$WURZEL/$vorher/Verlauf/${s.kennung}.json")
            verlauf(nc, "$haus/Verlauf", gruppe, z.klasse, s)
        } catch (_: IOException) {}
    }

    private fun hausFavoriten(nc: Nextcloud, pfad: String, json: String?, s: Speicher) {
        val lokal = s.favHaus
        val neu = when {
            json == null -> lokal
            s.favHausOffen -> Favorit.vereinen(s.favHausBasis, lokal, Favorit.liste(json, Favorit.HAUS))
            else -> Favorit.liste(json, Favorit.HAUS)
        }
        if (s.favHausOffen) nc.schreibe(pfad, Favorit.json(neu))
        s.favHausUebernehmen(vorher = lokal, neu = neu)
    }

    /** Eigene Besuche hochladen (auch ohne neue: So weiß das Dashboard, dass es das Board gibt), die der anderen holen */
    private fun verlauf(nc: Nextcloud, ordner: String, gruppe: String, klasse: String, s: Speicher) {
        val jetzt = System.currentTimeMillis()
        val eigene = "${s.kennung}.json"
        val teilt = teiltVerlauf(gruppe)
        val offen = s.hausOffen
        val ich = if (teilt) Besuch.aufheben(offen + besuche(nc.lies("$ordner/$eigene")), jetzt) else emptyList()
        nc.schreibe("$ordner/$eigene", JSONObject().put("format", 1).put("klasse", klasse).put("art", Variante.ART).put("stand", jetzt).put("besuche", Besuch.json(ich)).toString())
        s.hausOffenAendern { it - offen.toSet() }
        s.hausVerlauf = if (!teilt) emptyList() else (ich.map { it.copy(klasse = klasse) } +
            nc.liste(ordner).filter { it.endsWith(".json") && it != eigene }.flatMap { besuche(nc.lies("$ordner/$it")) })
            .filter { it.zeit > jetzt - 30 * 24 * 60 * 60_000L }.sortedByDescending { it.zeit }
    }

    /** Datei eines Boards → Besuche mit Klasse; kaputte Datei → leer */
    fun besuche(json: String?): List<Besuch> = try {
        JSONObject(json ?: "{}").let { Besuch.liste(it.optJSONArray("besuche")?.toString(), it.optString("klasse")) }
    } catch (_: JSONException) { emptyList() }

    /** Datei in die Nextcloud der Klasse (DammBrowser/Klasse 2b/Downloads) */
    fun hochladen(c: Context, datei: java.io.File, mime: String?): String? {
        val z = Zugang.lese(c) ?: return null
        val ziel = (if (z.klasse.isBlank()) "$WURZEL/Alle" else klassenOrdner(z.klasse)) + "/Downloads/" + datei.name
        return try { Nextcloud(z).lade(ziel, datei, mime); ziel } catch (_: IOException) { null }
    }
}
