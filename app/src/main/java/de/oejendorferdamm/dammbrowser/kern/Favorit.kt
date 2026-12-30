package de.oejendorferdamm.dammbrowser.kern

import org.json.JSONArray
import org.json.JSONObject

/** [herkunft]: "schule" (aus DammBrowser/Alle, nicht änderbar), "klasse" (mit allen Boards der Klasse geteilt) */
data class Favorit(val name: String, val url: String, val herkunft: String = KLASSE) {
    companion object {
        const val SCHULE = "schule"
        const val KLASSE = "klasse"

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

data class Besuch(val titel: String, val url: String, val zeit: Long) {
    companion object {
        private const val HOECHSTENS = 300

        /** Verlauf mit dem neuen Besuch vorn; dieselbe Seite noch einmal ändert höchstens den Titel */
        fun dazu(alt: List<Besuch>, titel: String?, url: String, jetzt: Long): List<Besuch> {
            if (!url.startsWith("http")) return alt
            val erster = alt.firstOrNull()
            if (erster?.url == url) return if (titel.isNullOrBlank() || erster.titel == titel) alt else listOf(erster.copy(titel = titel)) + alt.drop(1)
            return (listOf(Besuch(titel?.takeIf { it.isNotBlank() } ?: Adresse.kurz(url), url, jetzt)) + alt).take(HOECHSTENS)
        }
    }
}
