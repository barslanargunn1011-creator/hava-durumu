import re, subprocess, sys
# Sekmeyi bul (sekme şeridini kaydırarak) ve dokun
def sh(*a): return subprocess.run(["adb", "shell", *a], capture_output=True, text=True).stdout
def find():
    sh("uiautomator", "dump", "/sdcard/u.xml")
    m = [tuple(map(int, x)) for x in re.findall(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(sys.argv[1]), sh("cat", "/sdcard/u.xml"))]
    m = [b for b in m if b[1] < 600 and b[2] - b[0] > 60]
    return m[0] if m else None
for yon in ["", "sol", "sol", "sol", "sol", "sag", "sag", "sag", "sag", "sag"]:
    if yon == "sol": sh("input", "swipe", "900", "400", "300", "400", "400")
    if yon == "sag": sh("input", "swipe", "300", "400", "900", "400", "400")
    b = find()
    if b: sh("input", "tap", str((b[0]+b[2])//2), str((b[1]+b[3])//2)); print("ok", sys.argv[1]); break
else: print("YOK", sys.argv[1])
