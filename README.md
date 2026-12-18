# DammBrowser

Schlanker Schul-Browser für die Clevertouch-Boards der Schule Öjendorfer Damm – eine Oberfläche, zwei Engines.

- **Engine automatisch:** ab Android 10 mit aktueller WebView (≥ 120) die eingebaute Android-WebView (Chromium),
  sonst **GeckoView** von Mozilla (Firefox-Engine, bringt sich selbst mit – auch auf Android 8 aktuell).
  In den Einstellungen fest wählbar.
- **Startseite** mit Uhr, Suche (fragFINN, Blinde Kuh oder Startpage) und großen Kacheln wie im DammLauncher.
- **Favoriten** der Schule (`DammBrowser/Alle/favoriten.json`) und der Klasse (`DammBrowser/Klasse 2b/favoriten.json`) –
  ☆ auf einer Seite teilt sie mit allen Boards der Klasse.
- **Regeln** (`regeln.json` in Alle bzw. Klasse): `{"nurErlaubte": false, "erlaubt": ["anton.app"], "gesperrt": ["tiktok.com"]}`.
- **Verlauf** bleibt nur auf dem Board.
- **Downloads** öffnen oder in die Nextcloud der Klasse legen; **Bild speichern** vom sichtbaren Ausschnitt.
- **Tafel-Zoom** A+ (100/125/150 %), **Aufs Handy** (QR-Code der Seite).
- **Alles abmelden** – von Hand oder automatisch nach 10/20 min Ruhe: Cookies, Logins, Verlauf weg.
- Nextcloud-Zugang und Klasse kommen automatisch aus **DammTable** (gleicher Signaturschlüssel nötig).

## Bauen

Braucht JDK 21. `./gradlew assembleDebug` – eine APK je Prozessor-Art (Gecko ist groß).
Release: Push auf `main` baut und veröffentlicht `DammBrowser-<abi>.apk`. Version = Datum (`26.12.18`).

Lizenz: GPL v3. GeckoView: MPL 2.0.
