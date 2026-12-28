import subprocess as sp,time,re,os,traceback
os.makedirs('ekran',exist_ok=True); PK='com.barslan.macskor'; n=[0]
def sh(c,t=60):
    try: return sp.run(['adb','shell',c],capture_output=True,text=True,timeout=t).stdout
    except Exception as e: return ''
def ek(a):
    n[0]+=1; open(f'ekran/{n[0]:02d}_{a}.png','wb').write(sp.run(['adb','exec-out','screencap','-p'],capture_output=True,timeout=60).stdout)
def agac():
    for _ in range(4):
        sh('uiautomator dump /sdcard/u.xml'); x=sh('cat /sdcard/u.xml')
        if "isn't responding" in x:
            m=re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x); m and sh(f'input tap {(int(m[1])+int(m[3]))//2} {(int(m[2])+int(m[4]))//2}'); time.sleep(2); continue
        if x: return x
        time.sleep(1)
    return ''
def bul(t,x=None,son=False,tam=True):
    x=x or agac(); l=re.findall(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x); l=[a for a in l if (a[0]==t if tam else t in a[0])]
    if not l: return None
    a=l[-1 if son else 0]; return (int(a[1])+int(a[3]))//2,(int(a[2])+int(a[4]))//2
def bas(t,**k):
    for _ in range(3):
        p=bul(t,**k)
        if p: sh(f'input tap {p[0]} {p[1]}'); time.sleep(2.5); return True
        time.sleep(2)
    print('EKSIK dugme',t); return False
def bak(ad,*t):
    x=''
    for _ in range(5):
        x=agac(); e=[a for a in t if a not in x]
        if not e: print('TAMAM',ad); return x
        time.sleep(2)
    print('EKSIK',ad,e); return x
def onde():
    if PK not in sh('dumpsys activity activities | grep -m1 ResumedActivity'): print('EKSIK önde değil'); ac(); time.sleep(3)
def geri(): sh('input keyevent 4'); time.sleep(1.5)
def kaydir(y=900): sh(f'input swipe 540 1700 540 {1700-y} 400'); time.sleep(1.5)
def ac(): sh(f'am start -W -n {PK}/com.barslan.maclar.MainActivity'); time.sleep(4)
try:
    apk=[os.path.join(d,f) for d,_,fs in os.walk('maclar/build/outputs/apk') for f in fs if f.endswith('.apk')][0]
    print(sp.run(['adb','install','-r',apk],capture_output=True,text=True).stdout)
    sh(f'pm grant {PK} android.permission.POST_NOTIFICATIONS'); sh('settings put global window_animation_scale 0'); sh('settings put global hide_error_dialogs 1'); sh('cmd uimode night no'); sh('service call alarm 3 s16 Europe/Istanbul'); sh('setprop persist.sys.timezone Europe/Istanbul'); sh('logcat -c'); time.sleep(20)
    def gunsec(g):
        x=agac()
        for _ in range(8):
            if bul(g,x): break
            sh('input swipe 300 385 700 385 300'); time.sleep(1.2); x=agac()
        bas(g); time.sleep(8)
    ac(); time.sleep(8)
    def ist(ad,*t): bas('Ligler'); bas('LaLiga') or (kaydir(700),bas('LaLiga')); time.sleep(6); bas('Fikstür'); time.sleep(5); p=bul('MS'); p or (sh('input tap 90 475'),time.sleep(4)); p=p or bul('MS'); p and sh(f'input tap 500 {p[1]}'); time.sleep(6); bas('İstatistik'); time.sleep(8); bak(ad,*t); ek(ad.replace(' ','_')); geri(); geri()
    gunsec('24'); time.sleep(5); bas('Beşiktaş'); time.sleep(7); bas('Karşılaştır'); time.sleep(9); bak('karne','Son 5 maç','Attığı gol'); ek('kiyas'); bas('Son 5 maç'); ek('kiyas_ac'); kaydir(1200); time.sleep(12); bak('aralarinda','Aralarındaki'); ek('ara'); bas('Tüm maçları gör',tam=False); kaydir(1200); ek('ara_hepsi')
    [sh('input swipe 540 600 540 2000 300') for _ in range(5)]; time.sleep(1); bas('Kadro'); time.sleep(2); kaydir(1000); ek('kadro'); bas('Vlahovic'); time.sleep(25); bak('kunye','Doğum yeri','Belgrad','Pozisyon','Sol','35.000.000','Sözleşme bitişi','2029'); ek('kunye'); geri(); kaydir(1200); ek('yedek'); geri()
    ist('anahtarsiz','Kaynak bu maç için')
    bas('Ayarlar'); ek('ayar'); bas('Anahtarı buraya yapıştır'); sh('input text yanlis'); time.sleep(1); ek('yazarken'); sh('input keyevent 111'); time.sleep(1); bas('Kaydet'); ist('yanlis anahtar','Anahtar kabul edilmedi')
    bas('Ayarlar'); bas('Sil'); bas('Anahtarı buraya yapıştır'); sh('input text deneme123'); sh('input keyevent 111'); time.sleep(1); bas('Kaydet'); sh('true'); ist('ek istatistik','İsabetli Şut','kalan kredi 498'); ist('saklanan','kalan kredi 498'); bas('Ayarlar'); bak('kredi','Kalan kredi: 498'); ek('kredi'); bas('Maçlar'); gunsec('27'); bas('Bağlum',tam=False); time.sleep(7); bas('Kadro'); time.sleep(3); bas('Karabulut'); time.sleep(9); bak('tff oyuncu','Kariyeri','Doğum yeri'); ek('tff_oyuncu'); geri(); bas('Karşılaştır'); time.sleep(12); ek('tff_kiyas')
except Exception: traceback.print_exc()
print('CIKIS '+sh(f'dumpsys activity exit-info {PK}')[:2500].replace(chr(10),chr(10)+'CIKIS ')); print('ANR '+sh('logcat -d | grep -E "ANR in|Reason:|CPU usage|macskor.*(died|kill)" | head -20').replace(chr(10),chr(10)+'ANR ')); t=sh('ls /data/anr; cat /data/anr/* 2>/dev/null | grep -A25 "\"main\"" | head -60'); print('ANR '+t.replace(chr(10),chr(10)+'ANR '))
print('ALARM '+open('/tmp/sahte.log').read().replace(chr(10),chr(10)+'ALARM '))
c=sh('logcat -d -b crash | tail -40'); print('ÇÖKME '+c if PK in c else 'TAMAM çökme yok')
