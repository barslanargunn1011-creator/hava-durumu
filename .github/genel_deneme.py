"""Bütün uygulamaları emülatöre kurar, açar, rastgele dokunur; çökme ve donmaları yazar."""
import glob, re, subprocess, time
def sh(c, t=120):
    try: return subprocess.run(c, shell=True, capture_output=True, text=True, errors="replace", timeout=t).stdout
    except subprocess.TimeoutExpired: return "ZAMAN AŞIMI"
aapt = sorted(glob.glob("/usr/local/lib/android/sdk/build-tools/*/aapt"))[-1]
kotu = []
for a in sorted(glob.glob("*/build/outputs/apk/debug/*-debug.apk")):
    sh("adb wait-for-device", 60)
    b = sh(f"{aapt} dump badging {a}"); pkg = re.search(r"package: name='([^']+)'", b).group(1)
    dbg = "application-debuggable" in b
    k = subprocess.run(f"adb install -r -g {a}", shell=True, capture_output=True, text=True, timeout=180)
    if "Success" not in k.stdout: print("KURULAMADI", pkg, (k.stdout + k.stderr)[-400:].replace(chr(10),' ')); continue
    act = sh(f"adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER {pkg}").strip().splitlines()[-1]
    sh("adb logcat -b all -c")
    acilis = "-"
    if "/" in act:
        w = sh(f"adb shell am start -W -n {act}"); m = re.search(r"TotalTime: (\d+)", w); acilis = m.group(1) if m else "?"
        time.sleep(5)
        cikti = sh(f"adb shell monkey -p {pkg} -s 7 --throttle 120 --pct-syskeys 0 --pct-appswitch 0 --ignore-security-exceptions 350", 150)
    log = sh("adb logcat -b crash -d") + "\n" + "\n".join(l for l in sh("adb logcat -d -s ActivityManager:E").splitlines() if "ANR in" in l)
    hata = [l for l in log.splitlines() if l.strip()]
    ilgili = pkg in log
    print(f"{'ÇÖKTÜ' if ilgili else 'tamam':6} {pkg:28} açılış={acilis} ms debuggable={dbg}", flush=True)
    if ilgili: kotu.append(pkg); print("\n".join(l[:260] for l in hata[:45]), flush=True)
    sh(f"adb shell am force-stop {pkg}"); sh("adb shell input keyevent HOME")
print("SONUÇ çöken:", kotu or "yok")
