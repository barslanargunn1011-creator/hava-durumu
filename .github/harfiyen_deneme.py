"""Harfiyen denemesi: gerçek dokunuşlarla tahmin, çember ve sahte rakiple yarış."""
import subprocess, time, re, os, socket, threading, datetime
os.makedirs("ekran", exist_ok=True)
P="com.barslan.harfiyen"
def sh(*a, t=60):
    try: return subprocess.run(["adb", *a], capture_output=True, text=True, errors="replace", timeout=t).stdout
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

B={"i":"İ","ı":"I"}
def buy(c): return B.get(c,c.upper())
def yer(x,ad): return [((int(a)+int(c))//2,(int(b)+int(d))//2) for a,b,c,d in re.findall(r'content-desc="'+ad+r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)]
def tuslar():
    x=agac(); m={}
    for c in "ertyuıopğüasdfghjklşizcvbnmöç":
        y=yer(x,"Tuş "+buy(c)+"(?:, [^\"]*)?"); m[c]=y[0] if y else None
    m["<"]=yer(x,"Tuş Gir")[0]; m[">"]=yer(x,"Tuş Sil")[0]; return m
def yaz(w,m,gir=True):
    sh("shell",";".join(f"input tap {m[c][0]} {m[c][1]}" for c in w+("<" if gir else ""))); time.sleep(2.2)
giz=[l.split() for l in open("harfiyen/src/main/assets/gizli.txt",encoding="utf-8")]
soz=set(open("harfiyen/src/main/assets/sozluk.txt",encoding="utf-8").read().split())
def renk(t,g):
    r=[2 if a==b else 0 for a,b in zip(t,g)]; k=[b for a,b in zip(t,g) if a!=b]
    for i,a in enumerate(t):
        if r[i]==0 and a in k: r[i]=1; k.remove(a)
    return r
sh("install","-r","harfiyen/build/outputs/apk/debug/harfiyen-debug.apk",t=180); sh("shell","settings","put","secure","immersive_mode_confirmations","confirmed"); sh("shell","settings","put","global","hide_error_dialogs","1"); sh("logcat","-c"); time.sleep(6)
sh("shell","am","start","-n",P+"/.MainActivity"); time.sleep(6); var("Harf çemberi"); cek("01-ana")
gun=int(sh("shell","date","+%s"))//86400; g=giz[1][(gun-20454)%len(giz[1])]; print("günün kelimesi",g)
bas("Günün kelimesi"); m=tuslar(); print("eksik tuş",[c for c in m if not m[c]])
yaz("kalem",m); x=agac(); print("TAMAM renk" if all((buy(c)+", "+["yok","yeri yanlış","yeri doğru"][r]) in x for c,r in zip("kalem",renk("kalem",g))) else "EKSIK renk", renk("kalem",g))
yaz("zzzzz",m); cek("02-gecersiz"); var("Sözlükte"); 
for _ in range(5): dok(m[">"],.1)
en=max((w for w in giz[1] if w!=g), key=lambda w:sum(renk(w,g))); yaz(en,m); yaz(g[:3],m,False); cek("03-gun")
sh("shell","am","force-stop",P); sh("shell","am","start","-n",P+"/.MainActivity"); time.sleep(4); var("Yarım kaldı"); bas("Günün kelimesi"); yaz(g,m); var("Kelime: "); cek("04-buldum"); sh("shell","input","keyevent","4"); time.sleep(1); var("1 gündür"); cek("05-ana2")
bas("Serbest"); bas("7 harf"); m=tuslar(); yaz("arkadaş",m); cek("06-serbest"); sh("shell","input","keyevent","4"); time.sleep(1)
# çember
bas("Harf çemberi"); cek("07-cember")
def cember(k,x):
    boş={}
    p=[]
    for c in k:
        y=yer(x,"Çember "+buy(c)); i=boş.get(c,0); boş[c]=i+1; p.append(y[i])
    c=[f"input motionevent DOWN {p[0][0]} {p[0][1]}"]
    for a,b in zip(p,p[1:]): c+=[f"input motionevent MOVE {a[0]+(b[0]-a[0])*i//4} {a[1]+(b[1]-a[1])*i//4}" for i in range(1,5)]
    sh("shell",";".join(c+[f"input motionevent UP {p[-1][0]} {p[-1][1]}"]))
for n,l in enumerate(open("harfiyen/src/main/assets/cember.txt",encoding="utf-8").read().split("\n")[:2]):
    p=l.split(); x=agac()
    for i,w in enumerate(p[1:]):
        cember(w.split(",")[0],x); time.sleep(.6)
        if i==1: cek(f"08-cember{n}")
    var("Bölüm bitti"); cek(f"09-bitti{n}"); bas("Sonraki bölüm")
bas("İpucu"); cek("10-ipucu"); sh("shell","input","keyevent","4"); time.sleep(1)
# yarış
class Hat:
    def __init__(s,k): s.k=k; s.f=k.makefile("r",encoding="utf-8",newline="\n"); s.h=[]; threading.Thread(target=s.oku,daemon=True).start()
    def oku(s):
        try:
            for l in s.f:
                l=l.rstrip("\n")
                if l=="P": s.yaz("P")
                else: s.h.append(l)
        except Exception as e: print("hat",e)
    def yaz(s,x): s.k.sendall((x+"\n").encode())
bas("Yarış"); cek("11-yaris"); bas("Yarış kur",3); cek("12-kuruldu"); sh("forward","tcp:47130","tcp:47130")
h=Hat(socket.create_connection(("127.0.0.1",47130))); h.yaz("G Eda"); time.sleep(2.5); print("gelen",h.h); k=[l for l in h.h if l[0]=="T"][-1].split("\t")[1]
h.yaz("R 01002"); h.yaz("R 21000"); m=tuslar(); yaz("kalem" if k!="kalem" else "kitap",m); cek("13-yaris"); yaz(k,m); var("Bu tur senin"); cek("14-tur"); print("gelen",h.h[-3:])
bas("Sonraki tur",2); h.yaz("R 22222"); var("Bu turu Eda aldı"); print("gelen",h.h[-1:]); h.k.shutdown(2); h.k.close(); var("ayrıldı")
v=socket.socket(); v.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1); v.bind(("0.0.0.0",47999)); v.listen(); gel=[]
def ev():
    c,_=v.accept(); q=Hat(c); gel.append(q); q.yaz("G Burak"); time.sleep(1); q.yaz("T 1\tdeniz")
    while True: time.sleep(3); q.yaz("P")
threading.Thread(target=ev,daemon=True).start()
sh("shell","input","keyevent","4"); time.sleep(1); bas("Yarış"); 
sh("shell","input","swipe","500","1900","500","700","300"); time.sleep(1); x=agac(); dok(bul("Adres, örnek",x),1); sh("shell","input","text","10.0.2.2:47999"); sh("shell","input","keyevent","111"); time.sleep(1); bas("Adresle katıl",3); var("1. tur"); m=tuslar(); yaz("deniz",m); print("konuk yolladı",gel[0].h if gel else None); gel[0].yaz("S 2\t0\t1"); var("Bu tur senin"); cek("15-konuk"); sh("shell","input","keyevent","4"); time.sleep(1)
bas("Kelimelerim"); cek("16-kelimeler"); sh("shell","input","keyevent","4"); time.sleep(1)
bas("Ayarlar"); cek("17-ayar"); bas("Gece"); sh("shell","input","keyevent","4"); time.sleep(1); bas("Günün kelimesi"); cek("18-gece"); sh("shell","input","keyevent","4"); time.sleep(1); bas("Harf çemberi"); cek("19-gece-cember")
l=sh("logcat","-d"); i=l.find("FATAL EXCEPTION"); print("ÇÖKME" if i>=0 else "çökme yok", l[i:i+2500] if i>=0 else "")
