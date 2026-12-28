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

print(adb("install","-r","kurgu/build/outputs/apk/debug/kurgu-debug.apk")); adb("root"); time.sleep(4); sh("settings put global hide_error_dialogs 1; pm grant "+P+" android.permission.POST_NOTIFICATIONS")
sh("mkdir -p /sdcard/DCIM/Camera")
for f in ("yatay.mp4","dik.mp4","foto1.jpg","foto2.jpg"): adb("push",f,"/sdcard/DCIM/Camera/"+f); sh(f"content call --uri content://media --method scan_file --arg /sdcard/DCIM/Camera/{f}"); sh(f"am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/DCIM/Camera/{f}")
time.sleep(5); sh(f"am start -W -n {P}/.MainActivity"); time.sleep(4); bas("Yeni video",6); cek("p1"); x=agac(); print("SECICI",re.findall(r'(?:text|content-desc)="([^"]+)"',x)[:25])
say=0
for m in list(re.finditer(r'content-desc="((?:Photo|Video|Fotoğraf)[^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x))[:4]: sh(f"input tap {(int(m[2])+int(m[4]))//2} {(int(m[3])+int(m[5]))//2}"); time.sleep(1.2); say+=1
cek("p2"); x=agac(); m=re.search(r'text="((?:Add|Done|Ekle)[^"]*)"',x); print("secilen",say,m and m[1])
if m: bas(m[1],9)
x=agac(); cek("p3"); print("TAMAM" if "Klip ekle" in x else "EKSIK","seçiciden düzenleyici")
def ust(): return int(re.search(r'text="(\d:\d\d) / (\d:\d\d)"[^>]*bounds="\[\d+,(\d+)\]',agac())[3])+190
def sure(): return re.search(r'text="(\d:\d\d / \d:\d\d)"',agac())[1]
y=ust(); s1=sure(); print("süre",s1); sh(f"input tap 640 {y}"); time.sleep(1.5); cek("q1")
sh(f"input swipe 528 {y} 728 {y} 1200"); time.sleep(3); cek("q2"); s2=sure(); print("TAMAM" if s1!=s2 else "EKSIK","baştan kırpma",s1,s2)
sh(f"input swipe 900 {y+260} 900 {y+260} 100"); sh("input keyevent 4"); time.sleep(1)
for _ in range(2): sh(f"input swipe 1000 {y} 500 {y} 500"); time.sleep(2)
bas("Böl"); time.sleep(1); print("süre",sure()); sh(f"input tap 480 {y}"); time.sleep(1.5); cek("q3"); sh(f"input swipe 554 {y} 404 {y} 1200"); time.sleep(3); cek("q4"); s3=sure(); print("TAMAM" if s3.split("/")[1]!=s2.split("/")[1] else "EKSIK","sondan kırpma",s2,s3); bas("Geri al",3); print("geri alınca",sure()); bas("Sil",3); print("silince",sure())
l=adb("logcat","-b","crash","-d"); print("ÇÖKME" if P in l else "çökme yok"); print(l[:4000]); print("\n".join(z for z in adb("logcat","-d").splitlines() if " Kurgu" in z)[-2000:])
