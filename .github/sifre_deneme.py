import subprocess,time,re,hmac,hashlib,base64,struct,threading,http.server,os
P="com.barslan.sifre"; S="JBSWY3DPEHPK3PXP"
def sh(c,t=90):
    try: return subprocess.run(["adb","shell",c],capture_output=True,text=True,timeout=t).stdout
    except subprocess.TimeoutExpired: return ""
def kod(s,d=0):
    k=base64.b32decode(s+"="*(-len(s)%8)); h=hmac.new(k,struct.pack(">Q",int(time.time())//30+d),hashlib.sha1).digest(); o=h[-1]&15; return "%06d"%((struct.unpack(">I",h[o:o+4])[0]&0x7fffffff)%10**6)
def agac(n=0):
    sh("uiautomator dump /sdcard/u.xml"); x=sh("cat /sdcard/u.xml")
    if "responding" in x and n<6:
        q=bul("Wait",x)
        if q: dok(q,3)
        return agac(n+1)
    return x
def bul(t,x,son=False):
    l=re.findall(r'(?:text|content-desc)="[^"]*'+re.escape(t)+r'[^"]*"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
    if l: a,b,c,d=map(int,l[-1 if son else 0]); return (a+c)//2,(b+d)//2
def dok(p,s=1.5): sh(f"input tap {p[0]} {p[1]}"); time.sleep(s)
def bas(t,s=1.5,son=False):
    for _ in range(6):
        p=bul(t,agac(),son)
        if p: dok(p,s); return True
        time.sleep(1)
    print("EKSIK bulunamadı:",t); return False
def var(t,ad):
    for _ in range(8):
        x=agac()
        if any(q in x for q in (t if isinstance(t,list) else [t])): print("TAMAM",ad); return True
        time.sleep(1)
    print("EKSIK",ad,"|",re.findall(r'text="([^"]+)"',x)[:25]); return False
def alanlar(x): return [((int(a)+int(c))//2,(int(b)+int(d))//2) for a,b,c,d in re.findall(r'class="android.widget.EditText"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)]
for a in ("sifre","tarayici"): print(subprocess.run(["adb","install","-r",f"{a}/build/outputs/apk/debug/{a}-debug.apk"],capture_output=True,text=True).stdout.strip()[-20:])
sh("settings put global hide_error_dialogs 1"); time.sleep(6)
print("saat farkı", int(sh("date +%s"))-int(time.time()))
sh(f"am start -W -n {P}/.MainActivity"); time.sleep(4)
f=alanlar(agac()); dok(f[0],1); sh("input text denemesifresi1"); time.sleep(1); f=alanlar(agac()); dok(f[1],1); sh("input text denemesifresi1"); time.sleep(1); sh("input keyevent 111"); time.sleep(1); bas("Devam",8)
x=agac()
if "Ana şifreyi yaz" in x or "Parmak" in x: sh("input keyevent 4"); time.sleep(2)
var("Kodlar","kasa açıldı")
bas("Kodlar",2); var("İki adımlı giriş kodların burada","boş ekran")
sh(f"am start -a android.intent.action.VIEW -d 'otpauth://totp/Deneme:burak@x.com?secret={S}\\&issuer=Deneme' {P}"); time.sleep(3)
var("Kod eklensin mi?","bağlantı onay soruyor"); bas("Ekle",3,True)
x=agac(); k=[kod(S,-1),kod(S),kod(S,1)]; print("TAMAM kod doğru" if any(f"Kod {q}" in x for q in k) else "EKSIK kod yanlış", k, re.findall(r'content-desc="(Kod [^"]+)"',x))
# yeniden açılınca duruyor mu
sh(f"am force-stop {P}"); sh(f"am start -W -n {P}/.MainActivity"); time.sleep(4); x=agac()
if "Ana şifre" in x: f=alanlar(x); dok(f[0],1); sh("input text denemesifresi1"); sh("input keyevent 66"); time.sleep(8)
bas("Kodlar",2); var("Deneme","kapatıp açınca kod duruyor")
# siteyi yaz
x=agac(); m=re.search(r'content-desc="Kod \d+"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
w=int(re.search(r'(\d+)x',sh("wm size")).group(1)); b=(int(m.group(2))+int(m.group(4)))//2-40; dok((w-100,b),2); var("Site adresi","hesap ekranı"); f=alanlar(agac()); dok(f[1],1); sh("input text http://10.0.2.2:8000"); time.sleep(1); sh("input keyevent 111"); time.sleep(1)
for _ in range(4):
    if bul("Kaydet",agac()): break
    sh(f"input swipe {w//2} 1500 {w//2} 700 300"); time.sleep(1)
bas("Kaydet",3)
# resimden okutma ve kamera
subprocess.run(["adb","push",".github/kare.png","/sdcard/Download/kare.png"],capture_output=True); sh("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/kare.png")
bas("Kodlar",2); x=agac(); dok((w-100,bul("Kodlar",x)[1]),2)
bas("Karekodu okut",3); x=agac()
if "While using" in x or "Kullanırken" in x: bas("While using",4)
x=agac(); print("TAMAM kamera açıldı" if "çerçeveye getir" in x and "açılamadı" not in x else "EKSIK kamera", re.findall(r'text="([^"]+)"',x)[:8]); bas("Vazgeç",2)
x=agac()
if "Resimden okut" not in x: dok((w-100,bul("Kodlar",x)[1]),2)
bas("Resimden okut",4); x=agac()
if "kare.png" not in x: bas("Show roots",2); bas("Downloads",3)
bas("kare.png",5); var(["ali@y.com","Ornek"],"resimden okundu")
# sitede kendiliğinden doldurma
HTML=b'<html><meta name=viewport content="width=device-width"><body style="font-size:30px"><p>Giris</p><form><input id=k autocomplete="one-time-code" inputmode=numeric style="font-size:40px;width:90%" oninput="document.getElementById(\'s\').textContent=\'yazilan \'+this.value"></form><p id=s>bos</p></body></html>'
class H(http.server.BaseHTTPRequestHandler):
    def do_GET(s): s.send_response(200); s.send_header("Content-Type","text/html"); s.end_headers(); s.wfile.write(HTML)
    def log_message(s,*a): pass
threading.Thread(target=http.server.HTTPServer(("0.0.0.0",8000),H).serve_forever,daemon=True).start()
sh(f"settings put secure autofill_service {P}/.FillService"); time.sleep(1)
sh("am start -W -a android.intent.action.VIEW -d http://10.0.2.2:8000/ com.barslan.tarayici"); time.sleep(8); x=agac(); f=alanlar(x)
if not f: print("EKSIK sayfa açılmadı",re.findall(r'text="([^"]+)"',x)[:15])
else:
    dok(f[-1],4); x=agac(); p=bul("Kod: ",x)
    if not p: dok(f[-1],4); x=agac(); p=bul("Kod: ",x)
    subprocess.run("mkdir -p ekran; adb exec-out screencap -p > ekran/doldur.png",shell=True)
    # öneri ayrı bir pencerede olabilir
    if not p: w2=sh("dumpsys autofill | grep -iE 'com.barslan|dataset' | head -20"); print("öneri dökümde yok; autofill:",w2[:1500]); p=(f[-1][0],f[-1][1]+170)
    dok(p,3); k=[kod(S,-1),kod(S),kod(S,1)]; x=agac(); print("TAMAM site kodu doldu" if any("yazilan "+q in x for q in k) else "EKSIK site kodu dolmadı",re.findall(r'text="([^"]+)"',x)[:12])
l=subprocess.run(["adb","logcat","-b","crash","-d"],capture_output=True,text=True).stdout; print("ÇÖKME" if P in l else "çökme yok",l[:2500])
