#!/usr/bin/env python3
"""Misst DammBrowser FF: python3 scripts/tempo.py alt.apk neu.apk – abwechselnd im selben Emulator, Mittelwert (Median)."""
import http.server, os, re, statistics, subprocess, sys, threading, time, urllib.parse

APP = "de.oejendorferdamm.dammbrowser"
DA = {}
KOPF = "<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width'><body>"
ENDE = "<script>addEventListener('load',()=>setTimeout(()=>fetch('/da?'+location.pathname+location.search),0))</script>"
SCHWER = KOPF + "<div id=a></div>" + "".join(f"<iframe src='http://{h}:8765/rahmen?{i}' width=300 height=120></iframe>" for i, h in enumerate(["localhost", "127.0.0.1"] * 3)) + """
<script>let h='';for(let i=0;i<4000;i++)h+='<div style="display:inline-block;margin:4px;padding:8px;border-radius:9px;box-shadow:0 1px 4px #0005"><b>Karte '+i+'</b><p>Text</p></div>';
a.innerHTML=h;let s=0;for(let i=0;i<2e7;i++)s=(s*31+i)%1000003;document.title=s</script>""" + ENDE
# Echte Werbe- und Zählskripte, dazu zwei harmlose zum Vergleich
WERBUNG = ["https://securepubads.g.doubleclick.net/tag/js/gpt.js", "https://www.google-analytics.com/analytics.js", "https://connect.facebook.net/en_US/fbevents.js", "https://static.criteo.net/js/ld/ld.js", "https://sb.scorecardresearch.com/beacon.js"]
HARMLOS = ["https://code.jquery.com/jquery-3.7.1.min.js", "https://cdn.jsdelivr.net/npm/vue@3/dist/vue.global.prod.js"]
SEITEN = {"/werbung": KOPF + "<script>" + f"for(const u of {WERBUNG + HARMLOS})" + "{const s=document.createElement('script');s.src=u;s.onload=()=>fetch('/da?ja '+u);s.onerror=()=>fetch('/da?nein '+u);document.body.append(s)}</script>",
    "/leicht": KOPF + "<h1>Leicht</h1>" + ENDE, "/schwer": SCHWER, "/rahmen": KOPF + "<script>let s=0;for(let i=0;i<3e6;i++)s+=i%7</script>Rahmen",
    "/dauer": KOPF + "<canvas id=c width=900 height=600></canvas><script>const x=c.getContext('2d');function f(t){for(let i=0;i<400;i++){x.fillStyle='hsl('+(t/9+i)%360+',80%,60%)';x.fillRect(Math.random()*900,Math.random()*600,40,40)}requestAnimationFrame(f)}f(0);setInterval(()=>{let s=0;for(let i=0;i<1e6;i++)s+=i%7},50)</script>" + ENDE}

class Server(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, *a): pass
    def do_GET(self):
        p, _, q = self.path.partition("?")
        if p == "/da": DA[urllib.parse.unquote(q)] = time.time()
        b = SEITEN.get(p, "ok").encode()
        try:
            self.send_response(200); self.send_header("Content-Type", "text/html; charset=utf-8"); self.send_header("Content-Length", str(len(b)))
            self.send_header("Cache-Control", "no-store"); self.end_headers(); self.wfile.write(b)
        except OSError: pass

def sh(*a):
    try: return subprocess.run(["adb", "shell", *a], capture_output=True, text=True, timeout=60).stdout
    except subprocess.TimeoutExpired: return ""
nr = 0
def lade(seite):
    """Sekunden vom Öffnen bis „Seite fertig geladen“"""
    global nr
    nr += 1; k = f"{seite}?{nr}"; t = time.time()
    sh("am", "start", "-a", "android.intent.action.VIEW", "-d", "http://localhost:8765" + k, "-n", APP + "/.MainActivity")
    while time.time() < t + 60:
        if k in DA: return DA[k] - t
        time.sleep(0.01)
    print("   nicht geladen:", k); return 60.0
def pids(): return [z.split()[1] for z in sh("ps", "-A").splitlines() if APP in z]
def rechenzeit():
    s = 0
    for p in pids():
        t = sh("cat", f"/proc/{p}/stat").rpartition(")")[2].split()
        if len(t) > 13: s += int(t[11]) + int(t[12])
    return s / 100
def speicher():
    t = sh("dumpsys", "meminfo").partition("Total PSS by process")[2].split("Total PSS by OOM")[0]   # Android 14 listet davor noch RSS
    return sum(int(k.replace(",", "")) for k in re.findall(r"([\d,]+)K: " + re.escape(APP), t)) / 1024
def stopp(): sh("am", "force-stop", APP); time.sleep(1.5)

WERTE = {}
def merke(name, v, wert): WERTE.setdefault(name, {}).setdefault(v, []).append(wert)
def messe(v, apk):
    subprocess.run(["adb", "uninstall", APP], capture_output=True)
    subprocess.run(["adb", "install", apk], check=True, capture_output=True)
    lade("/leicht"); time.sleep(8); stopp()   # erster Start legt das Profil an
    for _ in range(3): merke("Kaltstart bis Seite fertig (s)", v, lade("/leicht")); time.sleep(1); stopp()
    sh("am", "start", "-W", "-n", APP + "/.MainActivity"); time.sleep(7)
    merke("Erste Seite von der Startseite (s)", v, lade("/leicht"))
    for _ in range(3): merke("Schwere Seite (s)", v, lade("/schwer")); time.sleep(1)
    time.sleep(3); merke("Arbeitsspeicher (MB)", v, speicher()); merke("Prozesse", v, len(pids()))
    lade("/dauer"); time.sleep(2); sh("input", "keyevent", "KEYCODE_HOME"); time.sleep(4)
    a = rechenzeit(); time.sleep(8); merke("Rechenzeit in 8 s, andere App davor (s)", v, rechenzeit() - a); stopp()

ECHT = ["https://www.kicker.de/", "https://www.chefkoch.de/"]
def listen(): return sh("find", f"/data/data/{APP}", "-name", "ads-track-digest256*").strip()
def netz():
    uid = re.search(r"uid:(\d+)", sh("pm", "list", "packages", "-U", APP))[1]
    sh("dumpsys", "netstats", "--poll"); t = sh("dumpsys", "netstats", "detail")
    return sum(int(y) for x in re.findall(rf"uid={uid} set=\w+ tag=0x0.*?(?=ident=|uid=|$)", t, re.S) for y in re.findall(r"(?:rb|rxBytes)=(\d+)", x)) / 1e6
def echt(v, apk):
    """Echte Seiten mit Werbung: Aufwand in den ersten 15 s. Die Sperrlisten holt die Engine kurz nach dem ersten Start."""
    subprocess.run(["adb", "uninstall", APP], capture_output=True); subprocess.run(["adb", "install", apk], check=True, capture_output=True)
    lade("/leicht"); t = time.time()
    while not listen() and time.time() < t + 90: time.sleep(3)
    time.sleep(5); stopp()
    for k in [k for k in DA if " " in k]: del DA[k]
    lade("/leicht"); sh("am", "start", "-a", "android.intent.action.VIEW", "-d", "http://localhost:8765/werbung", "-n", APP + "/.MainActivity"); time.sleep(10)
    print(v, "geladen:", sorted(k[3:].split("/")[2] for k in DA if k.startswith("ja ")), "nicht geladen:", sorted(k[5:].split("/")[2] for k in DA if k.startswith("nein ")), flush=True); stopp()
    for u in ECHT * 3:
        lade("/leicht"); time.sleep(4); a, n = rechenzeit(), netz()
        sh("am", "start", "-a", "android.intent.action.VIEW", "-d", u, "-n", APP + "/.MainActivity"); time.sleep(15)
        name = u.split("/")[2]; merke(f"{name}: Rechenzeit (s)", v, rechenzeit() - a); merke(f"{name}: geladen (MB)", v, netz() - n); merke(f"{name}: Speicher (MB)", v, speicher())
        os.makedirs("bilder", exist_ok=True)
        with open(f"bilder/{name}-{v}.png", "wb") as f: f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)
        stopp()

threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 8765), Server).serve_forever, daemon=True).start()
subprocess.run(["adb", "root"], capture_output=True); time.sleep(3); subprocess.run(["adb", "wait-for-device"]); subprocess.run(["adb", "reverse", "tcp:8765", "tcp:8765"], check=True)
for _ in range(2):
    for v, apk in (("alt", sys.argv[1]), ("neu", sys.argv[2])): messe(v, apk)
for v, apk in (("alt", sys.argv[1]), ("neu", sys.argv[2])): echt(v, apk)
print(f"{'':44}{'alt':>9}{'neu':>9}")
for name, w in WERTE.items():
    a, n = statistics.median(w["alt"]), statistics.median(w["neu"])
    print(f"{name:44}{a:9.2f}{n:9.2f}  {(n / a - 1) * 100 if a else 0:+.0f} %   {[round(x, 2) for x in w['alt']]} {[round(x, 2) for x in w['neu']]}", flush=True)
lade("/leicht"); time.sleep(25)
print("Vorgaben gelesen:", "Adding debug configuration" in sh("logcat", "-d", "-s", "GeckoRuntime"))
print("Sperrlisten:", sorted({z.split("/")[-1].split(".")[0] for z in sh("find", f"/data/data/{APP}", "-name", "*track*digest256*").split()}))
