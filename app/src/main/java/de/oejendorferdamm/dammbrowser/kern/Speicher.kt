package de.oejendorferdamm.dammbrowser.kern

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Alles, was auf dem Board bleibt: Einstellungen, Favoriten (Schule/Klasse), Regeln, Verlauf */
class Speicher(c: Context) {
    private val p = c.getSharedPreferences("dammbrowser", Context.MODE_PRIVATE)

    /** "auto", "webview" oder "gecko" */
    var engine: String
        get() = p.getString("engine", "auto")!!
        set(v) = p.edit().putString("engine", v).apply()
    var suche: Suche
        get() = Suche.entries.firstOrNull { it.name == p.getString("suche", null) } ?: Suche.FRAGFINN
        set(v) = p.edit().putString("suche", v.name).apply()
    /** Minuten ohne Berührung bis zum Zurücksetzen, 0 = aus */
    var ruhe: Int
        get() = p.getInt("ruhe", 20)
        set(v) = p.edit().putInt("ruhe", v).apply()
    var nurErlaubte: Boolean
        get() = p.getBoolean("nurErlaubte", false)
        set(v) = p.edit().putBoolean("nurErlaubte", v).apply()

    var favSchule: List<Favorit>
        get() = Favorit.liste(p.getString("favSchule", null), Favorit.SCHULE).ifEmpty { VORGABE }
        set(v) = p.edit().putString("favSchule", Favorit.json(v)).apply()
    var favKlasse: List<Favorit>
        get() = Favorit.liste(p.getString("favKlasse", null), Favorit.KLASSE)
        set(v) = p.edit().putString("favKlasse", Favorit.json(v)).putLong("favKlasseGeaendert", System.currentTimeMillis()).apply()
    /** Klassen-Favoriten am Board geändert, aber noch nicht in der Nextcloud */
    var favKlasseOffen: Boolean
        get() = p.getBoolean("favKlasseOffen", false)
        set(v) = p.edit().putBoolean("favKlasseOffen", v).apply()

    var regeln: Regeln
        get() = Regeln.aus(p.getString("regeln", null))
        set(v) = p.edit().putString("regeln", v.json()).apply()

    var letzterAbgleich: Long
        get() = p.getLong("abgleich", 0)
        set(v) = p.edit().putLong("abgleich", v).apply()
    var klasse: String
        get() = p.getString("klasse", "")!!
        set(v) = p.edit().putString("klasse", v).apply()

    var verlauf: List<Besuch>
        get() = try {
            val a = JSONArray(p.getString("verlauf", "[]"))
            (0 until a.length()).map { a.getJSONObject(it).let { o -> Besuch(o.optString("t"), o.optString("u"), o.optLong("z")) } }
        } catch (_: Exception) { emptyList() }
        set(v) = p.edit().putString("verlauf", JSONArray(v.take(MAX_VERLAUF).map { JSONObject().put("t", it.titel).put("u", it.url).put("z", it.zeit) }).toString()).apply()

    fun besucht(titel: String?, url: String) {
        if (!url.startsWith("http")) return
        val alt = verlauf
        if (alt.firstOrNull()?.url == url) { if (!titel.isNullOrBlank() && alt.first().titel != titel) verlauf = listOf(alt.first().copy(titel = titel)) + alt.drop(1); return }
        verlauf = listOf(Besuch(titel?.takeIf { it.isNotBlank() } ?: Adresse.kurz(url), url, System.currentTimeMillis())) + alt
    }

    companion object {
        const val MAX_VERLAUF = 300
        /** Bis die Schule eigene Favoriten in DammBrowser/Alle ablegt */
        val VORGABE = listOf(
            Favorit("fragFINN", "https://www.fragfinn.de/", Favorit.SCHULE),
            Favorit("Blinde Kuh", "https://www.blinde-kuh.de/", Favorit.SCHULE),
            Favorit("Anton", "https://anton.app/de/", Favorit.SCHULE),
            Favorit("Antolin", "https://antolin.westermann.de/", Favorit.SCHULE),
            Favorit("Kinderzeitmaschine", "https://www.kinderzeitmaschine.de/", Favorit.SCHULE),
        )
    }
}
