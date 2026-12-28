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
sh(f"am start -W -n {P}/.MainActivity"); time.sleep(5); cek("0-ana"); D=f"/sdcard/Android/data/{P}/files"; sh("mkdir -p "+D)
for f in ("yatay.mp4","dik.mp4","yan.mp4","foto1.jpg","foto2.jpg"): adb("push",f,D+"/"+f)
sh(f"chmod -R 777 {D}"); sh(f"am start -W -n {P}/.Dene"); 
for _ in range(20):
    time.sleep(3); g=adb("logcat","-d","-s","DENE:*","Kurgu:*")
    if "HAZIR" in g: break
print(g[-2500:]); sh(f"am force-stop {P}"); sh(f"am start -W -n {P}/.MainActivity"); time.sleep(6); cek("1-liste")
x=agac(); m=re.search(r'text="(0:\d\d)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
if m: sh(f"input tap {int(m[2])+150} {int(m[3])-60}"); time.sleep(6)
x=agac(); print("TAMAM" if "Klip ekle" in x else "EKSIK","düzenleyici açıldı"); cek("2-editor")
adb("shell","screenrecord --time-limit 24 --bit-rate 6000000 /sdcard/k.mp4 & sleep 1.5; input tap 540 %d; wait"%(bul(re.search(r'text="(\d:\d\d / \d:\d\d)"',x)[1],x)[1]),t=60); adb("pull","/sdcard/k.mp4","ekran/onizleme.mp4"); cek("3-oynadi")
W=1080
y=int(re.search(r'text="\d:\d\d / \d:\d\d"[^>]*bounds="\[\d+,(\d+)\]',agac())[1])+190
sh(f"input swipe 300 {y} 1000 {y} 500"); time.sleep(3); cek("4-gez"); sh(f"input tap 540 {y}"); time.sleep(2); cek("5-secili"); bas("Filtre",2.5); cek("6-filtre"); bas("Canlı"); sh("input keyevent 4"); time.sleep(1); bas("Böl"); cek("7-bolundu"); print("LISTE",re.findall(r'text="([^"]+)"',agac()))
bas("Müzik",2); cek("8-muzik"); sh("input keyevent 4"); time.sleep(1); bas("Oran",2); bas("1:1",3); cek("9-kare"); bas("9:16"); sh("input keyevent 4"); time.sleep(1); y9=y+0; sh(f"input swipe 540 {y9} 760 {y9} 400"); time.sleep(2); sh(f"input tap 560 {y9}"); time.sleep(1.5); cek("9b"); sh(f"input swipe 700 700 500 900 600"); time.sleep(1); cek("9c-kaydir"); sh("input keyevent 4"); sh("input keyevent 4"); time.sleep(1); bas("Yazı",2); sh("input text Deneme"); time.sleep(1); cek("a-yazi"); bas("Tamam",3); cek("b-yazi"); sh("input keyevent 4"); time.sleep(1); bas("Geri al"); 
sh(f"am start -W -n {P}/.Dene"); time.sleep(12); sh(f"am force-stop {P}")
for kisa in (1080,):
    t0=time.time(); sh(f"am start -n {P}/.Dene --ez kaydet true --ei kisa {kisa}"); time.sleep(2); sh(f"am start -n {P}/.MainActivity"); 
    for i in range(80):
        time.sleep(5); x=agac()
        if i==2: cek(f"c-kayit{kisa}")
        if "Video hazır" in x or "Olmadı" in x: break
    cek(f"d-bitti{kisa}"); print("TAMAM" if "Video hazır" in x else "EKSIK",kisa,"kayıt",round(time.time()-t0),"sn"); print(re.findall(r'text="([^"]+)"',x)[:6]); bas("Düzenlemeye dön") if "Video hazır" in x else bas("Tamam")
    l=sh('ls "/sdcard/Movies/Video Düzenleyici/"').split(); print(l)
    if l: adb("pull",f"/sdcard/Movies/Video Düzenleyici/{l[-1]}",f"ekran/cikti{kisa}.mp4",t=120); print(subprocess.run(["ffprobe","-v","error","-show_entries","stream=codec_name,width,height,duration,avg_frame_rate,sample_rate,channels","-of","compact",f"ekran/cikti{kisa}.mp4"],capture_output=True,text=True).stdout)
g=adb("logcat","-d"); print("\n".join(z for z in g.splitlines() if "Kurgu" in z or "ExportException" in z)[-3500:]); l=adb("logcat","-b","crash","-d"); print("ÇÖKME" if P in l else "çökme yok"); print(l[:4000])
