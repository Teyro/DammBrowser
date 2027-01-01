#!/usr/bin/env python3
"""Klickt eine Variante im Emulator durch: python3 scripts/ui_pruefung.py <App-ID>
Die Seiten liefert ein kleiner Server auf diesem Rechner; sie melden über /log, was im Browser wirklich passiert."""
import http.server, json, os, re, subprocess, sys, threading, time
from xml.etree import ElementTree as ET

APP = sys.argv[1]
WEB = "http://localhost:8765"
LOG, PULSE, COOKIES = [], [], {}
SEITE = """<!doctype html><html lang=de><meta charset=utf-8><meta name=viewport content="width=device-width"><title>{t}</title>
<body style="font:30px sans-serif;margin:0">{b}<script>
function log(x){{fetch('/log?'+encodeURIComponent(x))}}
addEventListener('pageshow',()=>log('da '+location.pathname));{js}</script>"""
FLAECHE = '<div style="position:fixed;inset:0;background:#cde;display:flex;align-items:center;justify-content:center" onclick="{0}">{1}</div>'
SEITEN = {
    "/eins": ("Eins", FLAECHE.format("location='/zwei'", "Eins"), "setInterval(()=>fetch('/puls'),300)"),
    "/zwei": ("Zwei", "<h1>Zwei</h1>", "setInterval(()=>fetch('/puls'),300)"),
    "/frage": ("Frage", FLAECHE.format("log('antwort '+confirm('Wirklich?'))", "Tippen"), ""),
    "/liste": ("Liste", '<select id=s style="position:fixed;left:20%;top:50%;width:60%;height:20%;font-size:40px" onchange="log(\'wahl \'+s.value)"><option>Eins<optgroup label=Gruppe><option>Zwei<option>Drei</optgroup></select>', ""),
    "/voll": ("Voll", FLAECHE.format("document.documentElement.requestFullscreen()", "Vollbild"), "document.addEventListener('fullscreenchange',()=>log('voll '+!!document.fullscreenElement))"),
    "/keks": ("Keks", "<h1>Keks</h1>", "document.cookie='login=kim;max-age=99999';localStorage.login='kim';setInterval(()=>{document.cookie='login=kim;max-age=99999'},100)"),
    "/kekse": ("Kekse", "<h1>Kekse</h1>", "log('kekse ['+document.cookie+'] ['+(localStorage.login||'')+']')"),
}

# Nachgebaute Nextcloud: Zugang kommt aus src/pruefung (Klasse 2b, Haus 4)
DAV = "/remote.php/dav/files/pruefung/"
HAUS = "DammBrowser/Haus 4 Jahrgang 2/"
WOLKE = {
    HAUS + "favoriten.json": json.dumps([{"name": "Kinderkino", "url": WEB + "/eins"}]),
    HAUS + "regeln.json": json.dumps({"gesperrt": ["127.0.0.1"]}),
    HAUS + "Verlauf/anderes.json": json.dumps({"klasse": "2a", "besuche": [{"t": "Igelseite", "u": "https://igel.example/", "z": int(time.time() * 1000) + 3600000, "n": 3}, {"t": "Spielehoelle", "u": "http://127.0.0.1/spiel", "z": int(time.time() * 1000), "n": 1}]}),
    "DammBrowser/Haus 4 Jahrgang 1/favoriten.json": json.dumps([{"name": "NurErste", "url": WEB + "/eins"}]),
}
class Server(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, *a): pass
    def antwort(self, b, typ="text/html; charset=utf-8", **k):
        self.send_response(200); self.send_header("Content-Type", typ); self.send_header("Content-Length", str(len(b)))
        self.send_header("Cache-Control", "no-store")
        for n, w in k.items(): self.send_header(n.replace("_", "-"), w)
        self.end_headers(); self.wfile.write(b)
    def dav(self):
        from urllib.parse import unquote
        pfad = unquote(self.path)[len(DAV):].rstrip("/")
        koerper = self.rfile.read(int(self.headers.get("Content-Length") or 0))
        status, b = 405, b""
        if self.command == "GET": status, b = (200, WOLKE[pfad].encode()) if pfad in WOLKE else (404, b"")
        if self.command == "PUT": WOLKE[pfad] = koerper.decode(); status = 201
        if self.command == "DELETE": status = 204 if WOLKE.pop(pfad, None) else 404
        if self.command == "MKCOL": status = 405 if any(k.startswith(pfad + "/") for k in WOLKE) else 201
        if self.command == "PROPFIND":
            status = 207; b = "".join(f"<d:response><d:href>{DAV}{n}</d:href></d:response>" for n in [pfad + "/"] + [k for k in WOLKE if k.startswith(pfad + "/")]).encode()
        self.send_response(status); self.send_header("Content-Length", str(len(b))); self.end_headers(); self.wfile.write(b)
    do_PUT = do_DELETE = do_MKCOL = do_PROPFIND = dav
    def do_GET(self):
        from urllib.parse import unquote
        p, _, q = self.path.partition("?")
        try:
            if p.startswith(DAV): return self.dav()
            if p == "/log": LOG.append(unquote(q)); print("   Seite:", unquote(q), flush=True); return self.antwort(b"ok")
            if p == "/puls": PULSE.append(time.time()); return self.antwort(b"ok")
            if p == "/langsam":
                self.send_response(200); self.send_header("Content-Type", "application/octet-stream")
                self.send_header("Content-Disposition", 'attachment; filename="100% Blatt.bin"'); self.send_header("Content-Length", str(20 * 50000)); self.end_headers()
                for _ in range(20): self.wfile.write(b"x" * 50000); self.wfile.flush(); time.sleep(0.5)
                return
            if p in SEITEN: t, b, js = SEITEN[p]; return self.antwort(SEITE.format(t=t, b=b, js=js).encode())
            self.send_error(404)
        except (BrokenPipeError, ConnectionResetError): print("   abgebrochen:", p, flush=True)

def sh(*a, t=60):
    try: return subprocess.run(["adb", "shell", *a], capture_output=True, text=True, timeout=t).stdout
    except subprocess.TimeoutExpired: return ""
def bild(n):
    os.makedirs("ergebnis", exist_ok=True)
    with open(f"ergebnis/{n}.png", "wb") as f: f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)
def knoten():
    for _ in range(4):
        sh("rm", "-f", "/sdcard/ui.xml"); sh("uiautomator", "dump", "/sdcard/ui.xml"); x = sh("cat", "/sdcard/ui.xml")
        try: return [(n.get("text") or "", n.get("bounds")) for n in ET.fromstring(x).iter("node")]
        except ET.ParseError: time.sleep(1)
    return []
def sieht(text): return any(text.lower() in t.lower() for t, _ in knoten())
def startseite():
    k = [t for t, _ in knoten() if t]
    if any("Setzt sich nach" in t for t in k): return True
    print("   sichtbar:", k); return False
def tippe(text, exakt=False, dy=0):
    for t, b in knoten():
        if (t == text if exakt else text.lower() in t.lower()):
            x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", b)); sh("input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2 + dy)); return True
    print("   nicht gefunden:", text); return False
def schriftdienst():
    """Hält die App den Google-Schriftdienst fest? Dann beendet Android sie bei dessen Neustart mit."""
    drin, da = False, []
    for z in sh("dumpsys", "activity", "providers").splitlines():
        if "ContentProviderRecord{" in z and z.strip().startswith("*"): drin = "FontsProvider" in z
        elif drin and APP + "/" in z: da.append(z.strip())
    if da: print("   Schriftdienst:", da)
    return bool(da)
def mitte(x=.5, y=.6):
    b, h = map(int, re.findall(r"(\d+)x(\d+)", sh("wm", "size"))[-1])
    if sh("dumpsys", "window").find("mCurrentRotation=ROTATION_90") >= 0 or "mRotation=1" in sh("dumpsys", "window"): b, h = h, b
    sh("input", "tap", str(int(b * x)), str(int(h * y)))
def oeffne(p): sh("am", "start", "-a", "android.intent.action.VIEW", "-d", WEB + p, "-n", f"{APP}/de.oejendorferdamm.dammbrowser.MainActivity")
def warte(was, sek=25):
    ende = time.time() + sek
    while time.time() < ende:
        if was(): return True
        time.sleep(0.3)
    return False
def geloggt(x, sek=25): return warte(lambda: any(l.startswith(x) for l in LOG), sek)
def zurueck(): sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(1.5)

fehler = []
def pruefe(name, ok):
    print(("OK      " if ok else "FEHLER  ") + name, flush=True)
    if not ok: fehler.append(name); bild("fehler-" + re.sub(r"\W+", "-", name))

threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 8765), Server).serve_forever, daemon=True).start()
subprocess.run(["adb", "reverse", "tcp:8765", "tcp:8765"], check=True)

start = sh("am", "start", "-W", "-n", f"{APP}/de.oejendorferdamm.dammbrowser.MainActivity")
print("Startzeit:", re.findall(r"TotalTime: (\d+)", start), "ms", flush=True)
time.sleep(6); bild("1-start"); pruefe("Startseite", startseite()); pruefe("Leiste sichtbar", sieht("⌂")); pruefe("Hängt nicht am Google-Schriftdienst", not schriftdienst()); pruefe("Tastatur bleibt zu", "mInputShown=true" not in sh("dumpsys", "input_method"))

oeffne("/eins"); pruefe("Seite über http lädt", geloggt("da /eins", 60)); time.sleep(2); mitte(); pruefe("Link folgt", geloggt("da /zwei"))
time.sleep(2); bild("2-seite"); LOG.clear()
zurueck(); pruefe("Zurück zur vorigen Seite", geloggt("da /eins"))
zurueck(); pruefe("Zurück zur Startseite", startseite())
time.sleep(2); PULSE.clear(); time.sleep(3); pruefe("Seite läuft auf der Startseite nicht weiter", not PULSE)
LOG.clear(); oeffne("/zwei"); geloggt("da /zwei"); time.sleep(1); zurueck(); pruefe("Neue Seite kennt die alte nicht mehr", startseite())

oeffne("/frage"); geloggt("da /frage"); time.sleep(2); mitte(); time.sleep(2); bild("3-frage"); tippe("OK", True); pruefe("Rückfrage (confirm)", geloggt("antwort true", 8))
oeffne("/liste"); geloggt("da /liste"); time.sleep(2); mitte(); time.sleep(2); bild("4-liste"); tippe("Zwei", True) or mitte(.25, .423); pruefe("Auswahlliste", geloggt("wahl Zwei", 8))
oeffne("/voll"); geloggt("da /voll"); time.sleep(2); mitte(); pruefe("Vollbild an", geloggt("voll true", 8)); time.sleep(2); bild("5-vollbild")
pruefe("Leiste im Vollbild weg", not sieht("⌂")); LOG.clear(); zurueck(); pruefe("Vollbild aus", geloggt("voll false", 8)); pruefe("Leiste wieder da", sieht("⌂"))

oeffne("/langsam"); time.sleep(4); bild("6-download"); tippe("⌂", True); time.sleep(12)
d = sh("ls", "-l", f"/sdcard/Android/data/{APP}/files/Downloads"); print(d)
pruefe("Download läuft trotz Startseite fertig", "1000000" in d); tippe("⇩", True); time.sleep(2); bild("7-downloads"); pruefe("Download als fertig gezeigt", sieht("1,0 MB")); zurueck()

oeffne("/keks"); geloggt("da /keks"); time.sleep(3); tippe("⋯", True); time.sleep(1); bild("8-menue"); tippe("Alles abmelden"); time.sleep(1); tippe("Jetzt abmelden"); time.sleep(4)
pruefe("Nach Abmelden Startseite", startseite()); oeffne("/kekse"); pruefe("Abmelden löscht Logins", geloggt("kekse [] []"))
tippe("⋯", True); time.sleep(1); tippe("Einstellungen"); time.sleep(1); bild("9-einstellungen"); zurueck()

# Haus-Abgleich: Startseite, Favorit teilen, Sperre, gemeinsamer Verlauf
dichte = int(re.findall(r"density: (\d+)", sh("wm", "density"))[-1]) / 160
def eigener():
    for k, v in WOLKE.items():
        if k.startswith(HAUS + "Verlauf/") and "anderes" not in k: return json.loads(v)
    return {"besuche": []}
tippe("⌂", True); time.sleep(2); bild("12-haus-start")
pruefe("Startseite kommt vom Haus", sieht("Kinderkino")); pruefe("Andere Stufe im selben Haus bleibt getrennt", not sieht("NurErste"))
oeffne("/zwei?geheim=1"); geloggt("da /zwei"); time.sleep(2); tippe("☆", True)   # Favorit setzen gleicht sofort ab
pruefe("Favorit landet beim Haus", warte(lambda: "/zwei" in WOLKE[HAUS + "favoriten.json"] and "/eins" in WOLKE[HAUS + "favoriten.json"]))
pruefe("Verlauf landet beim Haus", warte(lambda: any(b["u"] == WEB + "/zwei" for b in eigener()["besuche"]) and eigener()["klasse"] == "2b"))
pruefe("Verlauf ohne Anhängsel", "geheim" not in json.dumps(eigener()))
LOG.clear(); sh("am", "start", "-a", "android.intent.action.VIEW", "-d", "http://127.0.0.1:8765/eins", "-n", f"{APP}/de.oejendorferdamm.dammbrowser.MainActivity"); time.sleep(4)
pruefe("Vom Haus gesperrte Seite bleibt zu", not LOG)
tippe("⋯", True); time.sleep(1); tippe("Favoriten & Verlauf"); time.sleep(1); tippe("Verlauf", True); time.sleep(1); bild("13-verlauf-board")
pruefe("Eigener Verlauf ohne die anderen", not sieht("Igelseite")); tippe("Ganzes Haus", True); time.sleep(1); bild("14-verlauf-haus")
pruefe("Haus-Verlauf zeigt Seite und Klasse", sieht("Igelseite") and sieht("2a")); pruefe("Gesperrtes fehlt im Haus-Verlauf", not sieht("Spielehoelle"))
tippe("Dieses Board", dy=-int(46 * dichte)); time.sleep(1); sh("input", "text", "igel"); sh("input", "keyevent", "KEYCODE_ENTER"); time.sleep(2); bild("15-verlauf-suche"); pruefe("Suche im Haus-Verlauf", sieht("Igelseite") and not sieht("localhost:8765/kekse"))
zurueck(); tippe("⌂", True); time.sleep(1)

subprocess.run(["adb", "root"]); time.sleep(3); subprocess.run(["adb", "wait-for-device"]); subprocess.run(["adb", "reverse", "tcp:8765", "tcp:8765"])
pid = sh("pidof", APP).strip(); oeffne("/zwei"); time.sleep(4)
prozesse = [z.split() for z in (sh("ps", "-A") or sh("ps")).splitlines() if re.search(r"sandboxed_process|" + re.escape(APP) + r":.*(tab|content|isolated)", z, re.I)]
print([z.split()[-1] for z in sh("ps", "-A").splitlines() if "dammbrowser" in z]); print("Seiten-Prozesse:", [p[-1] for p in prozesse]); [sh("kill", "-9", p[1]) for p in prozesse]; time.sleep(4)
pruefe("App überlebt Absturz der Seite", bool(prozesse) and pid == sh("pidof", APP).strip()); pruefe("Nach Absturz Startseite", startseite())
LOG.clear(); oeffne("/zwei"); pruefe("Nach Absturz lädt es wieder", geloggt("da /zwei"))
sh("am", "start", "-a", "android.intent.action.VIEW", "-d", "http://localhost:8799/", "-n", f"{APP}/de.oejendorferdamm.dammbrowser.MainActivity"); time.sleep(5); bild("10-nicht-erreichbar")
print("Speicher:", re.findall(r"TOTAL(?: PSS:)?\s+(\d+)", sh("dumpsys", "meminfo", APP))[:1], "KB")
sh("input", "keyevent", "KEYCODE_HOME"); time.sleep(1); sh("input", "swipe", "500", "1200", "500", "200"); time.sleep(3); bild("11-symbol")

print("\n" + (f"{len(fehler)} Fehler: " + ", ".join(fehler) if fehler else "Alles in Ordnung"))
sys.exit(1 if fehler else 0)
