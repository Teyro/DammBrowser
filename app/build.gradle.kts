plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "de.oejendorferdamm.dammbrowser"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "de.oejendorferdamm.dammbrowser"
        minSdk = 26
        targetSdk = 34
        // Version = Datum: Jahr.Monat.Tag (zweites Release am selben Tag: .1 dahinter)
        versionName = "27.1.1.2"
        versionCode = versionName!!.split(".").map { it.toInt() }.let { p -> p[0] * 1_000_000 + p[1] * 10_000 + p[2] * 100 + p.getOrElse(3) { 0 } }
    }

    // Zwei Apps aus einem Code: „firefox“ bringt GeckoView mit (groß, läuft auf jedem Board), „webview“ nutzt die
    // eingebaute Android-WebView (klein). Eigene App-IDs → nebeneinander installierbar; Firefox behält die bisherige ID.
    flavorDimensions += "engine"
    productFlavors {
        create("firefox") { dimension = "engine"; manifestPlaceholders["appName"] = "DammBrowser FF" }
        create("webview") { dimension = "engine"; applicationIdSuffix = ".webview"; manifestPlaceholders["appName"] = "DammBrowser WebView" }
    }

    // Gecko ist je Prozessor-Art ~150 MB groß → eine APK je Art; die WebView-Variante braucht nur die gemeinsame (siehe unten)
    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86_64")
            isUniversalApk = true
        }
    }

    // Wird nur in CI über Umgebungsvariablen gesetzt (siehe .github/workflows/release.yml) – derselbe Schlüssel wie DammBoard/DammTable
    val releaseKeystorePfad = System.getenv("RELEASE_KEYSTORE_PATH")
    signingConfigs {
        if (releaseKeystorePfad != null) {
            create("release") {
                storeFile = file(releaseKeystorePfad)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
                storeType = "PKCS12"
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (releaseKeystorePfad != null) signingConfig = signingConfigs.getByName("release")
        }
        // Wie Release (R8), aber mit Debug-Schlüssel installierbar – für die Prüfung im Emulator
        create("pruefung") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    // Gecko-Bibliotheken komprimiert in die APK (sonst ~200 MB Download); Android entpackt sie beim Installieren
    packaging {
        jniLibs { useLegacyPackaging = true }
        resources { excludes += "okhttp3/internal/publicsuffix/**" } // nur für Cookies gebraucht, der Abgleich nutzt keine
    }
    androidResources { localeFilters += "de" } // Oberfläche ist deutsch; spart die ~80 Übersetzungen der Bibliotheken

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

androidComponents {
    onVariants { v ->
        v.outputs.forEach { o -> o.enabled.set(o.filters.isEmpty() == (v.flavorName == "webview")) }
    }
}

dependencies {
    "firefoxImplementation"("org.mozilla.geckoview:geckoview:161.0.20261130185826")
    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")   // WebDAV (MKCOL/PUT) für den Nextcloud-Abgleich
    implementation("com.google.zxing:core:3.5.3")          // QR-Code „Aufs Handy“
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
