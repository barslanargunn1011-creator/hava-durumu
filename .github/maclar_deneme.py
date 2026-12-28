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
            sh('input swipe 300 605 700 605 300'); time.sleep(1.2); x=agac()
        bas(g); time.sleep(8)
    def bas2(t,n=4,**k):
        for _ in range(n):
            if bul(t,**k): break
            kaydir(700)
        return bas(t,**k)
    def don(k):
        for _ in range(6):
            if bul('Favoriler'): break
            geri()
        onde(); bas(k); time.sleep(2)
    sh('wm density 440'); ac(); time.sleep(10); x=agac(); sh('input tap 940 230'); time.sleep(3); ek('ara'); sh("input text 'trossard'"); time.sleep(4); bas('Leandro Trossard'); time.sleep(14); ek('oyuncu'); kaydir(1200); kaydir(500); ek('oyuncu_alt'); geri(); geri(); geri(); onde(); time.sleep(2)
    bas('Ligler'); bas2('LaLiga'); time.sleep(8); ek('lig'); bas('Barcelona'); time.sleep(9); ek('takim'); don('Maçlar'); time.sleep(3); bas('Braga'); time.sleep(9); ek('mac'); kaydir(900); ek('mac_kay'); don('Ligler'); kaydir(-1500); bas('Basketbol'); time.sleep(3); bas('EuroLeague'); time.sleep(9); ek('basket')
    don('Favoriler'); bas('Keçiören',tam=False); time.sleep(9); ek('pgl'); sh('cmd uimode night yes'); time.sleep(5); ek('pgl_koyu')
except Exception: traceback.print_exc()
print('CIKIS '+sh(f'dumpsys activity exit-info {PK}')[:2500].replace(chr(10),chr(10)+'CIKIS ')); print('ANR '+sh('logcat -d | grep -E "ANR in|Reason:|CPU usage|macskor.*(died|kill)" | head -20').replace(chr(10),chr(10)+'ANR ')); t=sh('ls /data/anr; cat /data/anr/* 2>/dev/null | grep -A25 "\"main\"" | head -60'); print('ANR '+t.replace(chr(10),chr(10)+'ANR '))
print('ALARM '+open('/tmp/sahte.log').read().replace(chr(10),chr(10)+'ALARM '))
c=sh('logcat -d -b crash | tail -40'); print('ÇÖKME '+c if PK in c else 'TAMAM çökme yok')
