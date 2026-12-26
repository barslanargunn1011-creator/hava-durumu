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
IME=P+"/com.expressive.keyboard.ComposeKeyboardService"
sh("pm","disable-user","--user","0","com.google.android.inputmethod.latin")
sh("ime","enable",IME); sh("ime","set",IME); time.sleep(2)
tikla("Geç"); time.sleep(2)
import zipfile
def zz(ad,ic,met):
    with zipfile.ZipFile("/tmp/"+ad,"w") as z: z.writestr(ic,met)
    subprocess.run(["adb","push","/tmp/"+ad,"/sdcard/Download/"+ad])
zz("PersonalDictionary.zip","dictionary.txt","# Gboard Dictionary version:1\n# Gboard Dictionary format:shortcut\tword\tlanguage_tag\nslm\tSelamlar nasılsınız\ttr-TR\n\tkuzucum\ttr-TR\n\tpaşam\ttr-TR\n")
zz("sohbet.zip","WhatsApp.txt","".join(f"26.12.2026 15:{i:02d} - {k}: {m}\n" for i in range(9) for k,m in (("Burak","la kanka napıyon halısaha var"),("Ali","iyi"))))
sh("content","call","--uri","content://media","--method","scan_volume","--arg","external_primary"); time.sleep(4)
for ad in ("PersonalDictionary.zip","sohbet.zip"):
    r=sh("content","query","--uri","content://media/external/file","--projection","_id:_display_name","--where","\"_display_name='"+ad+"'\""); print(r)
    k=re.search(r"_id=(\d+)",r)
    if not k: print("YOK dosya",ad); continue
    print(sh("am","start","-a","android.intent.action.SEND","-d","content://media/external/file/"+k.group(1),"-t","application/zip","--eu","android.intent.extra.STREAM","content://media/external/file/"+k.group(1),"--grant-read-uri-permission","-n",P+"/com.expressive.keyboard.MainActivity")); time.sleep(2); cek("getir")
    if ad=="sohbet.zip": tikla("Burak \\("); time.sleep(.3); cek("ogrendi")
sh("input","swipe","540","1700","540","700","400"); time.sleep(1); cek("kelimeler")

print("DENEME launcher:",sh("cmd","package","query-activities","--brief","-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER").count(P))
print("DENEME info:",sh("cmd","package","query-activities","--brief","-a","android.intent.action.MAIN","-c","android.intent.category.INFO").count(P))
sh("input","keyevent","3"); time.sleep(2); sh("input","swipe","540","1900","540","500","250"); time.sleep(3); cek("cekmece"); print("DENEME cekmecede Klavye:",tam("Klavye"))
sh("am","start","-a","android.settings.APP_SEARCH_SETTINGS"); time.sleep(5); cek("arama")
v=(str(int(.169*W)),str(int(.921*H)))
sh("input","tap",*v); time.sleep(1); cek("virgul")
sh("input","swipe",*v,*v,"900"); time.sleep(4); cek("ayarlar")
