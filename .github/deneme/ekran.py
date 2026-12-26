import subprocess, time, re, sys, os
P="com.barslan.klavye"; os.makedirs("/tmp/ekran",exist_ok=True); n=0
def sh(*a, **k): return subprocess.run(["adb","shell",*a],capture_output=True,text=True,**k).stdout
def cek(ad):
    global n; n+=1
    open("/tmp/ekran/cokme.txt","w").write(sh("logcat","-d","-s","AndroidRuntime:E","ExpressiveKeyboard:*","DEBUG:*")[-30000:])
    open(f"/tmp/ekran/{n:02d}-{ad}.png","wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)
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
sh("logcat","-c")
sh("am","start","-n",P+"/com.expressive.keyboard.MainActivity"); time.sleep(6); cek("karsilama")
tikla("Başla"); cek("ac")
sh("pm","disable-user","--user","0","com.google.android.inputmethod.latin")
for _ in range(5):
    print(sh("ime","enable",IME),sh("ime","set",IME)); time.sleep(2)
    s=sh("settings","get","secure","default_input_method").strip(); print("IME",s)
    if "klavye" in s: break
for ad in ("tema","ozellik","bitti"):
    tikla("İleri"); time.sleep(1); cek(ad)
tikla("Bir şey yaz"); time.sleep(3); cek("klavye")
def tuslar():  # klavye alanı: erişilebilirlikten tuş yeri alınamazsa QWERTY oranlarıyla
    w,h=map(int,re.search(r'(\d+)x(\d+)',sh("wm","size")).groups()); return w,h
W,H=tuslar(); open("/tmp/ekran/boyut.txt","w").write(f"{W}x{H}\n"+sh("dumpsys","window","InputMethod")[:4000]+dok()[:20000])
SAT=[("qwertyuıopğü",0),("asdfghjklşi",1),("zxcvbnmöç",2)]
def yer(c,alt,sy):
    for s,r in SAT:
        if c in s:
            k=len(s); i=s.index(c)
            tw=W/12 if r<2 else W/12
            x0=(W-tw*k)/2; return int(x0+tw*(i+.5)),int(alt+sy*(r+.5))
if len(sys.argv)>2:
    alt,sy=float(sys.argv[2])*H,float(sys.argv[3])*H
    def yaz(s):
        for c in s:
            if c==" ": sh("input","tap",str(int(W*.58)),str(int(alt+sy*3.5)))
            else: sh("input","tap",*map(str,yer(c,alt,sy)))
            time.sleep(.12)
    yaz("mer"); time.sleep(1); cek("oneri"); yaz("haba"); yaz(" "); yaz("nasilsin"); time.sleep(1); cek("duzelt"); yaz(" "); time.sleep(1); cek("sonraki")
    yaz("meet"); time.sleep(1); cek("cokludil"); yaz(" ")
sh("cmd","uimode","night","yes"); time.sleep(4); sh("input","tap",str(W//2),str(int(.521*H))); time.sleep(3); cek("koyu")
def dok2(x,y): sh("input","tap",str(int(x*W)),str(int(y*H))); time.sleep(1.5)
dok2(.082,.566); cek("menu")
sh("input","swipe","900","1700","150","1700","200"); time.sleep(1); cek("menu2")
dok2(.872,.916); cek("duzenle")
sh("input","draganddrop",str(int(.25*W)),str(int(.62*H)),str(int(.75*W)),str(int(.68*H)),"2500"); time.sleep(1); cek("tasindi")
dok2(.45,.62); cek("kaldirildi"); dok2(.872,.916); cek("menu3")
sh("cmd","uimode","night","no"); time.sleep(3)
for c in ("theme","KISAYOL"): pass
sh("am","force-stop",P); time.sleep(1); sh("am","start","-n",P+"/com.expressive.keyboard.MainActivity"); time.sleep(5)
tikla("Geç"); time.sleep(2); cek("ayarlar")
sh("input","tap",str(int(W*.56)),str(int(H*.925))); time.sleep(1); cek("klavye-sekmesi")
tikla("Kısayollar ve"); time.sleep(1); cek("kisayollar"); sh("input","keyevent","4"); time.sleep(1)
tikla("Öneriler ve düzeltme"); time.sleep(1); cek("oneriler"); sh("input","keyevent","4"); time.sleep(1)
tikla("Diller"); time.sleep(1); cek("diller")
