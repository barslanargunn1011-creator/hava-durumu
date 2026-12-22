import subprocess as sp,time,re,os
os.makedirs('ekran',exist_ok=True)
def sh(c): return sp.run(c,shell=True,capture_output=True,text=True).stdout
n=0
def shot(x):
    global n; n+=1; sh(f'adb exec-out screencap -p > ekran/{n:02d}-{x}.png')
def ui(): sh('adb shell uiautomator dump /sdcard/u.xml'); return sh('adb exec-out cat /sdcard/u.xml')
def tap(t,w=3,first=False):
    for _ in range(4):
        m=[e for e in re.findall(r'<node[^>]*>',ui()) if re.search(r'text="'+t+'"',e)]
        if m:
            a,b,c,d=map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',m[0 if first else -1]).groups()); sh(f'adb shell input tap {(a+c)//2} {(b+d)//2}'); time.sleep(w); return print('ok',t)
        time.sleep(2)
    print('BULUNAMADI',t)
sh('adb shell settings put global hide_error_dialogs 1'); time.sleep(30)
print(sh('adb install -r -g apk/magaza-debug.apk'),sh('adb shell appops set com.barslan.magaza REQUEST_INSTALL_PACKAGES allow'))
inst=lambda p:sh('adb shell pm list packages '+p).strip()
sh('adb shell am start -n com.barslan.magaza/.MainActivity'); time.sleep(8)
def ara(t):
    tap('Uygulama ara',1); sh(f'adb shell input text {t}'); time.sleep(1); sh('adb shell input keyevent 111'); time.sleep(2)
ara('Kumanda'); shot('liste'); tap('Yükle',25); shot('onay'); 
sh('adb shell am start -n com.barslan.magaza/.MainActivity'); time.sleep(6); shot('donus')
if 'text="Kur"' in ui(): tap('Kur',6)
shot('yukleyici'); tap('(Install|INSTALL|Update)',12); shot('kuruldu'); print('KURULU',inst('com.barslan.kumanda'))
tap('(Done|DONE)',5); shot('son')
print('COKME',sh('adb logcat -d -b crash') or 'yok')
sh('mogrify -resize 25% -quality 80 -format jpg ekran/*.png && rm ekran/*.png')
