"""Decorates the tree by touch on a 1080x2400 phone emulator and keeps screenshots.

python tools/play.py <debug apk> <re-signed release apk> <output folder>
The debug build writes what happens to the tree to the log (tag "teuri": "box x0 y0 x1 y1" (where the tree's picture is on the screen), "pick 3",
"hang 3 512 640 7" (kind, place in thousandths of the picture, how many hang now), "miss 20 100", "full", "move 512 640 7", "drop 6", "swing 4",
"undo 5", "clear", "lit 1"); the script presses places of the picture and compares what the log, the screen and the save say. The release build says
nothing to the log: there only the screen is read.
"""
import queue, re, subprocess, sys, threading, time
from pathlib import Path

DEBUG, RELEASE, OUT = sys.argv[1], sys.argv[2], Path(sys.argv[3])
PKG = "com.jeiel85.teuri.debug"
OUT.mkdir(parents=True, exist_ok=True)
HAPPENED = ("pick", "hang", "miss", "full", "move", "drop", "swing", "undo", "clear", "lit")
NAMES = ["빨간 방울", "금빛 방울", "파란 방울", "종", "지팡이 사탕", "별", "생강 과자", "양말", "눈송이", "리본"]
HINT, RULES = "아래에서 장식을 고르고", "아래에서 장식을 고르고 나무를 누르면 그 자리에"

def adb(*a, raw=False, wait=240):
    # A command the emulator never answers is named at once, instead of holding the whole run until its time is up.
    try: r = subprocess.run(["adb", *a], capture_output=True, check=True, timeout=wait).stdout
    except subprocess.TimeoutExpired: print(f"FAILED adb {' '.join(a)[:90]} gave no answer in {wait} s", flush=True); raise
    return r if raw else r.decode("utf-8", "replace")
def sh(c): return adb("shell", c)
def shot(name): (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True)); print("shot", name, flush=True)
def save(): return sh(f"run-as {PKG} cat shared_prefs/play.xml 2>/dev/null || true") if PKG.endswith(".debug") else ""

class Log:
    """What the debug build says as it happens, each word with the moment it arrived here."""
    def __init__(self):
        subprocess.run(["adb", "logcat", "-c"], check=False, timeout=60)
        self.p = subprocess.Popen(["adb", "logcat", "-v", "raw", "-s", "teuri:D"], stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
        self.q = queue.Queue(); self.all = []; self.box = None
        threading.Thread(target=self.read, daemon=True).start()
    def read(self):
        for line in self.p.stdout: self.q.put((time.time(), line.decode("utf-8", "replace").split()))
    def take(self, wait=0.0):
        """Takes in what was said since the last call; waits up to `wait` seconds for the first of it."""
        got = []
        try:
            got.append(self.q.get(timeout=wait) if wait > 0 else self.q.get_nowait())
            while True: got.append(self.q.get_nowait())
        except queue.Empty: pass
        for t, w in got:
            if not w: continue
            if w[0] == "box" and len(w) == 5: self.box = tuple(int(v) for v in w[1:])
            elif w[0] in HAPPENED: self.all.append((t, w))
    def said(self, word, since=0.0, until=None): self.take(); return [w for t, w in self.all if w[0] == word and t >= since and (until is None or t < until)]
    def wait(self, word, seconds, since):
        """The first time `word` is said after the moment `since`, waited for up to some seconds from now; None if it is not said."""
        end = time.time() + seconds
        while True:
            x = self.said(word, since)
            if x or time.time() >= end: return x[0] if x else None
            self.take(.3)

def screen(tries=4):
    xml = sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml 2>/dev/null; rm -f /data/local/tmp/u.xml")
    # Another app of the emulator that hangs puts its dialog over the room: it is told to wait. A screen that could not be read is read again.
    m = re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if m and tries: x0, y0, x1, y1 = map(int, m.groups()); sh(f"input tap {(x0 + x1) // 2} {(y0 + y1) // 2}"); time.sleep(1); return screen(tries - 1)
    if "<node" not in xml and tries: time.sleep(.3); return screen(tries - 1)
    return xml
def tap(p, rest=.15): sh(f"input tap {int(p[0])} {int(p[1])}"); time.sleep(rest)
def check(ok, what, seconds=8):
    """ok may be a function: it is then asked again for a few seconds."""
    if callable(ok):
        end = time.time() + seconds; good = ok()
        while not good and time.time() < end: time.sleep(.4); good = ok()
        ok = good
    print("ok" if ok else "FAILED", what, flush=True)
    if not ok:
        shot("failed"); xml = screen(); (OUT / "failed.xml").write_text(xml, "utf-8")
        print("on the screen:", says(xml)[:30], "| saved:", saved(), "| the log's last words:", [" ".join(w) for t, w in log.all[-25:]], flush=True)
        raise SystemExit(what)
def nodes(xml):
    out = []
    for n in re.findall(r"<node [^>]*>", xml):
        words = re.search(r'content-desc="([^"]+)"', n) or re.search(r'text="([^"]+)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if words and b: out.append((words[1], tuple(int(v) for v in b.groups())))
    return out
def says(xml=None): return [w for w, b in nodes(xml or screen())]
def middle(b): return ((b[0] + b[2]) / 2, (b[1] + b[3]) / 2)
def find(words, xml=None, starts=False):
    b = next((b for w, b in nodes(xml or screen()) if (w.startswith(words) if starts else w == words)), None)
    return middle(b) if b else None
def named(words, xml=None, starts=False): return find(words, xml, starts) is not None
def room(xml=None):
    """The room as the screen tells it: how many ornaments hang, whether the lights are on, and which panel is up. None while it cannot be read."""
    xml = xml or screen(); g = {"xml": xml, "count": None, "lit": None, "panel": None}
    for w in says(xml):
        if x := re.fullmatch(r"트리, 장식 (\d+)개", w): g["count"] = int(x[1])
        elif w in ("전구 켜기", "전구 끄기"): g["lit"] = w == "전구 끄기"
        elif w == "모두 뗄까요?": g["panel"] = "clear"
        elif w.startswith(RULES): g["panel"] = "rules"
    return g if g["count"] is not None else None
def saved():
    """What is written down (the debug build only): the lights, and every ornament as (kind, x, y)."""
    b = re.search(r'name="tree">1;([01])((?:;\d+,\d+,\d+)*)<', save())
    return (int(b[1]), [tuple(int(v) for v in part.split(",")) for part in b[2].split(";") if part]) if b else None
def start(fresh=False):
    """Opens the game, `fresh` with nothing written down at all (the debug build only). Gives the room as it came up."""
    sh("input keyevent 3"); time.sleep(.6); sh(f"am force-stop {PKG}")
    if fresh: subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'rm -f shared_prefs/play.xml'"], check=True)
    sh(f"am start -W -n {PKG}/com.jeiel85.teuri.ui.MainActivity"); began = time.time(); g = room()
    while not g:
        if time.time() - began > 40: check(False, "the room came up")
        time.sleep(1); g = room()
    return g
def px(x, y):
    """A place of the tree's picture, in thousandths, as a place on the screen."""
    b = log.box; return (b[0] + x * (b[2] - b[0]) / 1000, b[1] + y * (b[3] - b[1]) / 1000)
def press(x, y, word):
    """Presses a place of the picture; gives the first thing of a kind the log says after it."""
    t = time.time(); tap(px(x, y)); return log.wait(word, 5, t)
def drag(a, b, word):
    t = time.time(); (x0, y0), (x1, y1) = px(*a), px(*b); sh(f"input swipe {int(x0)} {int(y0)} {int(x1)} {int(y1)} 700"); return log.wait(word, 5, t)
def near(w, i, x, y, by=10): return w is not None and abs(int(w[i]) - x) <= by and abs(int(w[i + 1]) - y) <= by
def pick(k): t = time.time(); tap(find(NAMES[k])); w = log.wait("pick", 4, t); check(w is not None and w[1] == str(k), f"{NAMES[k]} is picked: {w}")
def last(words, xml): return [middle(b) for w, b in nodes(xml) if w == words][-1]

adb("install", "-r", DEBUG); log = Log(); WIDE, HIGH = (int(v) for v in re.search(r"(\d+)x(\d+)", sh("wm size")).groups())
g = start(fresh=True); shot("1-bare"); log.take()
check(g["count"] == 0 and g["lit"] is False and g["panel"] is None and named(HINT, g["xml"], starts=True) and all(named(n, g["xml"]) for n in NAMES), "a bare tree, its lights off, the ten ornaments in the tray")
check(log.box is not None and saved() is None, f"the tree's picture is told where it is ({log.box}), and nothing is written down yet")

# A press where there is tree hangs the ornament picked (the red ball at first); a press beside the tree hangs nothing.
w = press(500, 500, "hang"); check(near(w, 2, 500, 500) and w[1] == "0" and w[4] == "1", f"a red ball hangs where the tree was pressed: {w}"); ball = (int(w[2]), int(w[3]))
check(lambda: (room() or {}).get("count") == 1 and saved() == (0, [(0, *ball)]), "the screen counts it and it is written down")
t = time.time(); w = press(60, 150, "miss"); check(w is not None and not log.said("hang", t) and room()["count"] == 1, f"beside the tree nothing hangs: {w}")
pick(3); w = press(400, 640, "hang"); check(near(w, 2, 400, 640) and w[1] == "3" and w[4] == "2", f"a bell hangs: {w}"); bell = (int(w[2]), int(w[3]))
# A star hung near the tip goes onto the tip.
pick(5); w = press(560, 70, "hang"); check(w is not None and w[1] == "5" and w[4] == "3" and int(w[3]) < 30 and not near(w, 2, 560, 70, 5), f"a star pressed beside the tip goes onto it: {w}"); tip = (int(w[2]), int(w[3]))
shot("2-three")
# Pressed without moving, an ornament only swings; dragged, it hangs where it is let go; dragged off the tree, it comes off.
w = press(*bell, "swing"); check(lambda: w is not None and room()["count"] == 3 and len(saved()[1]) == 3, f"a press on the bell sets it swinging and hangs nothing: {w}")
w = drag(bell, (600, 720), "move"); check(near(w, 1, 600, 720, 14) and w[3] == "3", f"the bell is dragged elsewhere: {w}"); there = (int(w[1]), int(w[2]))
check(lambda: saved() == (0, [(0, *ball), (5, *tip), (3, *there)]), f"it is written down there, in front of the others")
w = drag(there, (40, 300), "drop"); check(w is not None and w[1] == "2", f"dragged off the tree it comes off: {w}"); check(lambda: (room() or {}).get("count") == 2 and saved() == (0, [(0, *ball), (5, *tip)]), "two are left")
# Steps back: the bell is on again where it was dragged to, then where it was hung.
# (The log is written before the save is: the save is asked for again for a moment.)
UNDO = find("되돌리기"); t = time.time(); tap(UNDO); check(log.wait("undo", 4, t) is not None, "a step back is taken"); check(lambda: saved() == (0, [(0, *ball), (5, *tip), (3, *there)]), "it puts the bell on again")
t = time.time(); tap(UNDO); check(log.wait("undo", 4, t) is not None, "another step back"); check(lambda: saved() == (0, [(0, *ball), (3, *bell), (5, *tip)]), "it puts the bell back where it was hung")
# Opened again, the tree is as it was left.
was = saved(); g = start(); check(g["count"] == 3 and saved() == was, "opened again, the tree is as it was left")
# The lights.
t = time.time(); tap(find("전구 켜기")); check(log.wait("lit", 4, t) == ["lit", "1"], "the lights go on"); time.sleep(1.2); shot("3-lit"); g = room()
check(lambda: g is not None and g["lit"] is True and g["count"] == 3 and saved()[0] == 1, "the screen can still be read with the lights on, and they are written down")
t = time.time(); tap(find("전구 끄기")); check(log.wait("lit", 4, t) == ["lit", "0"], "and off"); check(lambda: saved()[0] == 0, "which is written down too")
# Everything off, after asking; a step back puts it all on again.
CLEAR = find("모두 떼기"); tap(CLEAR); check(lambda: (room() or {}).get("panel") == "clear", "taking everything off asks first"); shot("4-asks")
sh("input keyevent 4"); check(lambda: (lambda r: r is not None and r["panel"] is None and r["count"] == 3)(room()), "back says no")
tap(CLEAR); check(lambda: (room() or {}).get("panel") == "clear", "asked again"); t = time.time(); tap(last("모두 떼기", screen()))
check(log.wait("clear", 4, t) is not None, "yes takes everything off"); check(lambda: (lambda r: r is not None and r["panel"] is None and r["count"] == 0)(room()) and saved() == (0, []), "the tree is bare")
t = time.time(); tap(UNDO); check(log.wait("undo", 4, t) is not None, "a step back after that"); check(lambda: saved() == was, "it puts everything on again")
# The rules and the sound.
tap(find("놀이 방법")); check(lambda: (room() or {}).get("panel") == "rules", "the rules open"); shot("5-rules"); sh("input keyevent 4"); check(lambda: (room() or {}).get("panel") is None, "back closes them")
tap(find("소리 끄기")); check(lambda: named("소리 켜기"), "the sound can be turned off"); g = start(); check(named("소리 켜기", g["xml"]), "and stays off"); tap(find("소리 켜기")); check(lambda: named("소리 끄기"), "and on again")

# Other shapes of screen: opened anew in each, every ornament of the tray is whole on the screen and large enough, and a press on the tree still hangs
# (each at a bare place of its own: one where something hangs would take hold of that instead).
def whole(what, dp, wide, high, x, y):
    g = start(); log.take(); cells = [b for w, b in nodes(g["xml"]) if w in NAMES]; small = [b for b in cells if b[2] - b[0] < 44 * dp or b[3] - b[1] < 44 * dp]; out = [b for b in cells if b[0] < 0 or b[1] < 0 or b[2] > wide or b[3] > high]
    n = g["count"]; w = press(x, y, "hang"); shot(what.replace(" ", "-"))
    check(len(cells) == 10 and not small and not out and w is not None and int(w[4]) == n + 1, f"{what}: ten ornaments in the tray, none too small {small[:2]} or off the screen {out[:2]}, and a press hangs one ({w})")
sh("wm size 720x1280; wm density 320"); time.sleep(2); whole("a small phone", 2.0, 720, 1280, 620, 560)
sh("wm size reset; wm density reset; settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(3); whole("on its side", 2.625, HIGH, WIDE, 380, 560)
sh("settings put system user_rotation 0"); time.sleep(3); sh("settings put system font_scale 1.3"); time.sleep(2); whole("large letters", 2.625, WIDE, HIGH, 500, 380)
sh("settings put system font_scale 1.0"); time.sleep(1); start(); log.take(); BOX = log.box

# The release build says nothing to the log: the tree's picture is where the debug build had it, and the screen counts what hangs.
adb("uninstall", PKG); adb("install", "-r", RELEASE); PKG = "com.jeiel85.teuri"
g = start(); check(g["count"] == 0 and named(HINT, g["xml"], starts=True), "the release build opens on a bare tree")
log.box = BOX; tap(px(500, 500)); tap(find(NAMES[9], g["xml"])); tap(px(430, 650)); check(lambda: (room() or {}).get("count") == 2, "the release build hangs what is pressed onto the tree"); shot("9-release")
g = start(); check(g["count"] == 2, "and keeps it")
# (Only this app's crashes: another app of the emulator may well have crashed meanwhile.)
crashes = adb("logcat", "-b", "crash", "-d"); bad = [l for l in crashes.splitlines() if "com.jeiel85.teuri" in l]
check(not bad, f"nothing crashed: {bad[:3]}")
print("all good", flush=True)
