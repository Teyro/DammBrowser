package de.oejendorferdamm.dammbrowser.kern

import android.content.Context
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Nextcloud-Zugang der Schule und Klasse aus DammTable (wie im DammLauncher): Haus-Passwort nach Jahrgang der Klasse.
 * [dav] = WebDAV-Adresse inkl. Datenordner („NAS/cleverTouch/App Daten“). [gruppe] = wer Startseite und Verlauf teilt:
 * Haus und Jahrgang („Haus 4 Jahrgang 2“) – so bleiben zwei Klassenstufen in einem Haus getrennt; leer = Klasse passt zu keinem Haus.
 */
data class Zugang(val dav: String, val benutzer: String, val passwort: String, val klasse: String, val gruppe: String = "") {
    companion object {
        fun stufe(klasse: String): Int? = if (klasse.trim().lowercase().startsWith("vs")) 0 else klasse.firstOrNull { it.isDigit() }?.digitToInt()

        /** Auch der Ordnername in der Nextcloud; dieselbe Regel steht im DammDashboard (lib/browser.mjs) */
        fun gruppe(haus: String, stufe: Int?): String = if (haus.isBlank()) "" else
            (haus + when (stufe) { null -> ""; 0 -> " Vorschule"; else -> " Jahrgang $stufe" }).replace(Regex("[^A-Za-z0-9ÄÖÜäöüß ._-]+"), "-").trim(' ', '.', '-', '_')

        private fun kodiere(t: String) = URLEncoder.encode(t, "UTF-8").replace("+", "%20")

        fun davAdresse(server: String, benutzer: String): String {
            var s = server.trim().trimEnd('/')
            if (!s.startsWith("http")) s = "https://$s"
            if (s.contains("/remote.php/")) return s
            return s.substringBefore("/index.php") + "/remote.php/dav/files/" + kodiere(benutzer.trim())
        }

        fun aus(json: String): Zugang? = try {
            val o = JSONObject(json)
            val nc = o.optJSONObject("nextcloud")
            val klasse = o.optString("klasse").trim().lowercase()
            val stufe = stufe(klasse)
            val h = nc?.optJSONArray("haeuser")
            val alle = (0 until (h?.length() ?: 0)).map { h!!.getJSONObject(it) }.filter { it.optString("passwort").isNotBlank() }
            val passend = alle.firstOrNull { x -> val j = x.optJSONArray("jahrgaenge"); stufe != null && (0 until (j?.length() ?: 0)).any { j!!.optInt(it, -1) == stufe } }
            val haus = passend ?: alle.firstOrNull()
            val server = nc?.optString("server").orEmpty()
            val benutzer = nc?.optString("benutzer").orEmpty()
            val id = nc?.optString("benutzerId").orEmpty().ifBlank { benutzer }
            val wurzel = nc?.optString("wurzel").orEmpty().split('/').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("/") { kodiere(it) }
            val passwort = haus?.optString("passwort").orEmpty()
            if (server.isBlank() || benutzer.isBlank() || passwort.isBlank()) null
            else Zugang(davAdresse(server, id) + if (wurzel.isEmpty()) "" else "/$wurzel", benutzer, passwort, klasse, gruppe(passend?.optString("name").orEmpty(), stufe))
        } catch (_: Exception) { null }

        /** null = DammTable fehlt, ist zu alt oder anders signiert */
        fun lese(c: Context): Zugang? = try {
            c.contentResolver.query(android.net.Uri.parse("content://de.oejendorferdamm.dammtable.stundenplan/zugaenge"), null, null, null, null)?.use { k ->
                if (k.moveToFirst()) aus(k.getString(0)) else null
            }
        } catch (_: Exception) { null }
    }
}
