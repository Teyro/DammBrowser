package de.oejendorferdamm.dammbrowser.kern

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.oejendorferdamm.dammbrowser.engine.DownloadQuelle
import java.io.File
import java.net.URLDecoder

/** Ein Download im Ordner Downloads der App; [bytes], [fertig] und [fehler] beobachtet die Oberfläche */
class Download(val datei: File, val mime: String?, bytes: Long = 0, fertig: Boolean = false) {
    var bytes by mutableLongStateOf(bytes)
    var fertig by mutableStateOf(fertig)
    var fehler by mutableStateOf(false)
}

object Downloads {
    fun ordner(c: Context) = File(c.getExternalFilesDir(null) ?: c.filesDir, "Downloads").apply { mkdirs() }

    fun vorhandene(c: Context): List<Download> =
        ordner(c).listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }?.map { Download(it, null, it.length(), fertig = true) }.orEmpty()

    /** Freier Name: „Blatt.pdf“, „Blatt (2).pdf“ … */
    fun freieDatei(ordner: File, name: String): File {
        val sauber = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(120).ifBlank { "download" }
        var f = File(ordner, sauber)
        var i = 2
        while (f.exists()) { f = File(ordner, sauber.substringBeforeLast('.', sauber) + " ($i)" + (if (sauber.contains('.')) "." + sauber.substringAfterLast('.') else "")); i++ }
        return f
    }

    /** Dateiname aus Content-Disposition, sonst aus der Adresse */
    fun dateiname(url: String, disposition: String?): String {
        val d = disposition.orEmpty()
        Regex("filename\\*=(?:UTF-8|utf-8)''([^\";]+)").find(d)?.let { return entschluesselt(it.groupValues[1]) }
        Regex("filename=\"?([^\";]+)").find(d)?.let { return it.groupValues[1].trim() }
        return entschluesselt(url.substringBefore('?').substringBefore('#').substringAfterLast('/')).ifBlank { "download" }
    }

    /** %20 → Leerzeichen; „+“ bleibt, kaputte %-Zeichen („100%.pdf“) auch */
    private fun entschluesselt(t: String) = try { URLDecoder.decode(t.replace("+", "%2B"), "UTF-8") } catch (_: IllegalArgumentException) { t }

    /** Lädt im Hintergrund; [ende] kommt genau einmal (Hintergrund-Thread) */
    fun starte(c: Context, q: DownloadQuelle, ende: (Download) -> Unit): Download {
        // gleich anlegen, sonst bekommt ein zweiter Download denselben Namen
        val d = Download(freieDatei(ordner(c), q.name).also { try { it.createNewFile() } catch (_: java.io.IOException) {} }, q.mime)
        Thread {
            try {
                q.oeffnen().use { ein ->
                    d.datei.outputStream().use { aus ->
                        val puffer = ByteArray(64 * 1024)
                        var summe = 0L
                        var zuletzt = 0L
                        while (true) {
                            val n = ein.read(puffer); if (n < 0) break
                            aus.write(puffer, 0, n); summe += n
                            if (System.nanoTime() - zuletzt > 300_000_000) { zuletzt = System.nanoTime(); d.bytes = summe }
                        }
                        d.bytes = summe
                    }
                }
                d.fertig = true
            } catch (_: Exception) { d.fehler = true; d.datei.delete() }
            ende(d)
        }.start()
        return d
    }
}
