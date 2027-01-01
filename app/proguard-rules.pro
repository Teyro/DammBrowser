# Eigener Code bleibt vollständig – R8 schrumpft nur die Bibliotheken. GeckoView bringt eigene Regeln mit.
-keep class de.oejendorferdamm.** { *; }
-dontwarn org.jetbrains.annotations.**
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# GeckoView liest die Vorgaben (Tempo.kt) per Reflection aus einer YAML-Datei
-keep class org.mozilla.gecko.util.DebugConfig { *; }
-keep class org.yaml.snakeyaml.** { *; }
-dontwarn java.beans.**
