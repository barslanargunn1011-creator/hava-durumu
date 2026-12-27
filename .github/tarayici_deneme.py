import subprocess, time, re, os
os.makedirs("ekran", exist_ok=True)
def sh(*a): return subprocess.run(["adb", *a], capture_output=True, text=True).stdout
def cek(ad): open(f"ekran/{ad}.png","wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)
def bas(t, s=2.0):
    for _ in range(3):
        sh("shell","uiautomator","dump","/sdcard/u.xml"); x = sh("shell","cat","/sdcard/u.xml")
        m = re.search(r'(?:text|content-desc)="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(t), x)
        if m:
            a,b,c,d = map(int, m.groups()); Y[t]=((a+c)//2,(b+d)//2); sh("shell","input","tap",str((a+c)//2),str((b+d)//2)); time.sleep(s); return True
        time.sleep(1.5)
    print("BULUNAMADI", t)
    if t in Y: sh("shell","input","tap",str(Y[t][0]),str(Y[t][1])); time.sleep(s)
    return False
Y={}
P="com.barslan.tarayici"
def ac(*e): sh("shell","am","start","-W","-n",f"{P}/.MainActivity",*e)
sh("install","-r","tarayici/build/outputs/apk/debug/tarayici-debug.apk"); sh("shell","cmd","uimode","night","no")
ac(); time.sleep(20); bas("Wait",1); bas("Menü"); bas("Ayarlar",3)
for _ in range(8):
    sh("shell","uiautomator","dump","/sdcard/u.xml")
    if "arama çubuğu ekle" in sh("shell","cat","/sdcard/u.xml"): break
    sh("shell","input","swipe","500","1800","500","1100","600"); time.sleep(1.5)
cek("20-ayar"); bas("Ana ekrana arama çubuğu ekle",4); cek("21-pencere"); 
bas("Add to home screen",3) or bas("Add automatically",3)
sh("shell","input","keyevent","3"); time.sleep(4); cek("22-widget"); sh("shell","input","swipe","900","1200","100","1200"); time.sleep(3); cek("23-widget2")
for e in ("ARA","ZEKA","SES"):
    ac("-a","com.barslan.tarayici."+e); time.sleep(4); cek("24-"+e); sh("shell","input","keyevent","4"); time.sleep(1); sh("shell","input","keyevent","4"); time.sleep(1)
ac(); time.sleep(2); bas("İkindi",5) or bas("Akşam",5) or bas("Yatsı",5); cek("25-namaz"); sh("shell","input","keyevent","4")
open("ekran/log.txt","w").write(sh("logcat","-d","-t","4000","AndroidRuntime:E","*:S"))
