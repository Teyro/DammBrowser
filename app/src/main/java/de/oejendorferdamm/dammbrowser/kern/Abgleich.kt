package de.oejendorferdamm.dammbrowser.kern

import android.content.Context

/**
 * Abgleich mit der Nextcloud der Schule (Zugang aus DammTable):
 *  DammBrowser/Alle/favoriten.json + regeln.json         – von der Schule, am Board nur lesen
 *  DammBrowser/Klasse 2b/favoriten.json + regeln.json    – Favoriten teilen alle Boards der Klasse
 * Klassen-Favoriten: am Board geändert → hochladen, sonst übernimmt das Board die Nextcloud-Fassung.
 */
object Abgleich {
    const val WURZEL = "DammBrowser"

    fun klassenOrdner(klasse: String) = "$WURZEL/Klasse ${klasse.trim().replace('/', '-')}"

    /** Läuft im Hintergrund; gibt eine kurze Meldung für die Oberfläche zurück */
    fun los(c: Context, s: Speicher): String {
        val z = Zugang.lese(c) ?: return "Kein Nextcloud-Zugang (DammTable fehlt)"
        val nc = Nextcloud(z)
        s.klasse = z.klasse
        val alleFav = nc.lies("$WURZEL/Alle/favoriten.json")
        val alleRegeln = nc.lies("$WURZEL/Alle/regeln.json")
        if (alleFav == null) {
            // Nur wenn die Datei sicher fehlt (404), nie bei Netzfehlern: Vorlage anlegen, damit die Schule weiß, wohin
            if (!nc.fehlt("$WURZEL/Alle/favoriten.json")) return "Nextcloud nicht erreichbar"
            nc.schreibe("$WURZEL/Alle/favoriten.json", Favorit.json(Speicher.VORGABE))
            if (alleRegeln == null && nc.fehlt("$WURZEL/Alle/regeln.json")) nc.schreibe("$WURZEL/Alle/regeln.json", Regeln().json())
        }
        Favorit.liste(alleFav, Favorit.SCHULE).takeIf { it.isNotEmpty() }?.let { s.favSchule = it }
        var regeln = Regeln.aus(alleRegeln)
        if (z.klasse.isNotBlank()) {
            val ordner = klassenOrdner(z.klasse)
            if (s.favKlasseOffen) {
                if (nc.schreibe("$ordner/favoriten.json", Favorit.json(s.favKlasse))) s.favKlasseOffen = false
            } else nc.lies("$ordner/favoriten.json")?.let { s.favKlasse = Favorit.liste(it, Favorit.KLASSE) }
            regeln += Regeln.aus(nc.lies("$ordner/regeln.json"))
        }
        s.regeln = regeln
        s.letzterAbgleich = System.currentTimeMillis()
        return "Abgeglichen"
    }

    /** Datei in die Nextcloud der Klasse (DammBrowser/Klasse 2b/Downloads) */
    fun hochladen(c: Context, datei: java.io.File, mime: String?): String? {
        val z = Zugang.lese(c) ?: return null
        val ziel = (if (z.klasse.isBlank()) "$WURZEL/Alle" else klassenOrdner(z.klasse)) + "/Downloads/" + datei.name
        return if (Nextcloud(z).lade(ziel, datei, mime)) ziel else null
    }
}
