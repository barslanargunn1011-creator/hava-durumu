import subprocess,time,re,os
os.makedirs("ekran",exist_ok=True); P="com.barslan.ankara"
def adb(*a,t=90):
    try: return subprocess.run(["adb",*a],capture_output=True,text=True,timeout=t).stdout
    except subprocess.TimeoutExpired: return ""
def sh(c): return adb("shell",c)
def cek(a): open(f"ekran/{a}.png","wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)
def agac(n=0):
    sh("uiautomator dump /sdcard/u.xml"); x=sh("cat /sdcard/u.xml")
    if "responding" in x and n<6:
        m=re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
        if m: a,b,c,d=map(int,m.groups()); sh(f"input tap {(a+c)//2} {(b+d)//2}"); time.sleep(2)
        return agac(n+1)
    return x
def bul(t,x):
    m=re.search(r'(?:text|content-desc)="'+t+r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
    if m: a,b,c,d=map(int,m.groups()); return (a+c)//2,(b+d)//2
def yaz(x): return [t for t in re.findall(r'text="([^"]+)"',x)][:45]
print(adb("install","-r","ankara/build/outputs/apk/debug/ankara-debug.apk"))
for z in ("ACCESS_FINE_LOCATION","ACCESS_COARSE_LOCATION","POST_NOTIFICATIONS"): sh(f"pm grant {P} android.permission.{z}")
sh("settings put global hide_error_dialogs 1"); print("olcek",sh("settings get global animator_duration_scale"))
for z in ("animator_duration_scale","transition_animation_scale","window_animation_scale"): sh(f"settings put global {z} 1")
for tur,ek in (("koyu","yes"),("acik","no")):
    sh("cmd uimode night "+ek); sh("am force-stop "+P)
    for _ in range(4): adb("emu","geo","fix","32.8480","39.9900"); time.sleep(1)
    sh(f"am start -W -a android.intent.action.VIEW -d 'ankara://rota/39.9108,32.8096?saat=08:30' {P}")
    for _ in range(14):
        time.sleep(6); adb("emu","geo","fix","32.8481","39.9901"); x=agac()
        if "Adımları gör" in x or "Yeniden dene" in x or "bulunamadı" in x: break
    print(tur,yaz(x)); print("TAMAM" if "Adımları gör" in x else "EKSIK",tur,"seçenekler geldi")
    time.sleep(8); cek(tur+"-1")
    if tur=="koyu":
        adb("shell","screenrecord --time-limit 22 --bit-rate 3000000 /sdcard/k.mp4",t=60); adb("pull","/sdcard/k.mp4","ekran/k.mp4")
        p=bul("Adımları gör",x)
        if p: sh(f"input tap {p[0]-0} {p[1]}"); time.sleep(3); cek("koyu-2"); sh("input swipe 500 1800 500 700 500"); time.sleep(2); cek("koyu-3"); x=agac(); print("TAMAM" if "Adımları gizle" in x or "yürü" in x else "EKSIK","adımlar")
        sh("input swipe 500 1500 500 1100 600"); time.sleep(2); p=bul("Yolculuğu aç",agac())
        if not p: print("EKSIK düğme yok")
        if p: sh(f"input tap {p[0]} {p[1]}"); time.sleep(9); cek("koyu-4"); x=agac(); print("TAMAM" if "Başlat" in x else "EKSIK","yolculuk ekranı"); sh("input keyevent 4"); time.sleep(3); print("TAMAM" if "Rota seçenekleri" in agac() else "EKSIK",'geri')
l=adb("logcat","-b","crash","-d"); print("ÇÖKME" if P in l else "çökme yok"); print(l[:3000])
