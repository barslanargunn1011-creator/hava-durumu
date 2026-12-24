import re, subprocess, sys, time
# Kullanım: dokun.py <yazı>|kay|geri|cek:<ad> ...
def sh(*a, **k): return subprocess.run(["adb", *a], capture_output=True, **k)
for step in sys.argv[1:]:
    if step.startswith("xy:"): sh("shell", "input tap " + step[3:].replace(",", " "))
    elif step == "kay": sh("shell", "input swipe 500 1700 500 700 300")
    elif step == "geri": sh("shell", "input keyevent 4")
    elif step.startswith("cek:"): open(f"shots/{step[4:]}.png", "wb").write(sh("exec-out", "screencap", "-p").stdout)
    else:
        sh("shell", "uiautomator dump /sdcard/u.xml"); x = sh("shell", "cat /sdcard/u.xml").stdout.decode()
        m = re.search(r'text="' + re.escape(step) + r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
        if not m: print("BULUNAMADI", step); continue
        a, b, c, d = map(int, m.groups()); sh("shell", f"input tap {(a+c)//2} {(b+d)//2}")
    time.sleep(3)
