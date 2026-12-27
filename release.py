"""Publica ultimele APK-uri ca GitHub Release (nu in istoricul git) si actualizeaza pagina.
Pastreaza release-ul curent + cel mult KEEP_OLD vechi; restul sunt sterse.
Rulare dupa build: python release.py
"""
import re, json, shutil, subprocess, datetime, os, zipfile
from pathlib import Path
R = Path(__file__).parent

def newest(glob, rx):
    best = None
    for f in R.glob(glob):
        m = re.match(rx, f.name)
        if m:
            v = tuple(int(x) for x in m.group(1).split("."))
            if best is None or v > best[0]:
                best = (v, f, m.group(1))
    return best

c = newest("SmegProbe-*-full.apk", r"SmegProbe-([\d.]+)-full\.apk$")
b = newest("SmegBridge-*.apk", r"SmegBridge-([\d.]+)\.apk$")
if not c or not b:
    raise SystemExit("lipsesc APK-urile")

def public_companion():
    """Construieste Companion fara clasele doar-locale (VinLocal) si verifica APK-ul."""
    env = dict(os.environ, JAVA_HOME=str(next((R / "tools").glob("jdk-21*")).resolve()))
    gradle = next(Path.home().glob(".gradle/wrapper/dists/gradle-8.11.1-bin/*/gradle-8.11.1/bin/gradle.bat"))
    subprocess.run([str(gradle), "--offline", "-q", "-PpublicBuild", ":app:assembleDebug"],
                   cwd=R / "smeg_probe", env=env, check=True)
    apk = R / "smeg_probe/app/build/outputs/apk/debug/app-debug.apk"
    with zipfile.ZipFile(apk) as z:
        for n in z.namelist():
            if n.startswith("assets/db/"):
                raise SystemExit("OPRIT: APK-ul contine bazele de date de pe unitate (assets/db)")
            if n.endswith(".dex") and b"Lro/smegprobe/VinLocal;" in z.read(n):
                raise SystemExit("OPRIT: APK-ul public contine VinLocal")
    m = re.search(r"versionName '([\d.]+)", (R / "smeg_probe/app/build.gradle").read_text(encoding="utf-8"))
    if not m or m.group(1) != c[2]:
        raise SystemExit("OPRIT: versiunea din build.gradle difera de " + c[2])
    return apk

try:
    shutil.copyfile(public_companion(), R / "SmegProbe-latest.apk")
    with_companion = True
except SystemExit as e:
    print("Companion NU se publica:", e)
    with_companion = False
shutil.copyfile(b[1], R / "SmegBridge-latest.apk")
tag = f"apk-b{b[2]}-c{c[2]}"
assets = [str(R / "SmegBridge-latest.apk")]
if with_companion:
    assets.append(str(R / "SmegProbe-latest.apk"))
KEEP_OLD = 10

def run(*a, **kw): return subprocess.run(list(a), cwd=R, check=True, **kw)
def git(*a): run("git", *a)

if subprocess.run(["gh", "release", "view", tag], cwd=R, capture_output=True).returncode == 0:
    run("gh", "release", "upload", tag, *assets, "--clobber")
else:
    run("gh", "release", "create", tag, *assets, "--latest",
        "--title", f"Companion {c[2]} / Bridge {b[2]}", "--notes", "APK-uri debug.")

out = run("gh", "release", "list", "--limit", "100", "--json", "tagName,createdAt",
          capture_output=True, text=True).stdout
ours = sorted((r for r in json.loads(out) if r["tagName"].startswith("apk-")),
              key=lambda r: r["createdAt"], reverse=True)
for r in ours[1 + KEEP_OLD:]:
    run("gh", "release", "delete", r["tagName"], "--cleanup-tag", "--yes")

(R / "latest.json").write_text(json.dumps({
    "companion": c[2], "bridge": b[2],
    "updated": datetime.date.today().isoformat()}), encoding="utf-8")
git("add", "-f", "latest.json", "index.html")
if subprocess.run(["git", "diff", "--cached", "--quiet"], cwd=R).returncode != 0:
    git("commit", "-m", f"release: Companion {c[2]}, Bridge {b[2]}\n\nCo-Authored-By: Claude Sonnet 5.6 <noreply@anthropic.com>")
    git("push", "origin", "main")
print("publicat:", tag)
