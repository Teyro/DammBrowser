package de.oejendorferdamm.dammbrowser.kern

import org.json.JSONObject

/**
 * Welche Seiten das Board öffnen darf. Liegen als regeln.json in DammBrowser/Alle und DammBrowser/Klasse …:
 * {"nurErlaubte": false, "erlaubt": ["anton.app"], "gesperrt": ["tiktok.com"]}. Ein Eintrag gilt auch für Unterseiten (www., de.…).
 */
data class Regeln(val nurErlaubte: Boolean = false, val erlaubt: Set<String> = emptySet(), val gesperrt: Set<String> = emptySet()) {

    fun darf(url: String, nurErlaubteLokal: Boolean = false): Boolean {
        if (url.startsWith("about:") || url.startsWith("data:") || url.startsWith("blob:")) return true
        val host = Adresse.host(url) ?: return false
        if (gesperrt.any { passt(host, it) }) return false
        if (!(nurErlaubte || nurErlaubteLokal)) return true
        // Die eingestellte Suche bleibt immer erreichbar, sonst kommt man nirgends hin
        return (erlaubt + Suche.entries.mapNotNull { Adresse.host(it.adresse) }).any { passt(host, it) }
    }

    /** Schule + Klasse: Sperren addieren sich, „nur erlaubte“ gilt, wenn einer es verlangt */
    operator fun plus(o: Regeln) = Regeln(nurErlaubte || o.nurErlaubte, erlaubt + o.erlaubt, gesperrt + o.gesperrt)

    fun json(): String = JSONObject().put("nurErlaubte", nurErlaubte).put("erlaubt", org.json.JSONArray(erlaubt.toList())).put("gesperrt", org.json.JSONArray(gesperrt.toList())).toString()

    companion object {
        private fun passt(host: String, eintrag: String): Boolean {
            val e = eintrag.trim().lowercase().removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/')
            return e.isNotEmpty() && (host == e || host.endsWith(".$e"))
        }

        fun aus(json: String?): Regeln = try {
            val o = JSONObject(json ?: return Regeln())
            fun liste(n: String) = o.optJSONArray(n)?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }.toSet() } ?: emptySet()
            Regeln(o.optBoolean("nurErlaubte"), liste("erlaubt"), liste("gesperrt"))
        } catch (_: Exception) { Regeln() }
    }
}
