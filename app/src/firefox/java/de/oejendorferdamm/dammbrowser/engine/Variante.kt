package de.oejendorferdamm.dammbrowser.engine

import android.app.Activity

/** Variante „Firefox“: GeckoView, bringt die Engine selbst mit */
object Variante {
    fun engine(a: Activity, e: Ereignisse): Engine = GeckoEngine(a, e)
    fun beschreibung() = "Firefox (GeckoView ${org.mozilla.geckoview.BuildConfig.MOZ_APP_VERSION}) – unabhängig von der Android-Version"
    fun warnung(): String? = null
}
