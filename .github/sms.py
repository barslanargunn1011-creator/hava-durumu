import subprocess as S,time,os
os.makedirs('shots',exist_ok=True); P='com.barslan.mesajlar'
def sh(c): r=S.run(['adb','shell',c],capture_output=True,text=True); return r.stdout+r.stderr
print(S.run(['adb','install','-r','-g','mesajlar/build/outputs/apk/debug/mesajlar-debug.apk'],capture_output=True,text=True).stdout)
print(sh(f'cmd role add-role-holder android.app.role.SMS {P}'))
sh('settings put global hide_error_dialogs 1'); sh('settings put secure show_ime_with_hard_keyboard 1')
sh(f'monkey -p {P} -c android.intent.category.LAUNCHER 1'); time.sleep(12); sh('input keyevent 3'); time.sleep(3)
def shot(n): open(f'shots/{n}.png','wb').write(S.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout)
print(S.run(['adb','emu','sms','send','08502220000','1234 ile biten kartinizdan 2500 TL islem icin onay kodu: 482913'],capture_output=True,text=True)); time.sleep(4); shot(0)
sh(f'monkey -p {P} -c android.intent.category.LAUNCHER 1'); time.sleep(5); sh('input tap 500 300'); time.sleep(6); shot(1)
sh('input keyevent 279'); time.sleep(2); shot(2)
sh('input keyevent 4'); time.sleep(1); sh('uiautomator dump /sdcard/u.xml'); x=sh('cat /sdcard/u.xml')
sh('input tap 1000 135'); time.sleep(3); shot(3)
open('shots/log.txt','w').write('yapisan='+str('482913' in x)+'\n'+sh('logcat -d -b crash'))
