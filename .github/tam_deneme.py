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
def tamMi(): return "Adresi kopyala" not in (x:=agac()) and 'content-desc="Yenile"' not in x and 'content-desc="Menü"' not in x
for ad in ("kendi","yok","cerceve","yok","kendi","yok"):
    subprocess.run(["adb","shell","rm -f /sdcard/u.xml"]); sh(f"am start -W -a android.intent.action.VIEW -d http://localhost:8000/{ad} {P}"); time.sleep(9); x=agac(); o=bul("oynat",x)
    if not o: time.sleep(12); x=agac(); o=bul("oynat",x)
    if not o: print("EKSIK",ad,"oynat yok",re.findall(r'text="([^"]+)"',x)[:10]); cek(ad+"-hata"); continue
    dok(o,1.2); cek(ad+"-1")
    if ad=="kendi": t=bul("tam",x); dok(t,3)
    else:
        W=int(re.search(r'(\d+)x',sh("wm size")).group(1)); dok((W//2,o[1]-90-int(W*.28)),3)
    time.sleep(3); t=tamMi(); cek(ad+"-2"); print("TAMAM" if t else "EKSIK",ad,"tam ekran"); 
    sh("input keyevent 4"); time.sleep(3); x=agac(); print("TAMAM" if 'content-desc="Yenile"' in x or 'content-desc="Durdur"' in x else "EKSIK",ad,"geri tuşuyla çıktı"); cek(ad+"-3")
g=subprocess.run(["adb","logcat","-d","-b","all"],capture_output=True,text=True,errors="replace").stdout
for z in g.splitlines():
    if P in z and re.search(r"ANR|am_kill|am_proc_died|has died|Killing|am_crash|Force finishing|am_proc_start|moveTaskToBack|wm_finish",z): print("OLAY",z[:260])
l=subprocess.run(["adb","logcat","-b","crash","-d"],capture_output=True,text=True).stdout; print("ÇÖKME" if P in l else "çökme yok",l[:2000])
