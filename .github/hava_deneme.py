import subprocess,time,re,os
os.makedirs("ekran",exist_ok=True); A="com.barslan.havadurumu"; H="com.barslan.hesap"
def adb(*a):
    try: return subprocess.run(["adb",*a],capture_output=True,text=True,timeout=90,errors="replace").stdout
    except subprocess.TimeoutExpired: return ""
def sh(c): return adb("shell",c)
def cek(a): open(f"ekran/{a}.png","wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)
def agac(n=0):
    sh("rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml"); x=sh("cat /sdcard/u.xml")
    if "responding" in x and n<6:
        q=re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x); a,b,c,d=map(int,q.groups()); sh(f"input tap {(a+c)//2} {(b+d)//2}"); time.sleep(3); return agac(n+1)
    return x
def bul(t,x):
    m=re.search(r'text="'+re.escape(t)+r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
    if m: a,b,c,d=map(int,m.groups()); return (a+c)//2,(b+d)//2
def bas(t):
    p=bul(t,agac()); print("TAMAM" if p else "EKSIK","düğme",t)
    if p: sh(f"input tap {p[0]} {p[1]}"); time.sleep(2)
def yaz(x): return re.findall(r'text="([^"]+)"',x)
print(adb("install","-r","app/build/outputs/apk/debug/app-debug.apk"),adb("install","-r","hesap/build/outputs/apk/debug/hesap-debug.apk"))
sh("settings put global hide_error_dialogs 1")
for z in ("ACCESS_FINE_LOCATION","ACCESS_COARSE_LOCATION","POST_NOTIFICATIONS"): sh(f"pm grant {A} android.permission.{z}")
adb("root"); time.sleep(4); sh("settings put global auto_time_zone 0; setprop persist.sys.timezone Europe/Istanbul")
for _ in range(3): adb("emu","geo","fix","32.8480","39.9900"); time.sleep(1)
sh(f"monkey -p {A} -c android.intent.category.LAUNCHER 1"); x=""
for _ in range(10):
    time.sleep(6); x=agac()
    if "NE YAPMALI" in x: break
    sh("input swipe 500 1700 500 1100 500")
cek("hava-1"); sh("input swipe 500 1700 500 900 600"); time.sleep(2); cek("hava-2"); y=agac(); print("TAMAM" if "NE YAPMALI" in x+y else "EKSIK","öneri kartı"); print("LISTE",yaz(y))
sh(f"am start -W -n {H}/.MainActivity"); time.sleep(4); agac(); cek("hesap-0"); bas("Kredi, taksit, KDV"); cek("hesap-1"); print("LISTE",yaz(agac())); bas("Ödeme planını göster"); sh("input swipe 500 1800 500 700 500"); time.sleep(2); cek("hesap-2"); sh("input swipe 500 700 500 2200 300"); time.sleep(1)
bas("Peşin mi taksit mi"); cek("hesap-3"); print("LISTE",yaz(agac())); bas("KDV"); cek("hesap-4"); p=bul("1000",agac()) or bul("1.000",agac()); print("alan",p)
if p: sh(f"input tap {p[0]+300} {p[1]}"); time.sleep(2); sh("input text 500"); time.sleep(2); cek("hesap-5"); print("LISTE",yaz(agac()))
l=adb("logcat","-b","crash","-d"); print("ÇÖKME" if A in l or H in l else "çökme yok"); print(l[:3000])
