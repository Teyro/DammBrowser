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

        fun json(l: List<Favorit>): String = JSONArray(l.map { JSONObject().put("name", it.name).put("url", it.url) }).toString(2)
    }
}

data class Besuch(val titel: String, val url: String, val zeit: Long)
