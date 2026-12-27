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
def taslar(x): return [((int(a)+int(c))//2,(int(b)+int(d))//2,n) for n,a,b,c,d in re.findall(r'content-desc="((?:Okey, )?(?:Kırmızı|Siyah|Mavi|Sarı) \d+|Sahte okey)(?:, işlek)?"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)]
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
sh("shell","am","start","-n",P+"/.MainActivity"); time.sleep(6); var("101 Okey")
def yukle(e):
    sh("shell","am","force-stop",P); f='<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="cihaz">abc</string><int name="hiz" value="2" /><string name="oyun">%s</string></map>'%e.replace("\t","&#9;")
    open("p.xml","w").write(f); sh("push","p.xml","/data/local/tmp/p.xml"); sh("shell",f"run-as {P} cp /data/local/tmp/p.xml /data/data/{P}/shared_prefs/okey.xml")
    sh("shell","am","start","-n",P+"/.MainActivity"); time.sleep(4); bas("Devam et",3)
E=open(".github/okey_eller.txt").read().split("\n"); 
yukle(E[0]); cek("20-acilacak"); x=agac(); print("el",len(taslar(x))); dok(bul("Elini aç",x),1.5); cek("21-acildi"); x=agac(); n=len(taslar(x)); print("TAMAM açıldı" if n<20 else "EKSIK açılmadı",n)
# işle: her taşı yerdeki perlerin üstüne tek tek dene
import json
w,h=2400,1080
o=0
for X in range(560,1500,60):
    for Y in (210,290,370,450):
        if o>=1: break
        x=agac() if (X,Y)==(560,210) else x
        t=taslar(x)
        for q in t[-8:]:
            sh("shell","input","swipe",str(q[0]),str(q[1]),str(X),str(Y),"160"); time.sleep(.25)
        x=agac(); k=len(taslar(x))
        if k<n: o+=1; print("TAMAM taş işlendi",n,"->",k)
cek("22-islendi"); print("işlenen",o)
yukle(E[1]); cek("23-bitecek"); bas("Eli bitir",2.5); var("bitti"); cek("24-bitti"); bas("Sonraki el",3); var("Deste"); sh("shell","input","keyevent","4"); time.sleep(1); bas("Çık",3)
l=sh("logcat","-d"); i=l.find("FATAL EXCEPTION"); print("ÇÖKME" if i>=0 else "çökme yok", l[i:i+2500] if i>=0 else "")
