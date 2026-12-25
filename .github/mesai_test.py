import subprocess as S,time,re,os,json,datetime,xml.etree.ElementTree as X
def sh(c): return S.run("adb shell "+c,shell=True,capture_output=True,text=True).stdout
P="com.barslan.mesai"; os.makedirs("shots",exist_ok=True); n=[0]
def shot(t): time.sleep(1.5); n[0]+=1; open(f"shots/{n[0]:02d}-{t}.png","wb").write(S.run("adb exec-out screencap -p",shell=True,capture_output=True).stdout)
def dump():
    sh("uiautomator dump /sdcard/u.xml"); s=sh("cat /sdcard/u.xml")
    try: return list(X.fromstring(s[s.index("<?xml"):]).iter("node"))
    except Exception: return []
def nav(t):
    for e in dump():
        a=list(map(int,re.findall(r"\d+",e.get("bounds") or "")))
        if t in (e.get("text"),e.get("content-desc")) and a[1]>1950: sh(f"input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}"); time.sleep(1.5); return
    print("NAV YOK",t)
def tap(t,exact=True):
    for _ in range(6):
        for e in dump():
            v=(e.get("text"),e.get("content-desc"))
            if t in v if exact else any(t in (q or "") for q in v):
                a=list(map(int,re.findall(r"\d+",e.get("bounds"))))
                if (a[1]+a[3])//2>1920 or (a[1]+a[3])//2<100: continue
                time.sleep(.3); sh(f"input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}"); time.sleep(1.5); return True
        sh("input swipe 500 1500 500 900 300"); time.sleep(.8)
    print("BULUNAMADI",t); return False
def down(): sh("input swipe 500 1700 500 500 400"); time.sleep(.6)
S.run("adb install -r -g mesai/build/outputs/apk/debug/mesai-debug.apk",shell=True,check=True)
sh("settings put global window_animation_scale 0"); sh("logcat -c")
sh(f"am start -W -n {P}/.MainActivity"); time.sleep(5); shot("bos")
t=datetime.date.today(); ep=lambda d:(d-datetime.date(1970,1,1)).days
B=dict(o=0,t=-1,f=-1,e=-1,l="",lm=0,s="",n="",x=[])
D={}
for i,h in [(1,120),(3,150),(4,480),(8,180),(11,60),(12,480)]:
    D[str(ep(t.replace(day=min(28,i+1))))]={**B,"o":h}
D[str(ep(t.replace(day=21)))]={**B,"l":"U"}; D[str(ep(t.replace(day=22)))]={**B,"l":"Y"}
D[str(ep(t.replace(day=17)))]={**B,"x":[{"c":"Yol","a":180.5}],"n":"Müşteri"}
for m in range(1,t.month): D[str(ep(t.replace(month=m,day=10)))]={**B,"o":300+m*137%900}
st=dict(salary=60000,net=True,hoursMonth=225,start=ep(datetime.date(2021,3,1)),left=9,leftOn=ep(t.replace(day=1)))
esc=lambda j:json.dumps(j,ensure_ascii=False).replace("&","&amp;").replace('"',"&quot;")
open("m.xml","w").write(f'<?xml version="1.0" encoding="utf-8"?><map><string name="days">{esc(D)}</string><string name="settings">{esc(st)}</string></map>')
sh(f"am force-stop {P}"); S.run("adb push m.xml /data/local/tmp/m.xml",shell=True); sh("chmod 644 /data/local/tmp/m.xml")
sh(f"run-as {P} mkdir -p shared_prefs"); sh(f"run-as {P} cp /data/local/tmp/m.xml shared_prefs/mesai.xml")
sh(f"am start -W -n {P}/.MainActivity"); time.sleep(4); shot("takvim"); down(); shot("takvim-alt")
sh("input swipe 500 500 500 2000 200"); time.sleep(1); tap("15"); shot("gun"); tap("3 sa"); shot("gun-3sa"); down(); shot("gun-alt"); sh("input keyevent 4"); time.sleep(1)
for a in ["Sayaç","Vardiya düzeni","Giderler","Kayıt listesi"]:
    tap(a); shot(a.split()[0])
    if a=="Sayaç": tap("Mesaiyi başlat"); time.sleep(3); shot("sayac-calisiyor"); tap("Bitir ve kaydet")
    if a.startswith("Vardiya"): tap("2 gündüz, 2 akşam, 2 gece, 2 tatil"); tap("Kaydet"); shot("vardiyali")
    else: tap("Geri")
nav("İzin"); shot("izin"); down(); shot("izin-alt")
nav("Rapor"); shot("rapor"); tap("PDF"); shot("pdf"); sh("input keyevent 4"); time.sleep(1); print(sh("dumpsys activity activities | grep -m1 ResumedActivity")); down(); shot("rapor-alt")
sh("input swipe 500 500 500 2000 200"); time.sleep(1); tap("Excel"); shot("excel"); sh("input keyevent 4"); time.sleep(1)
S.run(f"adb exec-out run-as {P} sh -c 'cd cache/rapor; cat *.pdf' > shots/r.pdf; adb exec-out run-as {P} sh -c 'cd cache/rapor; cat *.csv' > shots/r.csv",shell=True)
nav("Hesapla"); shot("hesapla")
for a in ["Mesai ücreti","Zam hesabı","Brütten nete","Netten brüte","Kıdem ve ihbar","İşsizlik maaşı","Rapor parası","Kısa çalışma","Asgari ücret ve vergi","Resmî tatiller","İzin ve ihbar süreleri","Sorular"]:
    sh("input swipe 500 700 500 1900 200"); time.sleep(.5); tap(a); shot(a.replace(" ","-")); tap("Geri")
nav("Ayarlar"); shot("ayarlar"); down(); shot("ayarlar-2"); down(); down(); shot("ayarlar-3")
open("shots/log.txt","w").write(sh("logcat -d -s AndroidRuntime:E")); print(open("shots/log.txt").read())
