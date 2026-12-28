import subprocess,time,re,os,threading,http.server
os.makedirs("ekran",exist_ok=True); P="com.barslan.tarayici"
def sh(c,t=60):
    try: return subprocess.run(["adb","shell",c],capture_output=True,text=True,timeout=t).stdout
    except subprocess.TimeoutExpired: return ""
def cek(a): open(f"ekran/{a}.png","wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)
B='<html><head><meta name=viewport content="width=device-width"></head><body style="font:20px sans-serif">'
S={"/kendi":B+'<p>Kendi dugmesi</p><video id=v src=/v.webm playsinline style="width:100%"></video><button style="font-size:40px" onclick="v.play()">oynat</button><br><br><button style="font-size:40px" onclick="v.requestFullscreen()">tam</button>',
"/yok":B+'<p>Dugmesiz oynatici</p><video id=v src=/v.webm playsinline style="width:100%"></video><button style="font-size:40px" onclick="v.play()">oynat</button>',
"/cerceve":B+'<p>Izinsiz cerceve</p><iframe src="http://127.0.0.1:8000/yok" style="width:100%;height:420px;border:0"></iframe>'}
class H(http.server.BaseHTTPRequestHandler):
    def do_GET(s):
        if s.path=="/v.webm":
            d=open(".github/vid/v.webm","rb").read(); r=s.headers.get("Range"); a,b=0,len(d)-1
            if r: m=re.match(r"bytes=(\d+)-(\d*)",r); a=int(m[1]); b=int(m[2]) if m[2] else b
            s.send_response(206 if r else 200); s.send_header("Content-Type","video/webm"); s.send_header("Accept-Ranges","bytes"); s.send_header("Content-Length",str(b-a+1))
            if r: s.send_header("Content-Range",f"bytes {a}-{b}/{len(d)}")
            s.end_headers()
            try: s.wfile.write(d[a:b+1])
            except Exception: pass
        else: x=S.get(s.path,"").encode(); s.send_response(200 if x else 404); s.send_header("Content-Type","text/html"); s.end_headers(); s.wfile.write(x)
    def log_message(s,*a): pass
threading.Thread(target=http.server.ThreadingHTTPServer(("0.0.0.0",8000),H).serve_forever,daemon=True).start()
print(subprocess.run(["adb","install","-r","tarayici/build/outputs/apk/debug/tarayici-debug.apk"],capture_output=True,text=True).stdout); subprocess.run(["adb","reverse","tcp:8000","tcp:8000"]); sh("settings put global hide_error_dialogs 1"); sh("settings put secure immersive_mode_confirmations confirmed"); time.sleep(6)
def agac(n=0):
    sh("uiautomator dump /sdcard/u.xml"); x=sh("cat /sdcard/u.xml")
    if "responding" in x and n<6:
        m=re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
        if m: a,b,c,d=map(int,m.groups()); sh(f"input tap {(a+c)//2} {(b+d)//2}"); time.sleep(2)
        return agac(n+1)
    return x
def bul(t,x):
    m=re.search(r'(?:text|content-desc)="'+re.escape(t)+r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
    if m: a,b,c,d=map(int,m.groups()); return (a+c)//2,(b+d)//2
def dok(p,s=1): sh(f"input tap {p[0]} {p[1]}"); time.sleep(s)

from PIL import Image, ImageChops
import io
def kare():
    return Image.open(io.BytesIO(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)).convert("RGB")
def pip():
    x=sh("dumpsys activity activities"); m=re.search(r"mWindowingMode=pinned|windowingMode=pinned|mode=pinned",x); return bool(m)
def kutu():
    x=sh("dumpsys activity activities")
    for z in x.splitlines():
        if "pinned" in z:
            m=re.search(r"mBounds=Rect\((\d+), (\d+) - (\d+), (\d+)\)",z)
            if m: return tuple(map(int,m.groups()))
def hareket(b):
    a=kare().crop(b); time.sleep(1.5); c=kare().crop(b); d=ImageChops.difference(a,c).convert("L").point(lambda q:255 if q>40 else 0); h=d.histogram()[255]; print("fark",h,"/",a.size[0]*a.size[1]); return h>300
def say(k,ad): print("TAMAM" if k else "EKSIK",ad)
def ac(ad):
    sh("rm -f /sdcard/u.xml"); sh(f"am start -W -a android.intent.action.VIEW -d http://localhost:8000/{ad} {P}"); time.sleep(9)
    for _ in range(4):
        x=agac(); o=bul("oynat",x)
        if o: return o
        time.sleep(5)
for ad in ("yok","cerceve","kendi"):
    o=ac(ad)
    if not o: say(False,ad+" sayfa"); cek(ad+"-hata"); continue
    if ad=="yok":
        sh("input keyevent 3"); time.sleep(3); say(not pip(),"video oynamıyorken pencere yok"); sh(f"monkey -p {P} -c android.intent.category.LAUNCHER 1"); time.sleep(3)
    dok(o,3)
    if ad=="kendi":
        t=bul("tam",agac()); dok(t,4); cek("kendi-tam")
    sh("input keyevent 3"); time.sleep(5); b=kutu(); print(ad,"kutu",b); say(pip(),ad+" küçük pencere"); cek(ad+"-1")
    if b:
        say(hareket(b),ad+" oynuyor")
        dok(((b[0]+b[2])//2,(b[1]+b[3])//2),1); cek(ad+"-2")
        if ad=="yok":
            time.sleep(6); mx,my=(b[0]+b[2])//2,(b[1]+b[3])//2
            def dugme(): sh(f"input tap {mx} {my}; sleep 1.2; input tap {mx} {b[3]-70}"); time.sleep(1); cek("yok-dugme%d"%int(time.time()%1000)); time.sleep(7); print("pencere",kutu())
            dugme(); say(not hareket(b) and pip(),"duraklat düğmesi"); dugme(); say(hareket(b),"oynat düğmesi")
            subprocess.run(["adb","root"]); time.sleep(5); subprocess.run(["adb","reverse","tcp:8000","tcp:8000"])
            y=f"am broadcast -a com.barslan.tarayici.KUCUK_DUGME -p {P}"
            print(sh(y)); time.sleep(3); say(not hareket(b) and pip(),"duraklat komutu"); sh(y); time.sleep(3); say(hareket(b),"oynat komutu")
        if ad=="kendi":
            time.sleep(5); dok(((b[0]+b[2])//2,(b[1]+b[3])//2),1); dok((b[2]-62,b[1]+62),3); say(not pip(),"çarpı kapattı")
            sh(f"am start -n {P}/.MainActivity"); time.sleep(3); say(not hareket((0,300,1080,1200)),"kapatınca video durdu")
    sh(f"am start -n {P}/.MainActivity"); time.sleep(4); say(not pip(),ad+" geri büyüdü"); cek(ad+"-3")
    if ad=="kendi": sh("input keyevent 4"); time.sleep(3); cek("kendi-4")
l=subprocess.run(["adb","logcat","-b","crash","-d"],capture_output=True,text=True).stdout; print("ÇÖKME" if P in l else "çökme yok",l[:2500])
