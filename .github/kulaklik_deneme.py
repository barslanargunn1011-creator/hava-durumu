import subprocess,time,os
os.makedirs("ekran",exist_ok=True); r=lambda *a: subprocess.run(["adb",*a],capture_output=True)
print(r("install","-r","kulaklik/build/outputs/apk/debug/kulaklik-debug.apk").stdout.decode()); r("shell","settings put global hide_error_dialogs 1")
r("shell","am start -W -n com.barslan.kulaklik/.Dene"); time.sleep(6)
open("ekran/a.png","wb").write(r("exec-out","screencap","-p").stdout)
l=r("logcat","-b","crash","-d").stdout.decode(); print("ÇÖKME" if "com.barslan.kulaklik" in l else "çökme yok"); print(l[:2500])
