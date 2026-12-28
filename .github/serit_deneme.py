import subprocess as sp,time,re,os,traceback
os.makedirs('ekran',exist_ok=True); n=[0]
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

def yaz(t): sh(f"input text '{t}'"); time.sleep(1)
def kapat(): sh('input keyevent 4'); time.sleep(1.5)
def alan(i):
    x=agac(); l=re.findall(r'class="android.widget.EditText"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
    if len(l)>i: a=l[i]; sh(f'input tap {(int(a[0])+int(a[2]))//2} {(int(a[1])+int(a[3]))//2}'); time.sleep(1.5); return True
    print('EKSIK alan',i); return False
def ev(): alan(0); yaz('Burak'); kapat(); bas('Başla'); time.sleep(2)
def arac(): alan(0); yaz('Superb'); kapat(); alan(2); yaz('145000'); kapat(); bas('Kaydet'); time.sleep(2)
def sifre():
    alan(0); yaz('deneme-kasa-12345'); kapat(); alan(1); yaz('deneme-kasa-12345'); kapat(); bas('Devam'); time.sleep(8)
    if 'kayıt' not in agac() and 'güvende' not in agac(): kapat()
def gez(m,*l):
    for t in l:
        if bas(t,son=True): time.sleep(1.5); ek(m+'_'+re.sub(r'[^a-zA-Z]','',t))
def tik(x,y,t=3): sh(f'input tap {x} {y}'); time.sleep(t)
def u2(): time.sleep(14); ek('durak_ana'); gez('durak','Favoriler','Ara'); bas('Ana sayfa'); bas('Başkent Kart'); time.sleep(4); ek('durak_kart'); geri2(); tik(950,230); ek('durak_ayar'); geri2()
def geri2(): sh('input keyevent 4'); time.sleep(2)
def d2(): sh('mkdir -p /sdcard/Documents/Is; echo a > /sdcard/Documents/Is/a.txt'); ek('dosya_ana'); gez('dosya','Klasörler'); bas('Documents'); time.sleep(2); ek('dosya_ic'); geri2(); bas('Kategoriler'); time.sleep(2); ek('dosya_kat')
def n2(): ek('not_ana'); tik(940,2150); time.sleep(2); sh('input text deneme'); ek('not_yeni'); kapat(); geri2(); geri2(); ek('not_liste')
def g2(): ek('store_ana'); bas('Uygulamalarım'); time.sleep(2); ek('store_benim'); bas('Ara',son=True); time.sleep(2); ek('store_ara'); kapat(); geri2(); time.sleep(1); bas('Hava Durumu'); time.sleep(3); ek('store_detay')
def h2(): ek('saglik'); kaydir2(); ek('saglik_kay')
def p2(): ek('piyasa')
def m3(): ek('mektup')
def kaydir2(): sh('input swipe 540 1700 540 900 400'); time.sleep(1.5)
L=[('ankara','com.barslan.ankara','',u2),('dosya','com.barslan.dosyalar','',d2),('notlar','com.barslan.notlar','',n2),('magaza','com.barslan.magaza','',g2),('saglik','com.barslan.saglik','',h2),('piyasa','com.barslan.piyasa','',p2),('eposta','com.barslan.eposta','',m3)]
sh('wm density 440')
sh('settings put global window_animation_scale 0'); sh('settings put global hide_error_dialogs 1'); sh('service call alarm 3 s16 Europe/Istanbul'); sh('setprop persist.sys.timezone Europe/Istanbul'); sh('cmd uimode night no'); sh('logcat -c'); time.sleep(15)
for m,pk,ad,ilk in L:
    try:
        apk=[os.path.join(d,f) for d,_,fs in os.walk(m+'/build/outputs/apk') for f in fs if f.endswith('.apk')]
        if not apk: print('EKSIK apk',m); continue
        r=sp.run(['adb','install','-r','-g',apk[0]],capture_output=True,text=True); 
        if 'Success' not in r.stdout: print('EKSIK kurulum',m,r.stdout[-200:],r.stderr[-200:])
        sh(f'appops set {pk} MANAGE_EXTERNAL_STORAGE allow'); sh(f'monkey -p {pk} -c android.intent.category.LAUNCHER 1'); time.sleep(9)
        if ilk: ilk()
        bak(m,ad)
        pass
        c=sh('logcat -d -b crash | tail -30'); print('ÇÖKME '+m+' '+c[:1500] if pk in c else 'TAMAM çökme yok '+m); sh('logcat -b crash -c')
        sh(f'am force-stop {pk}')
    except Exception: traceback.print_exc()
