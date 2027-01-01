# Auch der eigene Code wird geschrumpft. Was das Manifest nennt (Activities, Widgets, Empfänger), behält R8 von selbst;
# wer Klassen beim Namen anspricht (Reflexion), braucht hier eine eigene Regel.
-dontwarn org.jetbrains.annotations.**
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# GeckoView liest die Vorgaben (Tempo.kt) per Reflection aus einer YAML-Datei
-keep class org.mozilla.gecko.util.DebugConfig { *; }
-keep class org.yaml.snakeyaml.** { *; }
-dontwarn java.beans.**
