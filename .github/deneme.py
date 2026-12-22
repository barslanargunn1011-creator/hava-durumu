import sys; sys.path.insert(0,'.github')
import ortak; from ortak import *
import threading
basla()
for a in ('dosya','tv','kumanda'): print(a,sh(f'adb install -r -g apk/{a}-debug.apk').strip().splitlines()[-1:])
U='http://127.0.0.1:9000'; T=''
def curl(a,t=110): return sh('curl -s -i '+a,t).replace('\r','')
def offer(n,s,extra='',hdr=''): return curl(f"-X POST -H 'Content-Length: 0' {hdr} '{U}/offer?name={n}&size={s}&from=Deneme+Telefon&guven=1{extra}'")
def up(i,f,hdr=''): return curl(f"{hdr} --data-binary @{f} '{U}/upload?id={i}'").splitlines()[:1]
def son(r): return r.strip().splitlines()[-1] if r.strip() else ''
def arka(f):
    r=[]; t=threading.Thread(target=lambda:r.append(f())); t.start(); return r,t
def on(): return adb('dumpsys activity activities | grep -m1 topResumedActivity').strip()
def hazir():
    adb('settings put secure immersive_mode_confirmations confirmed')
    adb('appops set com.barslan.anaekran SYSTEM_ALERT_WINDOW allow'); adb('appops set com.barslan.anaekran REQUEST_INSTALL_PACKAGES allow')
    adb('am start -n com.barslan.anaekran/com.barslan.tv.MainActivity'); time.sleep(12); shot('ana'); sh('adb forward tcp:9000 tcp:8788'); print('ping',son(curl(U+'/ping')))
    for i,c in enumerate(('orange','teal','purple')): sh(f"convert -size 4000x3000 gradient:{c}-white -gravity center -pointsize 400 -annotate 0 'FOTO {i+1}' /tmp/f{i+1}.jpg")
    print(sh('(which ffmpeg || sudo apt-get install -yq ffmpeg) >/dev/null; ffmpeg -v error -y -f lavfi -i testsrc2=s=1280x720:r=25:d=14 -c:v libx264 -profile:v baseline -pix_fmt yuv420p /tmp/v.mp4 2>&1; ls -l /tmp/v.mp4',200)); open('/tmp/n.txt','w').write('merhaba '*5000)
def onay():
    adb('am start -a android.settings.SETTINGS'); time.sleep(6); print('ustte',on())
    k=os.path.getsize('/tmp/f1.jpg'); s=[os.path.getsize(f'/tmp/f{i}.jpg') for i in (1,2,3)]; X=f'&toplu=abc&adet=3&toplam={sum(s)}'
    r,t=arka(lambda:offer('foto1.jpg',s[0],X)); time.sleep(5); print('soru ustte',on()); shot('soru-toplu'); tap('Kabul et"',2); t.join(); print(r[0].splitlines()[0],'guven' in r[0].lower())
    print(up(son(r[0]),'/tmp/f1.jpg')); time.sleep(3); print(on()); shot('foto1')
    for i in (2,3): q=offer(f'foto{i}.jpg',s[i-1],X); print('sormadan',q.splitlines()[0],up(son(q),f'/tmp/f{i}.jpg'))
    time.sleep(1); shot('foto-uclu'); time.sleep(7); shot('foto-gosteri'); adb('input keyevent 23'); adb('input keyevent 22'); time.sleep(2); shot('foto-sag'); adb('input keyevent 4'); time.sleep(3); print('kapandi',on()); shot('sonra')
    r,t=arka(lambda:offer('foto4.jpg',s[0],X)); time.sleep(4); print('4. dosya soruldu mu',bool(find('Kabul et')),on()); adb('input keyevent 4'); time.sleep(1); print('geri tusu',on()); t.join(); print(r[0].splitlines()[0]); tap('Kapat',2)
def guven():
    global T
    r,t=arka(lambda:offer('not.txt',40000)); time.sleep(5); shot('soru-tek'); tap('Her zaman"',2); t.join(); m=re.search('X-Guven: (\\w+)',r[0]); T=m.group(1) if m else ''; print('anahtar',len(T)); print(up(son(r[0]),'/tmp/n.txt')); time.sleep(2); shot('alindi'); tap('Kapat',2)
    H=f"-H 'X-Guven: {T}'"; q=offer('not2.txt',40000,hdr=H); print('guvenli',q.splitlines()[0],up(son(q),'/tmp/n.txt')); time.sleep(1); shot('sessiz'); print(on())
    v=os.path.getsize('/tmp/v.mp4'); q=offer('video.mp4',v,hdr=H); print('video',v,up(son(q),'/tmp/v.mp4')); time.sleep(2); shot('video'); print(on()); time.sleep(16); print('bitince',on())
    print('apps',son(curl(f"{H} {U}/apps"))[:300]); print('anahtarsiz',curl(U+'/apps').splitlines()[:1],'yanlis',curl(f"-H 'X-Guven: {'0'*64}' {U}/apps").splitlines()[:1])
    print('simge',sh(f"curl -s {H} '{U}/icon?pkg=com.android.settings' | file -")); print('ac',son(curl(f"-X POST -H 'Content-Length: 0' {H} '{U}/launch?pkg=com.android.settings'"))); time.sleep(3); print(on())
    print('liste',adb('ls -l /sdcard/Android/data/com.barslan.anaekran/files/Gelen'))
def kumanda():
    time.sleep(25); print('servis',adb('dumpsys activity services com.barslan.anaekran | grep -c isForeground=true'))
    sh('''printf '<?xml version="1.0" encoding="utf-8"?><map><string name="tvs">[{&quot;n&quot;:&quot;Salon TV&quot;,&quot;h&quot;:&quot;127.0.0.1&quot;}]</string><string name="last">127.0.0.1</string></map>' > /tmp/k.xml; adb push /tmp/k.xml /data/local/tmp/k.xml; adb shell chmod 644 /data/local/tmp/k.xml; adb shell "run-as com.barslan.kumanda sh -c 'mkdir -p shared_prefs; cp /data/local/tmp/k.xml shared_prefs/kumanda.xml'"''')
    adb('am start -n com.barslan.kumanda/.MainActivity'); time.sleep(6); shot('kumanda'); tap('Uygulamalar',3); shot('kumanda-uyg'); 
    for _ in range(4):
        if find('uygulamaları getir'): break
        adb('input swipe 500 1800 500 900 300'); time.sleep(1.5)
    tap('uygulamaları getir',5); print(on()); shot('kumanda-izin'); tap('Her zaman izin ver',6); adb('am start -n com.barslan.kumanda/.MainActivity'); time.sleep(5); adb('input swipe 500 800 500 1900 300'); time.sleep(1); shot('kumanda-liste'); tap('^Settings"' if False else 'Settings"',5); print('kumandadan',on()); adb('am start -n com.barslan.kumanda/.MainActivity'); time.sleep(4); tap('Kumanda"',3); shot('tuslar'); tap('Ekle"',3,i=0); shot('tus-sec'); tap('Clock"',3) or tap('Camera"',3); shot('tus-eklendi'); m=find('Clock"') or find('Camera"'); print('tus',m); tapb(m[0]); time.sleep(5); print('tustan',on())
def dosya():
    for i in (1,2): sh(f'adb push /tmp/f{i}.jpg /sdcard/tv{i}.jpg')
    adb('appops set com.barslan.dosyalar MANAGE_EXTERNAL_STORAGE allow'); adb('am start -n com.barslan.dosyalar/.MainActivity --es open lan'); time.sleep(8); shot('gonderal'); adb('am start -n com.barslan.dosyalar/.MainActivity --es open home'); time.sleep(4)
    for _ in range(3): adb('input keyevent 4') if find('TV.den al') else None; time.sleep(1)
    for _ in range(6):
        if find('tv2.jpg"'): break
        adb('input swipe 500 1800 500 700 300'); time.sleep(1.5)
    adb('input swipe 500 1700 500 500 300'); time.sleep(2); m=find('tv1.jpg"'); m2=find('tv2.jpg"')
    if m: b=m[0]; adb(f'input swipe 400 {(b[1]+b[3])//2} 400 {(b[1]+b[3])//2} 900'); time.sleep(1); tapb(m2[0]) if m2 else None; time.sleep(1)
    print('sec',m,m2,[x for x in re.findall('text="([^"]+)"',ui())][:14]); shot('dosya-secim'); tap('Gönder',3); shot('dosya-nereye'); tap("TV'ye",9,i=0); shot('dosya-tv'); tap('BuGök \\(',6,i=0); print(on()); shot('dosya-soru'); tap('Her zaman"',10); shot('dosya-sonuc'); print(on()); adb('input keyevent 4'); time.sleep(2); shot('dosya-bitti')
    print('liste',adb('ls /sdcard/Android/data/com.barslan.anaekran/files/Gelen'))
def ayar():
    adb('am start -n com.barslan.anaekran/com.barslan.tv.MainActivity'); time.sleep(4); print('ayar',tap('Ayarlar',4)); shot('ayarlar')
    for _ in range(7): adb('input keyevent 20'); time.sleep(.3)
    time.sleep(2); shot('ayar7'); 
    if not find('Güvenilen telefonlar'): adb('input keyevent 19'); time.sleep(2); shot('ayar6')
    x=ui(); print('panel',bool(find('Güvenilen',x)))
    for _ in range(6):
        if find('Kendiliğinden güncelle'): break
        adb('input keyevent 20'); time.sleep(2)
    time.sleep(5); shot('guncelle'); print(adb('dumpsys package com.barslan.anaekran | grep versionCode')); adb('input keyevent 22'); time.sleep(1); adb('input keyevent 23'); time.sleep(4); shot('guncelleniyor'); time.sleep(40); shot('guncellendi'); print(on(),adb('dumpsys package com.barslan.anaekran | grep versionCode'))
    print(sh('adb logcat -d -s Updater Inbox')[-1500:])
for f in (hazir,onay,guven,kumanda,dosya,ayar): step(f)
bitir()
