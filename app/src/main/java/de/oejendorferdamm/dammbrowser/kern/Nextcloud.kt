package de.oejendorferdamm.dammbrowser.kern

import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.asRequestBody

/** Kleiner WebDAV-Zugriff (GET, PUT, MKCOL) – Pfade relativ zum Datenordner, z. B. „DammBrowser/Klasse 2b/favoriten.json“ */
class Nextcloud(private val z: Zugang) {
    private val anmeldung = Credentials.basic(z.benutzer, z.passwort)

    private fun adresse(pfad: String) = z.dav.trimEnd('/') + "/" + pfad.split('/').filter { it.isNotEmpty() }.joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
    private fun anfrage(pfad: String) = Request.Builder().url(adresse(pfad)).header("Authorization", anmeldung)

    /** Inhalt, null = Datei fehlt sicher (404); jeder andere Fehler wirft */
    @Throws(IOException::class)
    fun lies(pfad: String): String? = http.newCall(anfrage(pfad).get().build()).execute().use {
        if (it.code == 404) null else if (it.isSuccessful) it.body?.string() else throw IOException("HTTP ${it.code}")
    }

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

    private companion object {
        /** Einer für alle Abgleiche (Verbindungen und Threads wiederverwenden) */
        val http: OkHttpClient by lazy {
            OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS).build()
        }
    }
}
