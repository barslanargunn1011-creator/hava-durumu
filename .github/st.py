import subprocess as S,time,re,os,json,datetime,xml.etree.ElementTree as X
def sh(c): return S.run("adb shell "+c,shell=True,capture_output=True,text=True).stdout
P="com.barslan.mesai"; os.makedirs("shots",exist_ok=True)
def shot(t): time.sleep(2); open(f"shots/{t}.png","wb").write(S.run("adb exec-out screencap -p",shell=True,capture_output=True).stdout)
def tap(t):
    for _ in range(5):
        sh("uiautomator dump /sdcard/u.xml"); s=sh("cat /sdcard/u.xml")
        for e in X.fromstring(s[s.index("<?xml"):]).iter("node"):
            if t in (e.get("text"),e.get("content-desc")):
                a=list(map(int,re.findall(r"\d+",e.get("bounds")))); sh(f"input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}"); time.sleep(1.5); return
        time.sleep(1)
    print("BULUNAMADI",t)
S.run("adb install -r -g mesai/build/outputs/apk/debug/mesai-debug.apk",shell=True,check=True)
t=datetime.date.today(); ep=lambda d:(d-datetime.date(1970,1,1)).days
D={str(ep(t.replace(day=k))):{"o":m,"t":-1,"f":-1,"e":-1,"l":l} for k,m,l in [(5,480,""),(12,480,""),(13,120,""),(21,0,"U")]}
esc=lambda j:json.dumps(j).replace('"',"&quot;")
def run(net,tag):
    open("m.xml","w").write(f'<?xml version="1.0" encoding="utf-8"?><map><string name="days">{esc(D)}</string><string name="settings">{esc(dict(net=net))}</string></map>')
    sh(f"am force-stop {P}"); S.run("adb push m.xml /data/local/tmp/m.xml",shell=True); sh("chmod 644 /data/local/tmp/m.xml"); sh(f"run-as {P} mkdir -p shared_prefs"); sh(f"run-as {P} cp /data/local/tmp/m.xml shared_prefs/mesai.xml")
    sh(f"am start -W -n {P}/.MainActivity"); time.sleep(4); shot(tag+"1")
run(True,"1ilk"); tap("Hesapla"); tap("Mesai ücreti"); shot("2bos"); tap("Aylık maaş (₺)"); sh("input text 60000"); sh("input keyevent 4"); shot("3yazildi")
sh(f"am force-stop {P}"); sh(f"am start -W -n {P}/.MainActivity"); time.sleep(4); shot("4yeniden"); tap("Hesapla"); tap("Mesai ücreti"); shot("5kayitli"); sh("input swipe 500 1700 500 700 300"); shot("6alt"); tap("Önceki ay"); shot("7onceki")
tap("Geri"); shot("8hesap"); tap("Takvim"); shot("9a"); sh("input swipe 500 1700 500 500 400"); shot("9b"); sh("input swipe 500 1700 500 300 400"); shot("9c"); tap("İzin"); shot("9d"); tap("Rapor"); shot("9e"); tap("Ayarlar"); shot("9f"); tap("Takvim"); tap("15"); shot("9g")
print(sh("logcat -d -s AndroidRuntime:E"))
