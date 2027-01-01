package de.oejendorferdamm.dammbrowser.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import de.oejendorferdamm.dammbrowser.engine.Variante
import de.oejendorferdamm.dammbrowser.kern.Abgleich
import de.oejendorferdamm.dammbrowser.kern.Adresse
import de.oejendorferdamm.dammbrowser.kern.Download
import de.oejendorferdamm.dammbrowser.kern.Favorit
import de.oejendorferdamm.dammbrowser.kern.Suche
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Was die Oberfläche auslösen kann – setzt die MainActivity um */
interface Steuerung {
    fun eingabe(text: String)
    fun oeffne(url: String)
    fun zurueck(); fun vor(); fun neuLaden(); fun start(); fun zoom()
    fun istFavorit(url: String): Boolean
    fun darfZeigen(url: String): Boolean
    fun favoritUmschalten()
    fun favoritEntfernen(f: Favorit)
    fun verlaufLeeren()
    fun abmelden()
    fun bildSpeichern()
    fun downloadOeffnen(d: Download); fun downloadHochladen(d: Download); fun downloadLoeschen(d: Download)
    fun vollbildAus()
    fun suche(): Suche; fun sucheSetzen(x: Suche)
    fun ruhe(): Int; fun ruheSetzen(min: Int)
    fun nurErlaubte(): Boolean; fun nurErlaubteSetzen(an: Boolean); fun schuleSperrt(): Boolean
    fun dialog(d: Dialog?)
}

private val Rund = RoundedCornerShape(16.dp)

@Composable
fun Oberflaeche(z: Zustand, st: Steuerung) {
    BackHandler(enabled = z.vollbild || z.dialog != null || z.reiter != null || z.menue || !z.aufStart) {
        when {
            z.vollbild -> st.vollbildAus()
            z.dialog != null -> z.dialog = null
            z.reiter != null -> z.reiter = null
            z.menue -> z.menue = false
            else -> st.zurueck()
        }
    }
    Column(Modifier.fillMaxSize().background(Farben.Grund)) {
        if (!z.vollbild) Leiste(z, st)
        if (!z.vollbild) Fortschritt(z)
        Box(Modifier.fillMaxWidth().weight(1f)) {
            // Die Engine bleibt immer eingehängt (Sitzung läuft weiter); die Startseite liegt darüber
            z.ansicht?.let { Eingebettet(it) }
            z.vollbildAnsicht?.let { Eingebettet(it) }
            if (z.aufStart) Startseite(z, st)
            if (z.reiter != null) Bibliothek(z, st)
            if (z.menue) Menue(z, st)
            when (z.dialog) {
                Dialog.QR -> QrDialog(z, st)
                Dialog.EINSTELLUNGEN -> Einstellungen(z, st)
                Dialog.ABMELDEN -> Abmelden(st)
                null -> {}
            }
            Meldung(z)
        }
    }
}

@Composable
private fun Eingebettet(v: android.view.View) = key(v) {
    AndroidView(factory = { (v.parent as? android.view.ViewGroup)?.removeView(v); v }, modifier = Modifier.fillMaxSize().clipToBounds())   // ohne clip malt die WebView über die Leiste
}

/** Eigener Baustein, damit nicht bei jedem Prozent die ganze Oberfläche neu aufgebaut wird */
@Composable
private fun Fortschritt(z: Zustand) {
    Box(Modifier.fillMaxWidth().height(3.dp)) {
        if (!z.aufStart && z.fortschritt in 0..99)
            LinearProgressIndicator(progress = { z.fortschritt / 100f }, modifier = Modifier.fillMaxSize(), color = Farben.Rot, trackColor = Color.Transparent)
    }
}

// ---------------------------------------------------------------- Leiste

@Composable
private fun Leiste(z: Zustand, st: Steuerung) {
    val fokus = LocalFocusManager.current
    var text by remember { mutableStateOf("") }
    var bearbeitet by remember { mutableStateOf(false) }
    // bearbeitet: nach abgebrochener Eingabe wieder die echte Adresse zeigen
    LaunchedEffect(z.adresse, z.aufStart, bearbeitet) { if (!bearbeitet) text = if (z.aufStart) "" else Adresse.kurz(z.adresse) }
    Row(Modifier.fillMaxWidth().background(Farben.Karte).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Knopf("←", "Zurück", aktiv = !z.aufStart) { st.zurueck() }
        Knopf("→", "Vorwärts", aktiv = z.kannVor && !z.aufStart) { st.vor() }
        Knopf("↻", "Neu laden", aktiv = !z.aufStart) { st.neuLaden() }
        Knopf("⌂", "Startseite") { st.start() }
        Row(Modifier.weight(1f).height(48.dp).clip(CircleShape).background(Farben.Grund).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(if (!z.aufStart && z.adresse.startsWith("https")) "🔒" else "🔍", fontSize = 16.sp, color = Farben.Gruen)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (text.isEmpty()) Text("Suchen mit ${st.suche().titel} oder Adresse eingeben", color = Farben.Text2, fontSize = 18.sp, maxLines = 1)
                BasicTextField(
                    value = text, onValueChange = { text = it; bearbeitet = true }, singleLine = true,
                    textStyle = TextStyle(fontSize = 18.sp, color = Farben.Text),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { bearbeitet = false; st.eingabe(text); fokus.clearFocus() }),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { if (!it.isFocused) bearbeitet = false })
            }
        }
        val fav = !z.aufStart && st.istFavorit(z.adresse)
        Knopf(if (fav) "★" else "☆", "Favorit", farbe = if (fav) Farben.Rot else Farben.Text) { st.favoritUmschalten() }
        Knopf(listOf("A+", "A++", "A")[z.zoomStufe], "Tafel-Zoom") { st.zoom() }
        Box {
            Knopf("⇩", "Downloads") { z.reiter = Reiter.DOWNLOADS; z.neuerDownload = false }
            if (z.neuerDownload) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(9.dp).clip(CircleShape).background(Farben.Rot))
        }
        Knopf("⋯", "Menü") { z.menue = !z.menue }
    }
}

@Composable
private fun Knopf(zeichen: String, name: String, aktiv: Boolean = true, farbe: Color = Farben.Text, beiKlick: () -> Unit) {
    Box(Modifier.size(52.dp).clip(CircleShape).clickable(enabled = aktiv, onClickLabel = name, onClick = beiKlick), contentAlignment = Alignment.Center) {
        Text(zeichen, fontSize = 24.sp, color = if (aktiv) farbe else farbe.copy(alpha = 0.3f), fontWeight = FontWeight.Bold)
    }
}

// ---------------------------------------------------------------- Startseite

@Composable
private fun Startseite(z: Zustand, st: Steuerung) {
    var jetzt by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { jetzt = Date(); delay(10_000) } }
    var suche by remember { mutableStateOf("") }
    val kacheln = z.favSchule + z.favHaus
    Column(Modifier.fillMaxSize().background(Farben.Grund).schluckt()
        .verticalScroll(rememberScrollState()).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(SimpleDateFormat("HH:mm", Locale.GERMANY).format(jetzt), fontSize = 72.sp, fontWeight = FontWeight.Bold, color = Farben.Text)
            Text(SimpleDateFormat("EEEE, d. MMMM", Locale.GERMANY).format(jetzt), fontSize = 20.sp, color = Farben.Text2)
        }
        Row(Modifier.widthIn(max = 760.dp).fillMaxWidth().shadow(4.dp, CircleShape).clip(CircleShape).background(Farben.Karte).padding(horizontal = 26.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("🔍", fontSize = 20.sp); Spacer(Modifier.width(14.dp))
            Box(Modifier.weight(1f)) {
                if (suche.isEmpty()) Text("Suchen mit ${st.suche().titel} oder Adresse eingeben", fontSize = 20.sp, color = Farben.Text2)
                BasicTextField(suche, { suche = it }, singleLine = true, textStyle = TextStyle(fontSize = 20.sp, color = Farben.Text),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { st.eingabe(suche); suche = "" }), modifier = Modifier.fillMaxWidth())
            }
        }
        Column(Modifier.widthIn(max = 1000.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            kacheln.chunked(6).forEach { reihe ->
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) { reihe.forEach { Kachel(it) { st.oeffne(it.url) } } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (z.abgleichText.isNotEmpty()) Hinweis(z.abgleichText)
            if (st.ruhe() > 0) Hinweis("↻ Setzt sich nach ${st.ruhe()} min Ruhe zurück")
            Hinweis("☆ auf einer Seite = Kachel für das ganze Haus")
        }
    }
}

@Composable
private fun Kachel(f: Favorit, beiKlick: () -> Unit) {
    Column(Modifier.width(140.dp).clip(Rund).clickable(onClick = beiKlick).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).shadow(3.dp, Rund).clip(Rund).background(Farben.kachel(f.url)), contentAlignment = Alignment.Center) {
            Text(f.name.take(1).uppercase(), fontSize = 38.sp, color = Color.White, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Text(f.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Farben.Text, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Hinweis(text: String) =
    Text(text, fontSize = 14.sp, color = Farben.Text2, modifier = Modifier.clip(CircleShape).background(Farben.Karte.copy(alpha = 0.8f)).padding(horizontal = 14.dp, vertical = 6.dp))

// ---------------------------------------------------------------- Bibliothek (Favoriten, Verlauf, Downloads)

@Composable
private fun BoxScope.Bibliothek(z: Zustand, st: Steuerung) {
    Abdunkeln { z.reiter = null }
    val uhr = remember { DateFormat.getTimeInstance(DateFormat.SHORT, Locale.GERMANY) }
    val fokus = LocalFocusManager.current
    var haus by remember { mutableStateOf(false) }
    var suche by remember { mutableStateOf("") }
    var klasse by remember { mutableStateOf("") }
    val klassen = remember(z.hausVerlauf) { z.hausVerlauf.map { it.klasse }.filter { it.isNotBlank() }.distinct().sorted() }
    val nachTagen = remember(z.verlauf.toList(), z.hausVerlauf, haus, suche, klasse) {
        val tag = SimpleDateFormat("EEEE, d. MMMM", Locale.GERMANY)
        // Gesperrtes zeigt der Haus-Verlauf nicht – sonst wäre er die Liste der verbotenen Seiten
        (if (haus) z.hausVerlauf.filter { (klasse.isEmpty() || it.klasse == klasse) && st.darfZeigen(it.url) } else z.verlauf)
            .filter { b -> suche.isBlank() || suche.trim().split(' ').all { b.titel.contains(it, true) || b.url.contains(it, true) || b.klasse.equals(it, true) } }
            .take(300).groupBy { tag.format(Date(it.zeit)) }.toList()
    }
    Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(460.dp).background(Farben.Karte).padding(vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Bibliothek", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Farben.Text, modifier = Modifier.weight(1f))
            Knopf("✕", "Schließen") { z.reiter = null }
        }
        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Reiter.FAVORITEN to "Favoriten", Reiter.VERLAUF to "Verlauf", Reiter.DOWNLOADS to "Downloads").forEach { (r, n) ->
                Marke(n, z.reiter == r) { z.reiter = r }
            }
        }
        if (z.reiter == Reiter.VERLAUF) Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth().clip(CircleShape).background(Farben.Grund).padding(horizontal = 18.dp, vertical = 12.dp)) {
                if (suche.isEmpty()) Text("Im Verlauf suchen", fontSize = 16.sp, color = Farben.Text2)
                BasicTextField(suche, { suche = it }, singleLine = true, textStyle = TextStyle(fontSize = 16.sp, color = Farben.Text),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { fokus.clearFocus() }), modifier = Modifier.fillMaxWidth())
            }
            if (z.hausVerlauf.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Marke("Dieses Board", !haus, klein = true) { haus = false }
                Marke("Ganzes Haus", haus && klasse.isEmpty(), klein = true) { haus = true; klasse = "" }
                klassen.forEach { k -> Marke(k, haus && klasse == k, klein = true) { haus = true; klasse = k } }
            }
        }
        // Lazy: bis zu 300 Verlaufseinträge, gezeichnet wird nur der sichtbare Teil
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            when (z.reiter) {
                Reiter.FAVORITEN -> {
                    item { Gruppe("Von der Schule") }
                    items(z.favSchule) { f -> Eintrag(f.name, Adresse.kurz(f.url), Farben.kachel(f.url), rechts = "🔒") { st.oeffne(f.url) } }
                    item { Gruppe(z.gruppe.ifEmpty { "Haus" } + if (z.favHaus.isEmpty()) " – noch keine (☆ auf einer Seite)" else "") }
                    items(z.favHaus) { f -> Eintrag(f.name, Adresse.kurz(f.url), Farben.kachel(f.url), rechts = "✕", rechtsKlick = { st.favoritEntfernen(f) }) { st.oeffne(f.url) } }
                }
                Reiter.VERLAUF -> {
                    nachTagen.forEach { (t, liste) ->
                        item { Gruppe(t) }
                        items(liste) { b -> Eintrag(b.titel, Adresse.kurz(b.url), null, marke = b.klasse, rechts = uhr.format(Date(b.zeit))) { st.oeffne(b.url) } }
                    }
                    item {
                        if (nachTagen.isEmpty()) Gruppe(if (suche.isBlank()) "Noch nichts besucht" else "Nichts gefunden")
                        else if (!haus) Text("Verlauf leeren", color = Farben.Rot, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { st.verlaufLeeren() }.padding(12.dp))
                    }
                    item { Gruppe(if (Abgleich.teiltVerlauf(z.gruppe)) "Besuchte Seiten sehen 30 Tage lang alle Boards von ${z.gruppe} und die Verwaltung – mit Klasse, ohne Namen" else "Der Verlauf bleibt auf diesem Board und wird beim Abmelden gelöscht") }
                }
                Reiter.DOWNLOADS -> {
                    if (z.downloads.isEmpty()) item { Gruppe("Noch keine Downloads") }
                    items(z.downloads) { d -> DownloadZeile(d, st) }
                }
                null -> {}
            }
        }
        // Beim Suchen nimmt die Tastatur schon viel Platz – der gehört dann den Treffern
        if (z.reiter != Reiter.VERLAUF || suche.isEmpty()) Text(z.abgleichText.ifEmpty { "Nextcloud: noch nicht abgeglichen" }, fontSize = 13.sp, color = Farben.Text2,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Farben.Grund).padding(10.dp))
    }
}

@Composable
private fun Marke(text: String, an: Boolean, klein: Boolean = false, beiKlick: () -> Unit) =
    Text(text, fontSize = if (klein) 14.sp else 16.sp, fontWeight = FontWeight.Bold, color = if (an) Farben.Karte else Farben.Text2, maxLines = 1,
        modifier = Modifier.clip(CircleShape).background(if (an) Farben.Text else Color.Transparent).clickable(onClick = beiKlick).padding(horizontal = if (klein) 12.dp else 16.dp, vertical = 8.dp))

@Composable
private fun Gruppe(text: String) = Text(text.uppercase(), fontSize = 12.sp, letterSpacing = 1.sp, color = Farben.Text2, modifier = Modifier.padding(start = 8.dp, top = 14.dp, bottom = 4.dp))

@Composable
private fun Eintrag(titel: String, unter: String, farbe: Color?, marke: String = "", rechts: String? = null, rechtsKlick: (() -> Unit)? = null, beiKlick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = beiKlick).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (farbe != null) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(farbe), contentAlignment = Alignment.Center) {
                Text(titel.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(titel, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Farben.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(unter, fontSize = 13.sp, color = Farben.Text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (marke.isNotEmpty()) Text(marke, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Farben.Text2,
            modifier = Modifier.padding(start = 8.dp).clip(CircleShape).background(Farben.Linie).padding(horizontal = 9.dp, vertical = 3.dp))
        if (rechts != null) Text(rechts, fontSize = 14.sp, color = Farben.Text2,
            modifier = (if (rechtsKlick != null) Modifier.clip(CircleShape).clickable(onClick = rechtsKlick) else Modifier).padding(8.dp))
    }
}

@Composable
private fun DownloadZeile(d: Download, st: Steuerung) {
    Column(Modifier.fillMaxWidth().padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Farben.Rot), contentAlignment = Alignment.Center) {
                Text(d.datei.extension.uppercase().take(4).ifEmpty { "?" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(d.datei.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Farben.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(when { d.fehler -> "fehlgeschlagen"; d.fertig -> groesse(d.bytes); else -> "lädt … " + groesse(d.bytes) }, fontSize = 13.sp,
                    color = if (d.fehler) Farben.Rot else Farben.Text2)
            }
        }
        if (d.fertig) Row(Modifier.padding(start = 50.dp, top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Klein("Öffnen") { st.downloadOeffnen(d) }
            Klein("In Nextcloud") { st.downloadHochladen(d) }
            Klein("Löschen") { st.downloadLoeschen(d) }
        }
    }
}

private fun groesse(b: Long) = if (b >= 1_000_000) String.format(Locale.GERMANY, "%.1f MB", b / 1e6) else "${(b / 1000).coerceAtLeast(1)} KB"

@Composable
private fun Klein(text: String, beiKlick: () -> Unit) =
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Farben.Text,
        modifier = Modifier.clip(CircleShape).border(1.dp, Farben.Linie, CircleShape).clickable(onClick = beiKlick).padding(horizontal = 12.dp, vertical = 6.dp))

// ---------------------------------------------------------------- Menü und Dialoge

@Composable
private fun BoxScope.Menue(z: Zustand, st: Steuerung) {
    Abdunkeln(alpha = 0f) { z.menue = false }
    Column(Modifier.align(Alignment.TopEnd).padding(12.dp).width(380.dp).shadow(12.dp, Rund).clip(Rund).background(Farben.Karte).padding(10.dp)) {
        listOf(
            listOf(Triple("▦", "Aufs Handy", { st.dialog(Dialog.QR) }), Triple("⛶", "Bild speichern", { z.menue = false; st.bildSpeichern() }), Triple("★", "Favoriten & Verlauf", { z.menue = false; z.reiter = Reiter.FAVORITEN })),
            listOf(Triple("⚙", "Einstellungen", { st.dialog(Dialog.EINSTELLUNGEN) }), Triple("⇩", "Downloads", { z.menue = false; z.reiter = Reiter.DOWNLOADS }), Triple("↻", "Alles abmelden", { st.dialog(Dialog.ABMELDEN) })),
        ).forEach { reihe ->
            Row {
                reihe.forEach { (zeichen, name, aktion) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = aktion).padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(zeichen, fontSize = 28.sp, color = if (name == "Alles abmelden") Farben.Rot else Farben.Text)
                        Text(name, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = if (name == "Alles abmelden") Farben.Rot else Farben.Text)
                    }
                }
            }
        }
    }
}

@Composable
private fun Abdunkeln(alpha: Float = 0.35f, beiKlick: () -> Unit) =
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = alpha)).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = beiKlick))

@Composable
private fun BoxScope.Fenster(st: Steuerung, titel: String, inhalt: @Composable ColumnScope.() -> Unit) {
    Abdunkeln { st.dialog(null) }
    Column(Modifier.align(Alignment.Center).widthIn(max = 720.dp).fillMaxWidth(0.9f).clip(RoundedCornerShape(24.dp)).background(Farben.Karte)
        .schluckt().verticalScroll(rememberScrollState()).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(titel, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Farben.Text)
        inhalt()
    }
}

@Composable
private fun RoterKnopf(text: String, grau: Boolean = false, beiKlick: () -> Unit) =
    Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (grau) Farben.Text else Color.White,
        modifier = Modifier.clip(CircleShape).background(if (grau) Farben.Linie else Farben.Rot).clickable(onClick = beiKlick).padding(horizontal = 26.dp, vertical = 12.dp))

@Composable
private fun BoxScope.QrDialog(z: Zustand, st: Steuerung) {
    val url = z.adresse.takeIf { !z.aufStart && it.startsWith("http") }
    Fenster(st, "Aufs Handy") {
        if (url == null) Text("Erst eine Seite öffnen, dann erscheint hier ihr QR-Code.", fontSize = 17.sp, color = Farben.Text2)
        else Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            val bild = remember(url) { qr(url) }
            Image(bild.asImageBitmap(), "QR-Code", filterQuality = FilterQuality.None, modifier = Modifier.size(260.dp).background(Color.White).padding(10.dp))
            Column(Modifier.weight(1f)) {
                Text(Adresse.kurz(url), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Farben.Text)
                Spacer(Modifier.height(8.dp))
                Text("Mit der Handy-Kamera scannen. Der Code enthält nur die Adresse, keine Anmeldung.", fontSize = 16.sp, color = Farben.Text2)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { RoterKnopf("Fertig") { st.dialog(null) } }
    }
}

private fun qr(text: String): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0)
    val b = Bitmap.createBitmap(m.width, m.height, Bitmap.Config.ARGB_8888)
    for (y in 0 until m.height) for (x in 0 until m.width) b.setPixel(x, y, if (m.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
    return b
}

@Composable
private fun BoxScope.Abmelden(st: Steuerung) {
    var rest by remember { mutableIntStateOf(5) }
    LaunchedEffect(Unit) { while (rest > 0) { delay(1000); rest-- }; st.abmelden() }
    Fenster(st, "Alles abmelden?") {
        Text("Logins, Cookies, Verlauf und offene Seiten werden auf diesem Board gelöscht. Favoriten und Downloads bleiben.", fontSize = 17.sp, color = Farben.Text2)
        Text("$rest", fontSize = 64.sp, fontWeight = FontWeight.Bold, color = Farben.Rot, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
            RoterKnopf("Abbrechen", grau = true) { st.dialog(null) }
            RoterKnopf("Jetzt abmelden") { st.abmelden() }
        }
    }
}

@Composable
private fun BoxScope.Einstellungen(z: Zustand, st: Steuerung) {
    var suche by remember { mutableStateOf(st.suche()) }
    var ruhe by remember { mutableIntStateOf(st.ruhe()) }
    var nur by remember { mutableStateOf(st.nurErlaubte()) }
    Fenster(st, "Einstellungen") {
        Zeile("Engine", Variante.warnung() ?: Variante.beschreibung()) {}
        Zeile("Suchmaschine", "fragFINN zeigt nur geprüfte Kinderseiten") {
            Wahl(Suche.entries.map { it to it.titel }, suche) { suche = it; st.sucheSetzen(it) }
        }
        Zeile("Zurücksetzen nach Ruhe", "Abmelden, Verlauf löschen, Startseite") {
            Wahl(listOf(10 to "10 min", 20 to "20 min", 0 to "Aus"), ruhe) { ruhe = it; st.ruheSetzen(it) }
        }
        Zeile("Nur erlaubte Seiten", if (st.schuleSperrt()) "Ist von der Schule eingeschaltet (regeln.json)" else "Liste „erlaubt“ aus regeln.json in der Nextcloud") {
            Switch(checked = nur || st.schuleSperrt(), onCheckedChange = { nur = it; st.nurErlaubteSetzen(it) }, enabled = !st.schuleSperrt(),
                colors = SwitchDefaults.colors(checkedTrackColor = Farben.Gruen))
        }
        Zeile("Nextcloud", "Zugang kommt automatisch aus DammTable, Ordner DammBrowser/") {
            Text(z.abgleichText.ifEmpty { "–" }, fontSize = 14.sp, color = Farben.Text2, textAlign = TextAlign.End, modifier = Modifier.widthIn(max = 260.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { RoterKnopf("Fertig") { st.dialog(null) } }
    }
}

@Composable
private fun Zeile(titel: String, erklaerung: String, rechts: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(titel, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Farben.Text)
            Text(erklaerung, fontSize = 14.sp, color = Farben.Text2)
        }
        rechts()
    }
}

@Composable
private fun <T> Wahl(moeglich: List<Pair<T, String>>, gewaehlt: T, waehle: (T) -> Unit) {
    Row(Modifier.clip(CircleShape).background(Farben.Grund).padding(4.dp)) {
        moeglich.forEach { (wert, name) ->
            val an = wert == gewaehlt
            Text(name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (an) Farben.Text else Farben.Text2,
                modifier = Modifier.clip(CircleShape).background(if (an) Farben.Karte else Color.Transparent).clickable { waehle(wert) }.padding(horizontal = 14.dp, vertical = 8.dp))
        }
    }
}

@Composable
private fun BoxScope.Meldung(z: Zustand) {
    val text = z.meldung ?: return
    LaunchedEffect(text) { delay(2800); if (z.meldung == text) z.meldung = null }
    Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Farben.Karte,
        modifier = Modifier.align(Alignment.BottomCenter).padding(28.dp).clip(CircleShape).background(Farben.Text).padding(horizontal = 24.dp, vertical = 12.dp))
}

/** Hält Tipper von dem ab, was darunter liegt – ohne wie clickable alles darin zu einem einzigen Knopf zusammenzufassen. */
private fun Modifier.schluckt() = pointerInput(Unit) { detectTapGestures { } }
