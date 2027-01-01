package de.oejendorferdamm.dammbrowser.engine

import android.app.Activity
import android.webkit.WebView

/** Variante „WebView“: die eingebaute Android-WebView – kleine APK, Alter hängt vom Board ab */
object Variante {
    /** So heißt die Variante im DammDashboard */
    const val ART = "WebView"

    /** Ältere WebView-Versionen bekommen keine Sicherheitsupdates mehr */
    private const val MINDESTENS = 120

    /** Hauptversion der eingebauten WebView (0 = fehlt/unbekannt) */
    private val version: Int by lazy {
        try { WebView.getCurrentWebViewPackage()?.versionName?.substringBefore('.')?.toIntOrNull() ?: 0 } catch (_: Throwable) { 0 }
    }

    fun engine(a: Activity, e: Ereignisse): Engine = WebViewEngine(a, e)
    fun beschreibung() = "Android-WebView ${version.takeIf { it > 0 } ?: "(Version unbekannt)"}"
    fun warnung(): String? = if (version < MINDESTENS) "WebView dieses Boards ist veraltet – besser „DammBrowser FF“ nehmen" else null
}
