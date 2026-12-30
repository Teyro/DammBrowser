package de.oejendorferdamm.dammbrowser

import de.oejendorferdamm.dammbrowser.kern.Adresse
import de.oejendorferdamm.dammbrowser.kern.Besuch
import de.oejendorferdamm.dammbrowser.kern.Downloads
import de.oejendorferdamm.dammbrowser.kern.Favorit
import de.oejendorferdamm.dammbrowser.kern.Regeln
import de.oejendorferdamm.dammbrowser.kern.Suche
import de.oejendorferdamm.dammbrowser.kern.Zugang
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class KernTest {
    @Test fun eingabe() {
        assertEquals("https://anton.app", Adresse.ausEingabe("anton.app", Suche.FRAGFINN))
        assertEquals("https://www.fragfinn.de/?s=igel+im+winter", Adresse.ausEingabe("igel im winter", Suche.FRAGFINN))
        assertEquals("http://x.de/a", Adresse.ausEingabe(" http://x.de/a ", Suche.FRAGFINN))
        assertEquals("anton.app/de", Adresse.kurz("https://www.anton.app/de/"))
    }

    @Test fun regeln() {
        val r = Regeln(gesperrt = setOf("tiktok.com"), erlaubt = setOf("anton.app"))
        assertFalse(r.darf("https://www.tiktok.com/x"))
        assertFalse(r.darf("https://m.tiktok.com/"))
        assertTrue(r.darf("https://nottiktok.com/"))
        assertTrue(r.darf("https://wikipedia.org/"))
        assertFalse(r.darf("https://wikipedia.org/", nurErlaubteLokal = true))
        assertTrue(r.darf("https://de.anton.app/", nurErlaubteLokal = true))
        assertTrue("Suche bleibt erreichbar", r.darf("https://www.fragfinn.de/?s=x", nurErlaubteLokal = true))
        val zusammen = r + Regeln(nurErlaubte = true, gesperrt = setOf("youtube.com"))
        assertFalse(zusammen.darf("https://youtube.com/"))
        assertFalse(zusammen.darf("https://wikipedia.org/"))
        assertEquals(r, Regeln.aus(r.json()))
        assertEquals(Regeln(), Regeln.aus("kaputt"))
    }

    @Test fun favoriten() {
        val l = Favorit.liste("""[{"name":"Anton","url":"https://anton.app"},{"url":"https://anton.app"},{"name":"x","url":"javascript:alert(1)"},{"url":"https://a.de/"}]""", Favorit.KLASSE)
        assertEquals(listOf("Anton", "a.de"), l.map { it.name })
        assertEquals(l, Favorit.liste(Favorit.json(l), Favorit.KLASSE))
    }

    @Test fun klassenFavoritenZusammenfuehren() {
        fun f(vararg n: String) = n.map { Favorit(it, "https://$it.de/") }
        // Dieses Board: b entfernt, d neu. Anderes Board inzwischen: c neu.
        assertEquals(f("a", "c", "d"), Favorit.vereinen(basis = f("a", "b"), lokal = f("a", "d"), andere = f("a", "b", "c")))
        assertEquals("nichts geändert → Fassung der anderen", f("c"), Favorit.vereinen(f("a"), f("a"), f("c")))
        assertEquals("beide dasselbe neu", f("a"), Favorit.vereinen(emptyList(), f("a"), f("a")))
    }

    @Test fun verlauf() {
        val a = Besuch.dazu(emptyList(), null, "https://a.de/", 1)
        assertEquals(listOf(Besuch("a.de", "https://a.de/", 1)), a)
        assertEquals(listOf(Besuch("A", "https://a.de/", 1)), Besuch.dazu(a, "A", "https://a.de/", 2))
        assertSame(a, Besuch.dazu(a, null, "https://a.de/", 2))
        assertSame(a, Besuch.dazu(a, "x", "about:blank", 2))
        assertEquals(300, (1..400).fold(emptyList<Besuch>()) { l, i -> Besuch.dazu(l, "s", "https://a.de/$i", i.toLong()) }.size)
    }

    @Test fun zugang() {
        val json = """{"klasse":"2b","nextcloud":{"server":"https://cloud.example","benutzer":"x@y.de","benutzerId":"abc","wurzel":"NAS/clever Touch",
            "haeuser":[{"name":"Verwaltung","jahrgaenge":[],"passwort":"v"},{"name":"Haus 2","jahrgaenge":[3],"passwort":"h2"},{"name":"Haus 4","jahrgaenge":[1,2],"passwort":"h4"}]}}"""
        val z = Zugang.aus(json)!!
        assertEquals("https://cloud.example/remote.php/dav/files/abc/NAS/clever%20Touch", z.dav)
        assertEquals("h4", z.passwort)
        assertEquals("x@y.de", z.benutzer)
        assertNull(Zugang.aus("""{"nextcloud":{}}"""))
    }

    @Test fun dateinamen() {
        assertEquals("Blatt Igel.pdf", Downloads.dateiname("https://a.de/x", "attachment; filename=\"Blatt Igel.pdf\""))
        assertEquals("ä.pdf", Downloads.dateiname("https://a.de/x", "attachment; filename*=UTF-8''%C3%A4.pdf"))
        assertEquals("b.pdf", Downloads.dateiname("https://a.de/b.pdf?x=1", null))
        assertEquals("Blatt Igel+1.pdf", Downloads.dateiname("https://a.de/Blatt%20Igel+1.pdf#s2", null))
        assertEquals("kaputtes % stürzt nicht ab", "100%.pdf", Downloads.dateiname("https://a.de/x", "attachment; filename=\"100%.pdf\""))
        assertEquals("100%.pdf", Downloads.dateiname("https://a.de/100%.pdf", null))
        assertEquals("ä.pdf", Downloads.dateiname("https://a.de/x", "attachment; filename=\"a.pdf\"; filename*=UTF-8''%C3%A4.pdf"))
        val ordner = Files.createTempDirectory("dl").toFile()
        java.io.File(ordner, "a.pdf").writeText("x")
        assertEquals("a (2).pdf", Downloads.freieDatei(ordner, "a.pdf").name)
        assertEquals("a_b.pdf", Downloads.freieDatei(ordner, "a/b.pdf").name)
    }
}
