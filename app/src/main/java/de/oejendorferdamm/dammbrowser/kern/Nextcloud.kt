package de.oejendorferdamm.dammbrowser.kern

import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.asRequestBody

/** Kleiner WebDAV-Zugriff (GET, PUT, MKCOL, PROPFIND, DELETE) – Pfade relativ zum Datenordner, z. B. „DammBrowser/Klasse 2b/favoriten.json“ */
class Nextcloud(private val z: Zugang) {
    private val anmeldung = Credentials.basic(z.benutzer, z.passwort)

    private fun adresse(pfad: String) = z.dav.trimEnd('/') + "/" + pfad.split('/').filter { it.isNotEmpty() }.joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
    private fun anfrage(pfad: String) = Request.Builder().url(adresse(pfad)).header("Authorization", anmeldung)

    /** Inhalt, null = Datei fehlt sicher (404); jeder andere Fehler wirft */
    @Throws(IOException::class)
    fun lies(pfad: String): String? = http.newCall(anfrage(pfad).get().build()).execute().use {
        if (it.code == 404) null else if (it.isSuccessful) it.body?.string() else throw IOException("HTTP ${it.code}")
    }

    /** Namen im Ordner; leer, wenn es ihn nicht gibt */
    @Throws(IOException::class)
    fun liste(ordner: String): List<String> = http.newCall(anfrage(ordner).header("Depth", "1").method("PROPFIND", null).build()).execute().use {
        if (it.code == 404) emptyList() else if (it.code == 207) namen(it.body?.string().orEmpty()) else throw IOException("HTTP ${it.code}")
    }

    @Throws(IOException::class)
    fun loesche(pfad: String) = http.newCall(anfrage(pfad).delete().build()).execute().use { if (!it.isSuccessful && it.code != 404) throw IOException("HTTP ${it.code}") }

    @Throws(IOException::class)
    fun schreibe(pfad: String, text: String) = sende(pfad, text.toRequestBody("application/json".toMediaTypeOrNull()))
    @Throws(IOException::class)
    fun lade(pfad: String, datei: File, mime: String?) = sende(pfad, datei.asRequestBody(mime?.toMediaTypeOrNull()))

    private fun sende(pfad: String, body: okhttp3.RequestBody) {
        ordner(pfad.substringBeforeLast('/'))
        http.newCall(anfrage(pfad).put(body).build()).execute().use { if (!it.isSuccessful) throw IOException("HTTP ${it.code}") }
    }

    /** Legt die Ordner der Reihe nach an (vorhandene melden 405 – egal) */
    private fun ordner(pfad: String) {
        val teile = pfad.split('/').filter { it.isNotEmpty() }
        for (i in teile.indices) try {
            http.newCall(anfrage(teile.take(i + 1).joinToString("/")).method("MKCOL", null).build()).execute().close()
        } catch (_: Exception) {}
    }

    companion object {
        /** PROPFIND-Antwort → Namen; der erste Eintrag ist der Ordner selbst */
        fun namen(xml: String): List<String> = Regex("<(?:\\w+:)?href>([^<]*)</", RegexOption.IGNORE_CASE).findAll(xml).drop(1)
            .map { URLDecoder.decode(it.groupValues[1].trimEnd('/').substringAfterLast('/').replace("+", "%2B"), "UTF-8") }.toList()

        /** Einer für alle Abgleiche (Verbindungen und Threads wiederverwenden) */
        private val http: OkHttpClient by lazy {
            OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS).build()
        }
    }
}
