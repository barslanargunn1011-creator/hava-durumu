import subprocess as sp,time,re,os,sys,traceback,json
os.makedirs('ekran',exist_ok=True)
def sh(c,t=90):
    try: return sp.run(c,shell=True,capture_output=True,text=True,timeout=t).stdout
    except sp.TimeoutExpired: return ''
def adb(c): return sh("adb shell "+c)
n=0
def shot(x):
    global n; n+=1; sh(f'adb exec-out screencap -p > ekran/{PRE}{n:02d}-{x}.png')
def ui():
    adb('rm -f /sdcard/u.xml'); adb('uiautomator dump /sdcard/u.xml'); return sh('adb exec-out cat /sdcard/u.xml')
def find(t,x=None):
    return [tuple(map(int,re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"',e).groups())) for e in re.findall(r'<node[^>]*>',x or ui()) if re.search(r'(text|content-desc|resource-id)="[^"]*'+t,e)]
def tapb(b): adb(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}')
def tap(t,w=2,i=-1,k=4):
    for _ in range(k):
        m=find(t)
        if m: tapb(m[i]); time.sleep(w); return True
        time.sleep(1.5)
    print('BULUNAMADI',t); return False
def edits(): return [tuple(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',e).groups())) for e in re.findall(r'<node[^>]*>',ui()) if 'EditText' in e]
def yaz(i,t):
    e=edits(); tapb(e[i]); time.sleep(1); adb(f"input text '{t}'"); time.sleep(1); adb('input keyevent 111'); time.sleep(1)
def step(f):
    print('=====',f.__name__,flush=True)
    try: f()
    except Exception: traceback.print_exc()
def basla():
    adb('settings put global hide_error_dialogs 1'); adb('cmd uimode night yes'); time.sleep(30)
def bitir():
    print('COKME',sh('adb logcat -d -b crash') or 'yok'); sh('mogrify -resize 40% -quality 82 -format jpg ekran/*.png && rm -f ekran/*.png'); print(sorted(os.listdir('ekran')))
PRE='a'
