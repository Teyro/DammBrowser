package de.oejendorferdamm.dammbrowser.ui

import androidx.compose.ui.graphics.Color

// DammZeit-Optik: heller Grund, weiße Karten, rote Akzentfarbe
object Farben {
    val Grund = Color(0xFFECEEF1)
    val Karte = Color.White
    val Linie = Color(0xFFE1E4E8)
    val Text = Color(0xFF1F2124)
    val Text2 = Color(0xFF6B7078)
    val Rot = Color(0xFFE01E3C)
    val Gruen = Color(0xFF16A34A)
    val Blau = Color(0xFF00687A)
    private val kacheln = listOf(0xFF1C6DD0, 0xFF16A34A, 0xFFF59E0B, 0xFF7C3AED, 0xFF0EA5A4, 0xFFE01E3C, 0xFFDB2777, 0xFF0F766E).map { Color(it) }
    /** Feste Farbe je Adresse, damit eine Kachel immer gleich aussieht */
    fun kachel(url: String) = kacheln[Math.floorMod(url.hashCode(), kacheln.size)]
}
