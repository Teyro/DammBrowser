package de.oejendorferdamm.dammbrowser.kern

import org.json.JSONArray
import org.json.JSONObject

/** [herkunft]: "schule" (aus DammBrowser/Alle, am Board nicht änderbar), "haus" (mit allen Boards von Haus und Jahrgang geteilt) */
data class Favorit(val name: String, val url: String, val herkunft: String = HAUS) {
    companion object {
        const val SCHULE = "schule"
        const val HAUS = "haus"

        fun liste(json: String?, herkunft: String): List<Favorit> = try {
            val a = JSONArray(json ?: return emptyList())
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val url = o.optString("url").trim()
                if (url.startsWith("http")) Favorit(o.optString("name").trim().ifBlank { Adresse.kurz(url) }.take(40), url, herkunft) else null
            }.distinctBy { it.url }
        } catch (_: Exception) { emptyList() }

        /** Eigene Änderungen seit dem letzten Abgleich ([basis] → [lokal]) auf die Fassung der anderen Boards anwenden */
        fun vereinen(basis: List<Favorit>, lokal: List<Favorit>, andere: List<Favorit>): List<Favorit> {
            fun List<Favorit>.adressen() = map { it.url }.toSet()
            val entfernt = basis.adressen() - lokal.adressen()
            val neu = lokal.adressen() - basis.adressen()
            return (andere.filter { it.url !in entfernt } + lokal.filter { it.url in neu }).distinctBy { it.url }
        }

        fun json(l: List<Favorit>): String = JSONArray(l.map { JSONObject().put("name", it.name).put("url", it.url) }).toString(2)
    }
}

/** [klasse] = wer die Seite geöffnet hat (nur im Haus-Verlauf), [anzahl] = wie oft innerhalb einer Stunde */
data class Besuch(val titel: String, val url: String, val zeit: Long, val klasse: String = "", val anzahl: Int = 1) {
    companion object {
        private const val HOECHSTENS = 300
        private const val TAGE = 30
        private const val STUNDE = 60 * 60_000L

        fun liste(json: String?, klasse: String = ""): List<Besuch> = try {
            val a = JSONArray(json ?: return emptyList())
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { it.optString("u").startsWith("http") }
                .map { Besuch(it.optString("t"), it.optString("u"), it.optLong("z"), klasse, it.optInt("n", 1)) }
        } catch (_: Exception) { emptyList() }

        fun json(l: List<Besuch>) = JSONArray(l.map { JSONObject().put("t", it.titel).put("u", it.url).put("z", it.zeit).put("n", it.anzahl) })

        /** So geht eine Adresse in den Haus-Verlauf: ohne Anhängsel – dort stehen Suchwörter und Anmelde-Schlüssel (nur das YouTube-Video bleibt) */
        fun oeffentlich(url: String): String {
            val video = if (Adresse.host(url)?.endsWith("youtube.com") == true) Regex("[?&](v=[\\w-]+)").find(url)?.groupValues?.get(1) else null
            val schema = url.substringBefore("://") + "://"
            val rest = url.substringAfter("://").substringBefore('#').substringBefore('?')
            return schema + rest.substringBefore('/').substringAfterLast('@') + "/" + rest.substringAfter('/', "") + (video?.let { "?$it" } ?: "")
        }

        /** Haus-Verlauf dieses Boards bis zum nächsten Abgleich; [neu] = echter Aufruf, sonst kam nur der Titel nach */
        fun sammle(alt: List<Besuch>, b: Besuch, neu: Boolean): List<Besuch> {
            val u = oeffentlich(b.url)
            val da = alt.firstOrNull { it.url == u && b.zeit - it.zeit < STUNDE } ?: return listOf(Besuch(b.titel, u, b.zeit)) + alt
            return listOf(da.copy(titel = b.titel, zeit = b.zeit, anzahl = da.anzahl + if (neu) 1 else 0)) + (alt - da)
        }

        /** Was von einem Board in der Nextcloud stehen bleibt */
        fun aufheben(l: List<Besuch>, jetzt: Long) = l.filter { jetzt - it.zeit < TAGE * 24 * STUNDE }.sortedByDescending { it.zeit }.take(1000)

        /** Verlauf mit dem neuen Besuch vorn; dieselbe Seite noch einmal ändert höchstens den Titel */
        fun dazu(alt: List<Besuch>, titel: String?, url: String, jetzt: Long): List<Besuch> {
            if (!url.startsWith("http")) return alt
            val erster = alt.firstOrNull()
            if (erster?.url == url) return if (titel.isNullOrBlank() || erster.titel == titel) alt else listOf(erster.copy(titel = titel)) + alt.drop(1)
            return (listOf(Besuch(titel?.takeIf { it.isNotBlank() } ?: Adresse.kurz(url), url, jetzt)) + alt).take(HOECHSTENS)
        }
    }
}
