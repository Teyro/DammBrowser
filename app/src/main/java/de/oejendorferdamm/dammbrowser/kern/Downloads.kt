package de.oejendorferdamm.dammbrowser.kern

import android.content.Context
import de.oejendorferdamm.dammbrowser.engine.DownloadQuelle
import java.io.File

/** Ein Download im Ordner Downloads der App; [fortschritt] in Bytes, [fertig]/[fehler] am Ende */
class Download(val datei: File, val mime: String?, var bytes: Long = 0, var fertig: Boolean = false, var fehler: Boolean = false)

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

    /** Lädt im Hintergrund; [melde] wird zwischendurch und am Ende aufgerufen (Hintergrund-Thread) */
    fun starte(c: Context, q: DownloadQuelle, melde: (Download) -> Unit): Download {
        val d = Download(freieDatei(ordner(c), q.name), q.mime)
        Thread {
            try {
                q.oeffnen().use { ein ->
                    d.datei.outputStream().use { aus ->
                        val puffer = ByteArray(64 * 1024)
                        var zuletzt = 0L
                        while (true) {
                            val n = ein.read(puffer); if (n < 0) break
                            aus.write(puffer, 0, n); d.bytes += n
                            if (System.currentTimeMillis() - zuletzt > 300) { zuletzt = System.currentTimeMillis(); melde(d) }
                        }
                    }
                }
                d.fertig = true
            } catch (_: Exception) { d.fehler = true; d.datei.delete() }
            melde(d)
        }.start()
        return d
    }
}
