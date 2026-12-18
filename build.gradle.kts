// Neuere Werkzeuge als die anderen Damm-Apps: GeckoView braucht Kotlin 2.4 und compileSdk 37 (AGP 9 mit eingebautem Kotlin)
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.android") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}
