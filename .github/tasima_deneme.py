import subprocess,time,re,os
P="com.barslan.yedek"; os.makedirs("ekran",exist_ok=True)
def adb(*a,t=180):
    try: return subprocess.run(["adb",*a],capture_output=True,text=True,timeout=t).stdout
    except subprocess.TimeoutExpired: return ""
def sh(c): return adb("shell",c)
def cek(a): open(f"ekran/{a}.png","wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)
def bul(t,x):
    m=re.search(r'(?:text|content-desc)="[^"]*'+re.escape(t)+r'[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
    if m: a,b,c,d=map(int,m.groups()); return (a+c)//2,(b+d)//2
def dok(p,s=1.5): sh(f"input tap {p[0]} {p[1]}"); time.sleep(s)
def agac(n=0):
    sh("uiautomator dump /sdcard/u.xml"); x=sh("cat /sdcard/u.xml")
    if "responding" in x and n<6:
        q=bul("Wait",x)
        if q: dok(q,3)
        return agac(n+1)
    return x
def bas(t,s=2):
    for i in range(7):
        p=bul(t,agac())
        if p: dok(p,s); return True
        if i>2: sh("input swipe 500 1700 500 1000 300")
        time.sleep(1)
    print("EKSIK bulunamadı:",t); return False
def var(t,ad,n=15):
    for _ in range(n):
        x=agac()
        if t in x: print("TAMAM",ad); return True
        time.sleep(1.5)
    print("EKSIK",ad,"|",re.findall(r'text="([^"]+)"',x)[:30]); return False
J=["java","-cp",".github/tas/c:.github/tas/k.jar","com.barslan.yedek.HKt"]
for a in ("notlar","hesap","magaza","yedek"): print(a,adb("install","-r",f"{a}/build/outputs/apk/debug/{a}-debug.apk").strip()[-10:])
adb("root"); time.sleep(5); adb("wait-for-device"); sh("settings put global hide_error_dialogs 1"); time.sleep(5)
for p in ("notlar","hesap"): sh(f"am start -W -n com.barslan.{p}/.MainActivity"); time.sleep(4); sh(f"am force-stop com.barslan.{p}"); sh(f"mkdir -p /data/data/com.barslan.{p}/files; echo eski-{p} > /data/data/com.barslan.{p}/files/isaret.txt; chown -R $(stat -c %u:%g /data/data/com.barslan.{p}) /data/data/com.barslan.{p}/files; restorecon -R /data/data/com.barslan.{p}/files")
sh(f"am start -W -n {P}/.MainActivity"); time.sleep(4); cek("1-yedekle"); bas("Yeni telefona taşı"); cek("2-secim"); bas("Bu eski telefonum",3); cek("3-eski"); x=agac(); 
for _ in range(3):
    m=re.search(r'elle yaz:(?:&#10;|\s)*([\d.]+)(?::(\d+))? ((?:[A-Z2-9]{4} ?){4})',x)
    if m: break
    sh("input swipe 500 1700 500 700 300"); time.sleep(1); x=agac()
print("TAMAM karekod ekranı" if m else "EKSIK kod yok",re.findall(r'text="([^"]+)"',x)[:20] if not m else ""); port=m.group(2) or "47200"; cek("3b-eski")
adb("forward","tcp:5555"+"5",f"tcp:{port}") if False else adb("forward","tcp:45999",f"tcp:{port}")
print(subprocess.run(J+["al","45999","A"*16,"v0"],capture_output=True,text=True,timeout=60).stderr.strip().splitlines()[:1])
r=subprocess.run(J+["al","45999",m.group(3).replace(" ",""),"v"],capture_output=True,text=True,timeout=120); print(r.stdout,r.stderr[-300:])
print("TAMAM eski telefon gönderdi" if "alındı com.barslan.notlar" in r.stdout and "tamam" in r.stdout else "EKSIK gönderme"); var("Veriler yeni telefona geçti","bitti ekranı"); cek("4-bitti")
# yeni telefon: notlar kurulu (başka içerik), hesap kurulu değil
sh("echo yeni > /data/data/com.barslan.notlar/files/isaret.txt"); adb("uninstall","com.barslan.hesap"); sh(f"pm clear {P}")
K="ABCDEFGHJKMNPQRS"; h=subprocess.Popen(J+["ver","0",K,"v"],stdout=open("sunucu.txt","w"),stderr=subprocess.STDOUT); time.sleep(2)
sh(f"am start -W -n {P}/.MainActivity"); time.sleep(4); bas("Yeni telefona taşı"); bas("Bu yeni telefonum"); cek("5-yeni"); bas("Ya da adres ve kodu yaz",1); sh(f"input text '10.0.2.2:47200%s{K}'"); time.sleep(1); sh("input keyevent 111"); time.sleep(1); bas("Bağlan"); var("Veriler alınsın mı?","onay soruyor"); p=[q for q in re.findall(r'text="Al"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',agac())][0]; a,b,c,d=map(int,p); dok(((a+c)//2,(b+d)//2),4)
var("uygulamanın verisi yerleşti","veri yerleşti"); cek("6-geldi"); print("notlar:",sh("cat /data/data/com.barslan.notlar/files/isaret.txt").strip(),"TAMAM" if "eski-notlar" in sh("cat /data/data/com.barslan.notlar/files/isaret.txt") else "EKSIK")
var("Kurulması gerekenler (1)","eksik uygulama listesi"); bas("Hepsini Burak Store",5); var("1 uygulama kurulsun mu?","Store kurulum sorusu"); cek("7-store")
adb("install","-r","hesap/build/outputs/apk/debug/hesap-debug.apk"); sh(f"am start -W -n {P}/.MainActivity"); time.sleep(6); cek("8-son"); var("Taşıma tamamlandı","hepsi tamam")
print("hesap:",sh("cat /data/data/com.barslan.hesap/files/isaret.txt").strip(),"TAMAM" if "eski-hesap" in sh("cat /data/data/com.barslan.hesap/files/isaret.txt") else "EKSIK")
h.kill(); print(open("sunucu.txt").read()); l=adb("logcat","-b","crash","-d"); print("ÇÖKME" if "com.barslan" in l else "çökme yok",l[:2500])
