package de.oejendorferdamm.dammbrowser.kern

import java.net.URI
import java.net.URLEncoder

enum class Suche(val titel: String, val adresse: String) {
    FRAGFINN("fragFINN", "https://www.fragfinn.de/?s="),
    BLINDE_KUH("Blinde Kuh", "https://www.blinde-kuh.de/index.html?query="),
    STARTPAGE("Startpage", "https://www.startpage.com/do/search?query="),
}

object Adresse {
    /** Eingabe in der Adresszeile → Adresse: „anton.app“ → https://anton.app, „igel winter“ → Suche */
    fun ausEingabe(eingabe: String, suche: Suche): String {
        val t = eingabe.trim()
        if (t.startsWith("http://", true) || t.startsWith("https://", true)) return t
        val sieht = !t.contains(' ') && (t.contains('.') && !t.endsWith('.') || t.startsWith("localhost"))
        return if (sieht) "https://$t" else suche.adresse + URLEncoder.encode(t, "UTF-8")
    }

    /** Rechnername ohne „www.“ (für Regeln und Anzeige), null bei Unsinn */
    fun host(url: String): String? = try { URI(url).host?.lowercase()?.removePrefix("www.") } catch (_: Exception) { null }

    /** Für die Adresszeile: ohne https:// und ohne Schrägstrich am Ende */
    fun kurz(url: String): String = url.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')
}
