# DammBrowser

Schlanker Schul-Browser für die Clevertouch-Boards der Schule Öjendorfer Damm – eine Oberfläche, zwei Varianten:

| | **DammBrowser FF** | **DammBrowser WebView** |
|---|---|---|
| Engine | GeckoView von Mozilla (Firefox), immer dabei | eingebaute Android-WebView (Chromium) |
| Geeignet für | alle Boards ab Android 8, auch mit alter WebView | Boards mit aktueller WebView (≥ 120) |
| Datei | `DammBrowser-FF-<abi>.apk` (~95 MB) | `DammBrowser-WebView.apk` (wenige MB) |
| App-ID | `de.oejendorferdamm.dammbrowser` | `de.oejendorferdamm.dammbrowser.webview` |

Beide lassen sich nebeneinander installieren; Verlauf, Logins und Einstellungen sind getrennt.

- **Startseite** mit Uhr, Suche (fragFINN, Blinde Kuh oder Startpage) und großen Kacheln wie im DammLauncher.
- **Hausweise gemeinsam**: Alle Boards von Haus und Jahrgang (Ordner `DammBrowser/Haus 4 Jahrgang 2`) teilen Startseite, Favoriten, Sperren
  und Verlauf. Zwei Klassenstufen in einem Haus bleiben getrennt. Das Haus ergibt sich aus der Klasse in DammTable; einzelne Boards
  (z. B. Verwaltung) ordnet das [DammDashboard](https://github.com/Teyro/DammDashboard) zu. Abgleich alle 30–45 Minuten.
- **Favoriten** der Schule (`DammBrowser/Alle/favoriten.json`) und des Hauses – ☆ auf einer Seite legt sie allen Boards des Hauses auf die Startseite.
- **Regeln** (`regeln.json` in Alle, Haus oder Klasse): `{"nurErlaubte": false, "erlaubt": ["anton.app"], "gesperrt": ["tiktok.com"]}`.
- **Verlauf** mit Suche und Filter: dieses Board oder das ganze Haus, mit Klasse an jeder Seite. Geteilt werden Titel und Adresse ohne
  Anhängsel (`?…`, also ohne Suchwörter und Anmelde-Schlüssel), nie ein Name; nach 30 Tagen ist es weg. In der Verwaltung wird kein Verlauf geteilt.
- **Downloads** öffnen oder in die Nextcloud der Klasse legen; **Bild speichern** vom sichtbaren Ausschnitt.
- **Tafel-Zoom** A+ (100/125/150 %), **Aufs Handy** (QR-Code der Seite).
- **Alles abmelden** – von Hand oder automatisch nach 10/20 min Ruhe: Cookies, Logins, Verlauf weg.
- **Tempo (FF)**: blockt Werbung und Zählskripte, kommt mit wenigen Prozessen aus; Übersetzen, Passwort-Merken, Push und
  Vorab-Laden sind aus (`Tempo.kt`). `scripts/tempo.py` misst bei jeder Prüfung gegen die veröffentlichte Version.
- Nextcloud-Zugang und Klasse kommen automatisch aus **DammTable** (gleicher Signaturschlüssel nötig).

## Installieren über F-Droid

Beide Varianten gibt es im eigenen F-Droid-Repo – mit automatischen Updates:
**https://teyro.github.io/damm-fdroid/** (Anleitung und QR-Code).

Symbol: Biber (eigene Zeichnung) – mit kleiner Flamme = FF, mit kleiner Weltkugel = WebView.

## Bauen

Braucht JDK 21. `./gradlew assembleFirefoxDebug` bzw. `assembleWebviewDebug`. Gemeinsamer Code in `app/src/main`,
die Engines in `app/src/firefox` und `app/src/webview`.
Release: Push auf `main` baut und veröffentlicht alle APKs. Version = Datum (`26.12.31`).
Push auf `pruefung` testet beide Varianten im Emulator (`scripts/ui_pruefung.py`), Ergebnis im Zweig `pruefung-ergebnis`.

Lizenz: GPL v3. GeckoView: MPL 2.0.
