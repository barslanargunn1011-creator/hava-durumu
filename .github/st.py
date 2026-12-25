import subprocess as S,time,re,os,xml.etree.ElementTree as X
def sh(c): return S.run("adb shell "+c,shell=True,capture_output=True,text=True).stdout
P="com.barslan.dosyalar"; os.makedirs("shots",exist_ok=True); out=open("shots/log.txt","w")
def shot(t): time.sleep(2); open(f"shots/{t}.png","wb").write(S.run("adb exec-out screencap -p",shell=True,capture_output=True).stdout)
def nodes():
    sh("uiautomator dump /sdcard/u.xml"); s=sh("cat /sdcard/u.xml"); return list(X.fromstring(s[s.index("<?xml"):]).iter("node"))
def texts(t): print(t,[e.get("text") for e in nodes() if e.get("text")],file=out,flush=True)
def tap(t):
    for _ in range(5):
        for e in nodes():
            if t==e.get("text"):
                a=list(map(int,re.findall(r"\d+",e.get("bounds")))); sh(f"input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}"); time.sleep(2); return
        time.sleep(1)
    print("BULUNAMADI",t,file=out,flush=True)
S.run("adb install -r -g dosya/build/outputs/apk/debug/dosya-debug.apk",shell=True,check=True)
sh(f"appops set {P} MANAGE_EXTERNAL_STORAGE allow"); sh("mkdir -p /sdcard/Download/Deneme")
sh(f"am start -W -n {P}/.MainActivity"); time.sleep(6)
w,h=map(int,re.findall(r"(\d+)x(\d+)",sh("wm size"))[0])
def swipe(): sh(f"input swipe {int(w*.85)} {int(h*.6)} {int(w*.15)} {int(h*.6)} 250"); time.sleep(2)
back=lambda:(sh("input keyevent 4"),time.sleep(2))
shot("1"); texts("ozet"); swipe(); shot("2"); texts("araclar"); swipe(); shot("3"); texts("klasorler")
tap("Download"); shot("4"); texts("Download"); back(); texts("geri->klasorler"); back(); texts("geri->ozet")
tap("Araçlar"); texts("sekme->araclar"); tap("Kategoriler"); texts("kategoriler"); tap("Depolama"); shot("5"); texts("depolama")
print(sh("logcat -d -s AndroidRuntime:E"),file=out); out.close()
