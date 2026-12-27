import subprocess,time,re,os,json,urllib.request
os.makedirs("ekran",exist_ok=True); P="com.barslan.market"
A="https://api.marketfiyati.org.tr/api/v2/"
def api(y,g): return json.loads(urllib.request.urlopen(urllib.request.Request(A+y,json.dumps(g).encode(),{"Content-Type":"application/json","User-Agent":"MarketFiyatlari/1.0 (Android)"}),timeout=25).read())
from collections import Counter
for ad,la,lo in (("Pursaklar",40.0390,32.9000),("Keçiören",39.9795,32.8670)):
    n=api("nearest",{"latitude":la,"longitude":lo,"distance":3}); print("SUBE",ad,Counter(x["marketName"] for x in n),[ (x["sellerName"],round(x["distance"])) for x in n[:4]])
ids=[x["id"] for x in n]
for b in ("8000500179864","5449000000996","5449000054227","8690504080008","4015400736370","8690637001000"):
    try: x=api("searchByIdentity",{"latitude":la,"longitude":lo,"distance":5,"identity":b,"identityType":"barcode","keywords":"","depots":ids}); print("BARKOD",b,x["numberOfFound"],[c["title"] for c in x["content"][:1]])
    except Exception as e: print("BARKOD",b,repr(e)[:80])
def sh(c,t=90):
    try: return subprocess.run(["adb","shell",c],capture_output=True,text=True,timeout=t).stdout
    except subprocess.TimeoutExpired: return ""
def cek(a): open(f"ekran/{a}.png","wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)
def bul(t,x,son=False):
    l=re.findall(r'(?:text|content-desc)="[^"]*'+re.escape(t)+r'[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
    if l: a,b,c,d=map(int,l[-1 if son else 0]); return (a+c)//2,(b+d)//2
def dok(p,s=2): sh(f"input tap {p[0]} {p[1]}"); time.sleep(s)
def agac(n=0):
    sh("uiautomator dump /sdcard/u.xml"); x=sh("cat /sdcard/u.xml")
    if "responding" in x and n<6:
        q=bul("Wait",x)
        if q: dok(q,3)
        return agac(n+1)
    return x
def dokv(p,s=2):
    if p: dok(p,s)
    else: print("EKSIK yer")
def bas(t,s=2,son=False):
    for _ in range(6):
        p=bul(t,agac(),son)
        if p: dok(p,s); return True
        time.sleep(1)
    print("EKSIK bulunamadı:",t); return False
def var(t,ad,n=12):
    for _ in range(n):
        x=agac()
        if t in x: print("TAMAM",ad); return x
        time.sleep(1.5)
    print("EKSIK",ad,"|",re.findall(r'text="([^"]+)"',x)[:20]); return x
print(subprocess.run(["adb","install","-r","market/build/outputs/apk/debug/market-debug.apk"],capture_output=True,text=True).stdout); sh("settings put global hide_error_dialogs 1"); sh(f"pm grant {P} android.permission.POST_NOTIFICATIONS"); time.sleep(6)
sh(f"am start -W -n {P}/.MainActivity"); time.sleep(5); var("Karakaya","Karakaya ile açıldı"); cek("1-ana"); l=subprocess.run(["adb","logcat","-b","crash","-d"],capture_output=True,text=True).stdout; print("ÇÖKME AÇILIŞ" if P in l else "açılış tamam",l[:1800])
bas("Bebek bezi",6); x=var("markette, en pahalı","sonuçlar geldi"); time.sleep(4); cek("2-sonuc"); bas("En ucuz",3); cek("3-ucuz")
p=bul("markette, en pahalı",agac()); dokv(p,5); x=var("Takip et","ürün açıldı"); cek("4-urun"); bas("Takip et",2); bas("Sepete ekle",2); var("Takipte","takibe alındı"); cek("5-takipte"); sh("input keyevent 4"); time.sleep(2); sh("input keyevent 4"); time.sleep(2)
bas("Çay",6); var("markette, en pahalı","ikinci arama"); dokv(bul("markette, en pahalı",agac()),4); bas("Sepete ekle",2); sh("input keyevent 4"); time.sleep(2)
bas("Sepet",3,True); x=var("en ucuz yerinden","sepet toplamı"); cek("6-sepet"); bas("Takip",3,True); var("Eklediğinden beri","takip listesi"); cek("7-takip")
bas("Ara",2,True); bas("Karakaya",2); cek("8-yer"); bas("Keçiören",7); var("markette, en pahalı","Keçiören sonuçları"); cek("9-kecioren")
sh("cmd uimode night yes"); time.sleep(3); cek("10-koyu"); sh("cmd uimode night no"); sh("svc wifi disable; svc data disable"); time.sleep(4); sh(f"am force-stop {P}"); sh(f"am start -W -n {P}/.MainActivity"); time.sleep(4); bas("Süt",6); var("İnternete bağlanılamadı","internetsiz uyarı"); sh("svc wifi enable; svc data enable")
sh("input keyevent 3"); time.sleep(2); sh("input swipe 540 1700 540 500 300"); time.sleep(3); cek("11-simge")
l=subprocess.run(["adb","logcat","-b","crash","-d"],capture_output=True,text=True).stdout; print("ÇÖKME" if P in l else "çökme yok",l[:2500])
