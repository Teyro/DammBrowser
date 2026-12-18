package de.oejendorferdamm.dammbrowser.kern

import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.asRequestBody

/** Kleiner WebDAV-Zugriff (GET, PUT, MKCOL) – Pfade relativ zum Datenordner, z. B. „DammBrowser/Klasse 2b/favoriten.json“ */
class Nextcloud(private val z: Zugang) {
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    private val anmeldung = Credentials.basic(z.benutzer, z.passwort)

    private fun adresse(pfad: String) = z.dav.trimEnd('/') + "/" + pfad.split('/').filter { it.isNotEmpty() }.joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
    private fun anfrage(pfad: String) = Request.Builder().url(adresse(pfad)).header("Authorization", anmeldung)

    /** Inhalt oder null (fehlt / kein Netz) */
    fun lies(pfad: String): String? = try {
        http.newCall(anfrage(pfad).get().build()).execute().use { if (it.isSuccessful) it.body?.string() else null }
    } catch (_: Exception) { null }

    /** true nur bei 404 – Netzfehler zählen nicht als „fehlt“ */
    fun fehlt(pfad: String): Boolean = try {
        http.newCall(anfrage(pfad).head().build()).execute().use { it.code == 404 }
    } catch (_: Exception) { false }

    fun schreibe(pfad: String, text: String): Boolean = sende(pfad, text.toRequestBody("application/json".toMediaTypeOrNull()))
    fun lade(pfad: String, datei: File, mime: String?): Boolean = sende(pfad, datei.asRequestBody(mime?.toMediaTypeOrNull()))

    private fun sende(pfad: String, body: okhttp3.RequestBody): Boolean = try {
        ordner(pfad.substringBeforeLast('/'))
        http.newCall(anfrage(pfad).put(body).build()).execute().use { it.isSuccessful }
    } catch (_: Exception) { false }

    /** Legt die Ordner der Reihe nach an (vorhandene melden 405 – egal) */
    private fun ordner(pfad: String) {
        val teile = pfad.split('/').filter { it.isNotEmpty() }
        for (i in teile.indices) try {
            http.newCall(anfrage(teile.take(i + 1).joinToString("/")).method("MKCOL", null).build()).execute().close()
        } catch (_: Exception) {}
    }
}
