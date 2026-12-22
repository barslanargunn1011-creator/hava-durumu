import sys; sys.path.insert(0,'.github')
import ortak; from ortak import *
ortak.PRE='m-'
sh('adb root'); time.sleep(3); adb('setprop persist.sys.locale tr-TR'); adb('stop'); time.sleep(2); adb('start'); time.sleep(50); sh('adb wait-for-device'); basla()
import urllib.request
F=json.load(open('duvar/src/main/assets/foto.json')); k=0
for konu in ('Dağ','Göl','Orman','Uzay','Çiçek','Deniz','Gökyüzü','Şehir'):
    for e in [e for e in F[konu] if e[3] in ('CC0','Public domain')][:2]:
        try: open('/tmp/r.jpg','wb').write(urllib.request.urlopen(urllib.request.Request(e[1],headers={'User-Agent':'BurakDuvarKagidi/1.0 (https://github.com/barslanargunn1011-creator/hava-durumu)'})).read()); k+=1; sh(f'adb push /tmp/r.jpg /sdcard/Pictures/Resim-{k}.jpg')
        except Exception as x: print(x)
adb('am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures'); adb('content call --uri content://media --method scan_volume --arg external_primary')
M={'app':'havadurumu','galeri':'galeri','dosya':'dosyalar','notlar':'notlar','video':'video','telefon':'telefon','kisiler':'kisiler','mesajlar':'mesajlar','takvim':'takvim','saat':'saat','hesap':'hesap','piyasa':'piyasa','abonelik':'abonelik','saglik':'saglik','kulaklik':'kulaklik','reklamengel':'reklamengel','spamengel':'spamengel','sistem':'sistem','yedek':'yedek','klavye':'klavye','kumanda':'kumanda','duvar':'duvar','paylas':'paylas','magaza':'magaza'}
adb('emu geo fix 32.85 39.93'); sh('adb emu geo fix 32.8597 39.9334')
M={k:M[k] for k in ('galeri','takvim')}
for m,p in M.items():
    p='com.barslan.'+p; r=sh(f'adb install -r -g apk/{m}-debug.apk'); 
    for o in ('MANAGE_EXTERNAL_STORAGE','SCHEDULE_EXACT_ALARM','SYSTEM_ALERT_WINDOW','GET_USAGE_STATS','REQUEST_INSTALL_PACKAGES'): adb(f'appops set {p} {o} allow')
    if m=='telefon': adb(f'cmd role add-role-holder android.app.role.DIALER {p}')
    if m=='mesajlar': adb(f'cmd role add-role-holder android.app.role.SMS {p}')
    adb(f'monkey -p {p} -c android.intent.category.LAUNCHER 1'); time.sleep(14 if m in('app','piyasa','duvar') else 8)
    ortak.n=0; ortak.PRE=f'm-{m}-'; shot('x')
    x=ui(); H=2400; b=sorted({q for e in re.findall(r'<node[^>]*>',x) if 'clickable="true"' in e and p in e for q in [tuple(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',e).groups()))] if q[1]>H*.84 and q[3]<=H and q[2]-q[0]<500})
    print(m,r.strip()[-20:],len(b),b[:5],flush=True)
    for q in b[1:3]: tapb(q); time.sleep(5); shot('x')
    adb(f'am force-stop {p}')
bitir()
