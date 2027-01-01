package de.oejendorferdamm.dammbrowser.kern

import android.content.Context

/** Alles, was auf dem Board bleibt: Einstellungen, Favoriten (Schule/Haus), Regeln, Verlauf */
class Speicher(c: Context) {
    private val p = c.getSharedPreferences("dammbrowser", Context.MODE_PRIVATE)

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
        get() = p.getString("favSchule", null)?.let { Favorit.liste(it, Favorit.SCHULE) } ?: VORGABE
        set(v) = p.edit().putString("favSchule", Favorit.json(v)).apply()
    /** Gespeichert unter „favKlasse“: Bis 27.1.1 teilte nur die Klasse; so gehen deren Favoriten beim Update ans Haus */
    val favHaus: List<Favorit>
        get() = Favorit.liste(p.getString("favKlasse", null), Favorit.HAUS)
    /** Haus-Favoriten am Board geändert, aber noch nicht in der Nextcloud */
    val favHausOffen: Boolean get() = p.getBoolean("favKlasseOffen", false)
    /** Stand des letzten Abgleichs – der Unterschied zu [favHaus] sind die eigenen Änderungen */
    val favHausBasis: List<Favorit>
        get() = Favorit.liste(p.getString("favKlasseBasis", null), Favorit.HAUS)

    /** Änderung am Board (Haupt-Thread) */
    @Synchronized
    fun favHausAendern(aendern: (List<Favorit>) -> List<Favorit>): List<Favorit> {
        val alt = favHaus
        val neu = aendern(alt)
        p.edit().apply {
            if (!favHausOffen) putString("favKlasseBasis", Favorit.json(alt))
            putString("favKlasse", Favorit.json(neu)).putBoolean("favKlasseOffen", true)
        }.apply()
        return neu
    }

    /** Ergebnis des Abgleichs (Hintergrund); was seit [vorher] am Board dazukam, bleibt offen für das nächste Mal */
    @Synchronized
    fun favHausUebernehmen(vorher: List<Favorit>, neu: List<Favorit>) {
        val jetzt = favHaus
        p.edit().putString("favKlasse", Favorit.json(Favorit.vereinen(vorher, jetzt, neu))).putString("favKlasseBasis", Favorit.json(neu))
            .putBoolean("favKlasseOffen", jetzt != vorher).apply()
    }

    /** Board gehört jetzt zu [neu]. Favoriten und Besuche des alten Hauses gehen nicht mit;
     *  nur beim allerersten Mal ([gruppe] leer) kommen die vorhandenen Favoriten mit. */
    @Synchronized
    fun gruppeWechseln(neu: String) = p.edit().apply {
        if (gruppe.isNotEmpty()) remove("favKlasse").remove("favKlasseBasis").remove("favKlasseOffen")
        else if (favHaus.isNotEmpty()) putString("favKlasseBasis", "[]").putBoolean("favKlasseOffen", true)
        remove("hausOffen").putString("gruppe", neu)
    }.apply()

    /** „Haus 4 Jahrgang 2“, „Verwaltung“ … – leer, bis der erste Abgleich geklappt hat */
    val gruppe: String get() = p.getString("gruppe", "")!!
    /** Name dieses Browsers in der Nextcloud (zufällig, sagt nichts über Gerät oder Person) */
    val kennung: String
        @Synchronized get() = p.getString("kennung", null) ?: java.util.UUID.randomUUID().toString().take(8).also { p.edit().putString("kennung", it).apply() }

    /** Besuche für den Haus-Verlauf, die noch nicht in der Nextcloud stehen; überstehen das Abmelden */
    val hausOffen: List<Besuch> get() = Besuch.liste(p.getString("hausOffen", null))
    @Synchronized
    fun hausOffenAendern(aendern: (List<Besuch>) -> List<Besuch>) = p.edit().putString("hausOffen", Besuch.json(aendern(hausOffen).take(500)).toString()).apply()
    /** Was alle Boards des Hauses besucht haben – nur im Arbeitsspeicher, kommt mit jedem Abgleich neu */
    @Volatile
    var hausVerlauf: List<Besuch> = emptyList()

    /** Wird bei jedem Seitenaufruf gefragt – deshalb nur einmal aus dem Speicher gelesen */
    @Volatile
    var regeln: Regeln = Regeln.aus(p.getString("regeln", null))
        set(v) { field = v; p.edit().putString("regeln", v.json()).apply() }

    /** Seit dem letzten Abmelden wurde gesurft (gemerkt, damit auch nach einem Neustart aufgeräumt wird) */
    var benutzt: Boolean
        get() = if (p.contains("benutzt")) p.getBoolean("benutzt", false) else verlauf.isNotEmpty()
        set(v) = p.edit().putBoolean("benutzt", v).apply()

    var letzterAbgleich: Long
        get() = p.getLong("abgleich", 0)
        set(v) = p.edit().putLong("abgleich", v).apply()
    var klasse: String
        get() = p.getString("klasse", "")!!
        set(v) = p.edit().putString("klasse", v).apply()

    var verlauf: List<Besuch>
        get() = Besuch.liste(p.getString("verlauf", null))
        set(v) = p.edit().putString("verlauf", Besuch.json(v).toString()).apply()

    companion object {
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
