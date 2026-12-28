import subprocess,time,re,os
os.makedirs("ekran",exist_ok=True); P="com.barslan.kurgu"
def adb(*a,t=90):
    try: return subprocess.run(["adb",*a],capture_output=True,text=True,timeout=t,errors="replace").stdout
    except subprocess.TimeoutExpired: return ""
def sh(c): return adb("shell",c)
def cek(a): open(f"ekran/{a}.png","wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)
def agac(n=0):
    sh("rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml"); x=sh("cat /sdcard/u.xml")
    if "responding" in x and n<6:
        q=re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
        if q: a,b,c,d=map(int,q.groups()); sh(f"input tap {(a+c)//2} {(b+d)//2}"); time.sleep(3); return agac(n+1)
    return x
def bul(t,x=None):
    m=re.search(r'(?:text|content-desc)="'+re.escape(t)+r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x or agac())
    if m: a,b,c,d=map(int,m.groups()); return (a+c)//2,(b+d)//2
def bas(t,s=1.5):
    p=bul(t); print("TAMAM" if p else "EKSIK","düğme",t)
    if p: sh(f"input tap {p[0]} {p[1]}"); time.sleep(s)
    return p
F=lambda *a: subprocess.run(["ffmpeg","-v","error","-y",*a],check=True)
F("-f","lavfi","-i","testsrc=size=1280x720:rate=30","-f","lavfi","-i","sine=440:sample_rate=48000","-t","8","-pix_fmt","yuv420p","-c:v","libx264","-c:a","aac","yatay.mp4")
F("-f","lavfi","-i","testsrc2=size=720x1280:rate=30","-t","5","-pix_fmt","yuv420p","-c:v","libx264","dik.mp4")
F("-f","lavfi","-i","testsrc2=size=1280x720:rate=60","-f","lavfi","-i","sine=880:sample_rate=44100","-t","4","-ac","2","-pix_fmt","yuv420p","-c:v","libx264","-c:a","aac","yan0.mp4"); F("-display_rotation","90","-i","yan0.mp4","-c","copy","yan.mp4")
F("-f","lavfi","-i","mandelbrot=size=2000x1300","-frames:v","1","foto1.jpg"); F("-f","lavfi","-i","testsrc=size=900x1200","-frames:v","1","foto2.jpg")

print(adb("install","-r","kurgu/build/outputs/apk/debug/kurgu-debug.apk")); adb("root"); time.sleep(4); sh("settings put global hide_error_dialogs 1")
sh(f"am start -W -n {P}/.MainActivity"); time.sleep(5); D=f"/sdcard/Android/data/{P}/files"; sh("mkdir -p "+D)
for f in ("yatay.mp4","dik.mp4","yan.mp4","foto1.jpg","foto2.jpg"): adb("push",f,D+"/"+f)
sh(f"chmod -R 777 {D}"); sh(f"am start -W -n {P}/.Dene")
for _ in range(20):
    time.sleep(3)
    if "HAZIR" in adb("logcat","-d","-s","DENE:*"): break
sh(f"am force-stop {P}"); sh(f"am start -W -n {P}/.MainActivity"); time.sleep(6)
x=agac(); m=re.search(r'text="(0:\d\d)"[^>]*bounds="\[(\d+),(\d+)\]',x); sh(f"input tap {int(m[2])+150} {int(m[3])-60}"); time.sleep(6)
y=int(re.search(r'text="\d:\d\d / \d:\d\d"[^>]*bounds="\[\d+,(\d+)\]',agac())[1])+190
for i in range(12): sh(f"input swipe 700 {y} 500 {y} 250"); time.sleep(2.2); cek("s%02d"%i)
for i in range(3): sh(f"input swipe 300 {y} 900 {y} 200"); time.sleep(2.2); cek("t%d"%i)
print("süre",re.search(r'text="(\d:\d\d / \d:\d\d)"',agac())[1]); l=adb("logcat","-b","crash","-d"); print("ÇÖKME" if P in l else "çökme yok",l[:1500])
