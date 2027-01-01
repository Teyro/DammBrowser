package de.oejendorferdamm.dammbrowser.engine

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.ContentBlocking.AntiTracking
import java.io.File
import java.io.IOException

/** Alles, was die Firefox-Engine auf den Boards leichter macht. Gemessen mit scripts/tempo.py. */
object Tempo {
    /** Werbung, Zähl- und Schürf-Skripte gar nicht erst laden – auf Webseiten der größte Brocken */
    fun werbungWeg(): ContentBlocking.Settings = ContentBlocking.Settings.Builder()
        .antiTracking(AntiTracking.AD or AntiTracking.ANALYTIC or AntiTracking.SOCIAL or AntiTracking.CRYPTOMINING or
            AntiTracking.FINGERPRINTING or AntiTracking.STP or AntiTracking.EMAIL)
        // Mozillas Ausnahmen: was Seiten wirklich zum Funktionieren brauchen, bleibt erlaubt
        .allowListBaselineTrackingProtection(true)
        .allowListConvenienceTrackingProtection(true)
        .build()

    /** Engine-Vorgaben als Datei; nur so gelten sie schon beim allerersten Start. null = Standardwerte */
    fun vorgaben(c: Context): String? = try {
        val text = "prefs:\n" + werte(schwach(c)).joinToString("") { (name, wert) -> "  $name: $wert\n" }
        val datei = File(c.noBackupFilesDir, "gecko.yaml")
        if (!datei.exists() || datei.readText() != text) datei.writeText(text)
        datei.path
    } catch (_: IOException) { null }

    /** Ältere Boards: Android 8/9 oder wenig Speicher */
    private fun schwach(c: Context): Boolean {
        val am = c.getSystemService(ActivityManager::class.java)
        val m = ActivityManager.MemoryInfo().also(am::getMemoryInfo)
        return Build.VERSION.SDK_INT < 29 || am.isLowRamDevice || m.totalMem < 3_000_000_000L
    }

    private fun werte(schwach: Boolean): List<Pair<String, Any>> = listOf(
        // Ein Fenster, keine Tabs: statt bis zu 8 Seiten-Prozessen
        "dom.ipc.processCount" to if (schwach) 1 else 2,
        "dom.ipc.processPrelaunch.enabled" to !schwach,
        // Vorige Seiten fertig im Speicher halten („Zurück“ sofort) nur mit genug Speicher
        "browser.sessionhistory.max_total_viewers" to if (schwach) 1 else 3,
        // Nichts auf Verdacht laden
        "network.prefetch-next" to false,
        "network.http.speculative-parallel-limit" to 6,
        // Funktionen, für die es hier keine Bedienung gibt
        "browser.translations.enable" to false,
        "browser.ml.enable" to false,
        "extensions.ml.enabled" to false,
        "extensions.update.enabled" to false,
        "extensions.systemAddon.update.enabled" to false,
        "extensions.getAddons.cache.enabled" to false,
        "browser.ipProtection.enabled" to false,
        "signon.rememberSignons" to false,
        "signon.autofillForms" to false,
        "extensions.formautofill.addresses.capture.enabled" to false,
        "dom.push.enabled" to false,
        "dom.webnotifications.enabled" to false,
    ) + if (schwach) listOf("ui.prefersReducedMotion" to 1) else emptyList()   // Seiten lassen Zier-Animationen weg
}
