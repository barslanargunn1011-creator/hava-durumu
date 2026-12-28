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
    ac(); time.sleep(8); ek('ana'); x=agac(); m=re.search(r'text="Tabela"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x); y=int(m[4]) if m else 260
    def ara(t):
        sh(f"input tap 660 {y}"); time.sleep(3); bak('ara ekranı','Futbolcular'); sh(f"input text '{t}'"); time.sleep(4)
    ara('besik'); bak('takım','Beşiktaş'); ek('besik'); bas('Beşiktaş'); time.sleep(9); ek('takim'); geri(); time.sleep(1); ek('donus'); geri(); time.sleep(2)
    ara('osimhen'); bak('oyuncu','Osimhen'); ek('osimhen'); bas('Osimhen',tam=False,son=True); time.sleep(12); ek('oyuncu'); geri(); geri(); time.sleep(2)
    ara('baglum'); bak('pgl','Bağlum'); ek('baglum'); bas('Bağlum',tam=False); time.sleep(9); ek('pgl'); geri(); geri(); time.sleep(2)
    ara('karabulut'); bak('pgl oyuncu','Karabulut'); ek('karabulut'); geri(); geri(); time.sleep(2)
    ara('premier'); bak('lig','Premier League'); bas('Premier League'); time.sleep(9); ek('lig'); geri(); geri(); time.sleep(2)
    ara('lakers'); time.sleep(20); bak('basket','Lakers'); ek('lakers'); geri(); geri(); time.sleep(2)
    sh(f"input tap 660 {y}"); time.sleep(3); bak('son aramalar','Son aramalar'); ek('son'); sh('cmd uimode night yes'); time.sleep(4); onde(); ek('koyu')
except Exception: traceback.print_exc()
print('CIKIS '+sh(f'dumpsys activity exit-info {PK}')[:2500].replace(chr(10),chr(10)+'CIKIS ')); print('ANR '+sh('logcat -d | grep -E "ANR in|Reason:|CPU usage|macskor.*(died|kill)" | head -20').replace(chr(10),chr(10)+'ANR ')); t=sh('ls /data/anr; cat /data/anr/* 2>/dev/null | grep -A25 "\"main\"" | head -60'); print('ANR '+t.replace(chr(10),chr(10)+'ANR '))
print('ALARM '+open('/tmp/sahte.log').read().replace(chr(10),chr(10)+'ALARM '))
c=sh('logcat -d -b crash | tail -40'); print('ÇÖKME '+c if PK in c else 'TAMAM çökme yok')
