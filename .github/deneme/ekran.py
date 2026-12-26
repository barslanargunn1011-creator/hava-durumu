import os
D=os.environ.get("D","/tmp/ekran")
import subprocess, time, re, sys, os
P="com.barslan.klavye"; os.makedirs(D,exist_ok=True); n=0
def sh(*a, **k): return subprocess.run(["adb","shell",*a],capture_output=True,text=True,**k).stdout
def cek(ad):
    global n; n+=1
    open(D+"/cokme.txt","w").write(sh("logcat","-d","-s","AndroidRuntime:E","ExpressiveKeyboard:*","DEBUG:*")[-30000:])
    open(f"{D}/{n:02d}-{ad}.png","wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)
def dok():
    for _ in range(4):
        sh("uiautomator","dump","/sdcard/u.xml"); t=sh("cat","/sdcard/u.xml")
        if "<node" in t: return t
        time.sleep(1)
    return ""
def bul(m):
    for x in re.finditer(r'<node [^>]*>',dok()):
        g=x.group(0)
        if re.search(r'(text|content-desc)="[^"]*'+m+'[^"]*"',g):
            b=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',g).group(1)))); return (b[0]+b[2])//2,(b[1]+b[3])//2
def tam(m):
    for x in re.finditer(r'<node [^>]*>',dok()):
        g=x.group(0)
        if f'text="{m}"' in g:
            b=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',g).group(1)))); return (b[0]+b[2])//2,(b[1]+b[3])//2
def tikla(m,dene=6):
    for i in range(dene):
        c=tam(m) or (None if m in ("Bitti","İleri","Klavye") else bul(m))
        if c: sh("input","tap",*map(str,c)); time.sleep(1.5); return True
        if i>1: sh("input","swipe","540","1500","540","800","300")
        time.sleep(1)
    print("YOK",m); return False
subprocess.run(["adb","install","-r",sys.argv[1]],check=True)
sh("settings","put","secure","show_ime_with_hard_keyboard","1")
sh("locale"); 
IME=P+"/com.expressive.keyboard.ComposeKeyboardService"
sh("logcat","-c"); G=subprocess.Popen(["adb","logcat","-v","time"],stdout=open(D+"/gunluk.txt","w"))
sh("am","start","-n",P+"/com.expressive.keyboard.MainActivity"); time.sleep(6); cek("karsilama")
W,H=map(int,re.search(r"(\d+)x(\d+)",sh("wm","size")).groups())
tikla("Geç"); time.sleep(2); cek("ayarlar")
sh("input","tap",str(int(W*.56)),str(int(H*.925))); time.sleep(1); cek("klavye-sekmesi")
tikla("Kısayollar ve"); time.sleep(1); cek("kisayollar"); sh("input","keyevent","4"); time.sleep(1)
tikla("Öneriler ve düzeltme"); time.sleep(1); cek("oneriler"); sh("input","keyevent","4"); time.sleep(1)
tikla("Diller"); time.sleep(1); cek("diller")
sh("input","keyevent","4"); time.sleep(1)
sh("input","tap",str(int(W*.3)),str(int(H*.925))); time.sleep(1); tikla("Temalar"); time.sleep(2); cek("temalar")
