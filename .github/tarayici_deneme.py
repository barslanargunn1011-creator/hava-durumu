import subprocess, time, re, os
os.makedirs("ekran", exist_ok=True)
def sh(*a): return subprocess.run(["adb", *a], capture_output=True, text=True).stdout
def cek(ad): open(f"ekran/{ad}.png","wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)
def bas(t, s=2.0):
    for _ in range(3):
        sh("shell","uiautomator","dump","/sdcard/u.xml"); x = sh("shell","cat","/sdcard/u.xml")
        m = re.search(r'(?:text|content-desc)="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(t), x)
        if m:
            a,b,c,d = map(int, m.groups()); sh("shell","input","tap",str((a+c)//2),str((b+d)//2)); time.sleep(s); return True
        time.sleep(1.5)
    print("BULUNAMADI", t); return False
P="com.barslan.tarayici"
def ac(*e): sh("shell","am","start","-W","-n",f"{P}/.MainActivity",*e)
sh("install","-r","tarayici/build/outputs/apk/debug/tarayici-debug.apk"); sh("shell","cmd","uimode","night","no")
ac(); time.sleep(14); cek("01-ana")
for t,n,s in [("Ankara","02-hava",4),("Haberler","03-haber",9),("Araçlar","04-arac",2),("Afet","05-afet",7),("R. Gazete","06-gazete",7)]:
    bas(t,s); cek(n); sh("shell","input","keyevent","4"); time.sleep(1.5)
bas("Araçlar"); bas("Aylık brüt maaş (₺)"); sh("shell","input","text","100000"); time.sleep(2); cek("07-maas"); sh("shell","input","keyevent","4"); bas("Döviz",5); cek("08-doviz"); sh("shell","input","keyevent","4"); time.sleep(1.5)
bas("Ara",2); sh("shell","input","text","100%sdolar"); time.sleep(5); cek("09-dolar"); sh("shell","input","keyevent","4"); sh("shell","input","keyevent","4"); time.sleep(1)
ac("-a","android.intent.action.VIEW","-d","https://tr.wikipedia.org/wiki/Ankara"); time.sleep(14); cek("10-site")
bas("Menü"); cek("11-menu"); sh("shell","input","keyevent","4"); time.sleep(1); 
ac("-a","com.barslan.tarayici.YENI"); time.sleep(3); sh("shell","input","swipe","500","1800","500","900"); time.sleep(1); cek("12-ana-alt")
x=re.search(r'text="(\d+)"[^>]*bounds="\[(8|9)', sh("shell","cat","/sdcard/u.xml")); sh("shell","input","tap","860","205"); time.sleep(3); cek("13-sekme"); sh("shell","input","keyevent","4")
sh("shell","cmd","uimode","night","yes"); time.sleep(4); sh("shell","input","swipe","500","900","500","1900"); time.sleep(1); cek("14-gece")
bas("Menü"); cek("15-gece-menu"); sh("shell","input","keyevent","4"); time.sleep(1); bas("Haberler",7); cek("16-gece-haber"); sh("shell","input","keyevent","4"); time.sleep(1)
for t,n in [("Süper Lig","17-mac")]:
    bas(t,5); cek(n); sh("shell","input","keyevent","4"); time.sleep(1)
ac("-a","com.barslan.tarayici.GIZLI"); time.sleep(3); cek("18-gizli")
open("ekran/log.txt","w").write(sh("logcat","-d","-t","4000","AndroidRuntime:E","*:S")); print(open("ekran/log.txt").read()[-3000:])
