import subprocess, time, glob, re, os
os.makedirs("ekran", exist_ok=True)
def sh(*a, t=90):
    try: return subprocess.run(["adb", *a], capture_output=True, text=True, timeout=t).stdout
    except subprocess.TimeoutExpired: return ""
def cek(ad): open(f"ekran/{ad}.png","wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)
def tus(k,s=.6): sh("shell","input","keyevent",str(k)); time.sleep(s)
def bas(t,s=3):
    sh("shell","uiautomator","dump","/sdcard/u.xml"); x=sh("shell","cat","/sdcard/u.xml"); m=re.search(r'(?:text|content-desc)="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%re.escape(t),x)
    if not m: print("BULUNAMADI",t); return False
    a,b,c,d=map(int,m.groups()); sh("shell","input","tap",str((a+c)//2),str((b+d)//2)); time.sleep(s); return True
P="com.barslan.anaekran"
sh("shell","settings","put","global","hide_error_dialogs","1"); sh("shell","settings","put","secure","immersive_mode_confirmations","confirmed"); sh("shell","settings","put","system","accelerometer_rotation","0"); sh("shell","wm","size","1920x1080"); sh("shell","wm","density","320"); time.sleep(3)
sh("install","-r","-g",glob.glob("tv/build/outputs/apk/release/*.apk")[0],t=300)
def ac(): sh("shell","am","start","-W","-n",P+"/com.barslan.tv.MainActivity"); time.sleep(6)
ac(); time.sleep(6); cek("1-ana")
for i in range(3): tus(20)
cek("2-ana-alt")
bas("Tüm uygulamalar"); cek("3-uygulamalar"); tus(4,2); ac(); bas("Dosya aktarımı"); cek("4-dosyalar"); tus(4,2); ac()
for i in range(8):
    if bas("Ayarlar"): break
    tus(20); [tus(22,.2) for _ in range(6)]
cek("5-ayarlar"); [tus(20,.3) for _ in range(5)]; tus(22,1); [tus(20,.3) for _ in range(12)]; cek("6-simge")
tus(21,1); [tus(19,.3) for _ in range(12)]; [tus(20,.4) for _ in range(10)]; time.sleep(8); cek("7-guncelleme"); tus(22,1.5); cek("8-guncelleme2")
sh("install","-r","-g",glob.glob("tvtarayici/build/outputs/apk/debug/*.apk")[0],t=300); sh("shell","am","start","-W","-n","com.barslan.tvtarayici/.UpdateCover"); time.sleep(4); cek("9-surerken")
print("ÇÖKME:", sh("logcat","-d","-b","crash")[-3000:] or "yok")
