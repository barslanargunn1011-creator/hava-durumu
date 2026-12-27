import subprocess,time,re,os
os.makedirs("ekran",exist_ok=True); P="com.barslan.okey"
def sh(c,t=90):
    try: return subprocess.run(["adb","shell",c],capture_output=True,text=True,timeout=t).stdout
    except subprocess.TimeoutExpired: return ""
def cek(a): open(f"ekran/{a}.png","wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)
def agac(n=0):
    sh("uiautomator dump /sdcard/u.xml"); x=sh("cat /sdcard/u.xml")
    if "responding" in x and n<6:
        q=bul("Wait",x)
        if q: sh(f"input tap {q[0]} {q[1]}"); time.sleep(3)
        return agac(n+1)
    return x
def bul(t,x):
    m=re.search(r'(?:text|content-desc)="[^"]*'+t+r'[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
    if m: a,b,c,d=map(int,m.groups()); return (a+c)//2,(b+d)//2
subprocess.run(["adb","root"]); time.sleep(4); subprocess.run(["adb","wait-for-device"])
print(subprocess.run(["adb","install","-r","okey/build/outputs/apk/debug/okey-debug.apk"],capture_output=True,text=True).stdout)
sh("settings put secure immersive_mode_confirmations confirmed"); sh("settings put global hide_error_dialogs 1"); time.sleep(8)
D=f"/data/data/{P}/shared_prefs"
def yukle(f,kural=2,tema=1):
    sh(f"am force-stop {P}"); e=open(f".github/{f}.txt").read()
    open("p.xml","w").write('<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="cihaz">a</string><int name="kural" value="%d" /><int name="tema" value="%d" /><string name="oyun">%s</string></map>'%(kural,tema,e.replace("\t","&#9;")))
    subprocess.run(["adb","push","p.xml","/data/local/tmp/p.xml"],capture_output=True)
    sh(f"mkdir -p {D}; cp /data/local/tmp/p.xml {D}/okey.xml; chown -R $(stat -c %u:%g /data/data/{P}) {D}; restorecon -R {D}; chmod 660 {D}/okey.xml")
    sh(f"am start -W -n {P}/.MainActivity"); time.sleep(5)
sh(f"am start -W -n {P}/.MainActivity"); time.sleep(4)
for f in ("m_iki","m_dort"):
    yukle(f,2,1); p=bul("Devam et",agac())
    if not p: print("EKSIK devam"); cek("hata"); continue
    sh(f"input tap {p[0]} {p[1]}"); time.sleep(12); cek(f+"-oto"); x=agac(); print(f,"elde kalan:",re.findall(r'content-desc="((?:Okey, )?(?:Kırmızı|Siyah|Mavi|Sarı) \d+[^"]*|Sahte okey[^"]*)"',x))
l=subprocess.run(["adb","logcat","-b","crash","-d"],capture_output=True,text=True).stdout; print("ÇÖKME" if P in l else "çökme yok", l[:2500])
