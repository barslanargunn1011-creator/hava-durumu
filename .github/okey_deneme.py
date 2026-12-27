"""Okey denemesi: menü, 101 ve okeyde gerçek dokunuşlarla birkaç tur, sahte konuk ve sahte masa ile Wi-Fi oyunu."""
import subprocess, time, re, os, socket, threading
os.makedirs("ekran", exist_ok=True)
P="com.barslan.okey"
def sh(*a, t=60):
    try: return subprocess.run(["adb", *a], capture_output=True, text=True, timeout=t).stdout
    except subprocess.TimeoutExpired: return ""
def cek(ad): open(f"ekran/{ad}.png","wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)
def agac():
    sh("shell","rm","-f","/sdcard/u.xml"); sh("shell","uiautomator","dump","/sdcard/u.xml"); x=sh("shell","cat","/sdcard/u.xml")
    if "isn&apos;t responding" in x or "isn't responding" in x:
        m=re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
        if m: a,b,c,d=map(int,m.groups()); sh("shell","input","tap",str((a+c)//2),str((b+d)//2)); time.sleep(2); return agac()
    return x
def bul(t,x):
    for k in ('%s','%s[^"]*','[^"]*%s[^"]*'):
        m=re.search((r'(?:text|content-desc)="'+k+r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"')%re.escape(t),x)
        if m: a,b,c,d=map(int,m.groups()); return (a+c)//2,(b+d)//2
def dok(p,s=.5): sh("shell","input","tap",str(p[0]),str(p[1])); time.sleep(s)
def bas(t,s=1.5):
    for n in range(5):
        x=agac(); p=bul(t,x)
        if p: dok(p,s); return True
        sh("shell","input","swipe","500","1700","500","900","300"); time.sleep(1)
    print("BULUNAMADI",t); return False
def var(t):
    for _ in range(8):
        if bul(t,agac()): print("TAMAM",t); return True
        time.sleep(1)
    print("EKSIK",t); return False
def taslar(x): return [((int(a)+int(c))//2,(int(b)+int(d))//2,n) for n,a,b,c,d in re.findall(r'content-desc="((?:Okey, )?(?:Kırmızı|Siyah|Mavi|Sarı) \d+|Sahte okey)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)]
def tur(n):
    """n kez sıra bekle, çek, sürükleyip at"""
    ok=0
    for _ in range(n):
        for _ in range(25):
            x=agac()
            if "sen" in x and ("Sıra sende" in x) or "Sonraki el" in x: break
            time.sleep(.7)
        if "Sonraki el" in x: print("el bitti"); return ok
        if "taş çek" in x: once=len(taslar(x)); dok(bul("Deste",x),1.2); x=agac(); print("çekti",once,"->",len(taslar(x)))
        t=[q for q in taslar(x) if not q[2].startswith("Okey")]; h=bul("Taş at",x)
        if not t or not h: print("EKSIK taş/hedef"); return ok
        q=t[-1]; once=len(taslar(x))
        sh("shell","input","draganddrop" if False else "swipe",str(q[0]),str(q[1]),str(h[0]),str(h[1]),"450"); time.sleep(1.2)
        x=agac(); 
        if "Yine de atılsın" in x: dok(bul("At",x),1); x=agac()
        s=len(taslar(x)); print("attı",q[2],once,"->",s); ok+= s==once-1
    return ok
def durum(): return sh("shell","run-as",P,"cat",f"/data/data/{P}/shared_prefs/okey.xml")
sh("install","-r","okey/build/outputs/apk/debug/okey-debug.apk",t=180)
sh("shell","settings","put","secure","immersive_mode_confirmations","confirmed"); sh("shell","settings","put","global","hide_error_dialogs","1")
sh("logcat","-c"); time.sleep(8)
sh("shell","am","start","-n",P+"/.MainActivity"); time.sleep(6); var("101 Okey"); cek("01-menu")
bas("Ayarlar"); bas("Hızlı"); cek("02-ayar"); sh("shell","input","keyevent","4"); time.sleep(1)
sh("shell","input","swipe","500","900","500","1900","300")
bas("Oyuna başla",4); var("Deste"); cek("03-yuzbir")
print("101 tur:",tur(3)); cek("04-yuzbir-tur")
x=agac(); dok(bul("Çift diz",x),1); cek("05-cift"); dok(bul("Seri diz",x),1)
# yarım oyuna dönüş
sh("shell","am","force-stop",P); sh("shell","am","start","-n",P+"/.MainActivity"); time.sleep(4); var("Yarım kalan oyun"); bas("Devam et",3); var("Deste")
# el sonuna kadar bilgisayarlar açsın
print("101 tur:",tur(14)); cek("06-yuzbir-son"); time.sleep(2)
x=agac()
if "Sonraki el" in x: cek("07-sonuc"); bas("Sonraki el",3); var("Deste")
sh("shell","input","keyevent","4"); time.sleep(1); cek("08-cikis"); bas("Çık",3)
bas("14 taş"); bas("Oyuna başla",4); print("okey tur:",tur(4)); cek("09-okey")
sh("shell","input","keyevent","4"); time.sleep(1); bas("Çık",3)
# sahte konuk: masayı telefon kurar
class Hat:
    def __init__(s,k): s.k=k; s.f=k.makefile("r",encoding="utf-8",newline="\n"); s.son={}; s.h=[]; threading.Thread(target=s.oku,daemon=True).start()
    def oku(s):
        try:
            for l in s.f:
                l=l.rstrip("\n")
                if l=="P": s.yaz("P")
                else: s.son[l[0]]=l; s.h.append(l)
        except Exception as e: print("hat",e)
    def yaz(s,x): s.k.sendall((x+"\n").encode())
bas("Aynı Wi-Fi"); cek("10-lobi"); bas("Masa kur",3); sh("forward","tcp:47120","tcp:47120")
h=Hat(socket.create_connection(("127.0.0.1",47120))); h.yaz("G cihaz1\tEda"); time.sleep(2); print("lobi",h.son.get("L")); var("Eda"); cek("11-masan")
bas("Oyuna başla",4); time.sleep(3); o=h.son.get("O"); print("durum geldi", bool(o)); 
def al(o): k,r=o[2:].split("|",1); a=r.split("|"); return int(k),a
if o:
    k,a=al(o); el=a[12].split("/"); print("koltuk",k,"kendi eli görünür",'-1' not in el[k].split(","),"diğerleri gizli",all(set(e.split(","))=={"-1"} for i,e in enumerate(el) if i!=k),"deste gizli",set(a[13].split(","))=={"-1"})
    h.yaz("K cek"); time.sleep(1); print("sıra dışı hamle:",h.son.get("H"))
    oynadi=0
    for _ in range(60):
        k,a=al(h.son["O"])
        if int(a[15])==k and a[26]=="0":
            if a[16]=="0": h.yaz("K cek"); time.sleep(.8); continue
            t=a[12].split("/")[k].split(",")[0]; n=h.son["O"]; h.yaz("K at "+t); time.sleep(.8); oynadi+= h.son["O"]!=n
            if oynadi>=2: break
        elif int(a[15])==0: tur(1)
        else: time.sleep(.5)
    print("konuk hamlesi",oynadi); cek("12-wifi")
    kopya=h.son["O"]; h.k.shutdown(2); h.k.close(); time.sleep(3); var("ayrıldı"); cek("13-ayrildi")
    h=Hat(socket.create_connection(("127.0.0.1",47120))); h.yaz("G cihaz1\tEda"); time.sleep(2); print("geri dönüş", "O" in h.son)
    sh("shell","input","keyevent","4"); time.sleep(1); bas("Çık",3); time.sleep(1); print("kapandı haberi",h.son.get("B"))
    # sahte masa: telefon konuk
    v=socket.socket(); v.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1); v.bind(("0.0.0.0",47999)); v.listen(); gelen=[]
    def ev():
        c,_=v.accept(); m=Hat(c); gelen.append(m); time.sleep(1); m.yaz("L Burak\tEda"); time.sleep(5); m.yaz(kopya)
        while True:
            time.sleep(3); m.yaz("P")
    threading.Thread(target=ev,daemon=True).start()
    bas("Aynı Wi-Fi"); x=agac(); dok(bul("Adres, örnek",x) or (500,1200),1); sh("shell","input","text","10.0.2.2:47999"); sh("shell","input","keyevent","111"); time.sleep(1); bas("Adresle katıl",2.5); var("Masadasın"); cek("14-konuk"); time.sleep(5); var("Deste"); cek("15-konuk-masa")
    x=agac(); p=bul("Deste",x)
    if p: dok(p,1.5)
    print("giden",gelen[0].h if gelen else None)
    sh("shell","input","keyevent","4"); time.sleep(1); bas("Çık",3)
for ad,n in (("Gece","16-gece"),("Aydınlık","17-aydinlik")):
    bas("Ayarlar"); bas(ad); sh("shell","input","keyevent","4"); time.sleep(1); bas("Devam et",3); cek(n); sh("shell","input","keyevent","4"); time.sleep(1); bas("Çık",3)
l=sh("logcat","-d"); i=l.find("FATAL EXCEPTION"); print("ÇÖKME" if i>=0 else "çökme yok", l[i:i+2500] if i>=0 else "")
