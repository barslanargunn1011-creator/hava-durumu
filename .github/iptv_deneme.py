"""Prizma TV denemesi: sahte sunucu (Xtream + M3U + yayın akışı + video) ve sahte TV ile ekranları gezer."""
import subprocess, time, re, os, sys, json, threading, http.server, urllib.parse, datetime, base64, socket, struct, hashlib
os.makedirs("ekran", exist_ok=True)
def sh(*a, t=60):
    try: return subprocess.run(["adb", *a], capture_output=True, text=True, timeout=t).stdout
    except subprocess.TimeoutExpired: return ""
def cek(ad): open(f"ekran/{ad}.png","wb").write(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)
def agac(): sh("shell","uiautomator","dump","/sdcard/u.xml"); return sh("shell","cat","/sdcard/u.xml")
def bul(t, x):
    for k in ('%s', '[^"]*%s[^"]*'):
        m = re.search((r'(?:text|content-desc)="'+k+r'"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"') % re.escape(t), x)
        if m: return m
def bas(t, s=2.0, uzun=False):
    for n in range(4):
        m = bul(t, agac())
        if not m and t in OYN: sh("shell","input","tap","540","500"); time.sleep(.3); m = bul(t, agac())
        if m:
            a,b,c,d = map(int, m.groups()); X,Y=str((a+c)//2),str((b+d)//2)
            sh("shell","input","swipe",X,Y,X,Y,"900") if uzun else sh("shell","input","tap",X,Y); time.sleep(s); return True
        time.sleep(1.2)
    print("BULUNAMADI", t); return False
OYN={'Diğer','Altyazı ve çeviri','Duraklat','Oynat'}
def var(t, ad=None):
    for _ in range(5):
        if bul(t, agac()): print("TAMAM", ad or t); return True
        time.sleep(1.5)
    print("EKSIK", ad or t); return False
def akiyor(ad, dik=True):
    from PIL import Image, ImageChops; import io
    def al():
        i=Image.open(io.BytesIO(subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True).stdout)).convert("RGB"); w,h=i.size
        return i.crop((0,int(h*.372),int(w*.12),int(h*.40))) if dik else i.crop((0,0,int(w*.12),int(h*.05)))
    a=al(); time.sleep(3); b=al(); print("TAMAM" if ImageChops.difference(a,b).getbbox() else "EKSIK", "görüntü akıyor:", ad)
def tus(k, s=1.0): sh("shell","input","keyevent",str(k)); time.sleep(s)
def yaz(t): sh("shell","input","text",t); time.sleep(.6)

subprocess.run("""ffmpeg -v error -y -f lavfi -i testsrc2=s=1280x720:r=25 -f lavfi -i sine=f=300 -t 90 -c:v libx264 -preset ultrafast -g 25 -pix_fmt yuv420p -c:a aac -f mpegts v.ts
printf '1\n00:00:00,500 --> 00:00:40,000\nGood evening, welcome to the city museum.\n\n2\n00:00:40,000 --> 00:01:25,000\nThe train is late today.\n' > s.srt
ffmpeg -v error -y -i v.ts -i s.srt -map 0 -map 1 -c copy -c:s srt -metadata:s:s:0 language=eng f.mkv""", shell=True, check=True)
KAN=["TR: TRT 1 FHD","TR: ATV HD","TR: KANAL D HD","TR: SHOW TV","TR: STAR TV HD","TR: TRT HABER","TR: NTV HD","TR: BELGESEL 4K"]
simdi=int(time.time()); bas0=simdi-simdi%1800-3*3600
PR=["Sabah Haberleri","Gün Ortası","Mutfakta","Belgesel Kuşağı","Ana Haber","Akşam Sineması","Spor Bülteni"]
def z(t): return datetime.datetime.utcfromtimestamp(t).strftime("%Y%m%d%H%M%S +0000")
def epg(): return '<?xml version="1.0"?><!DOCTYPE tv SYSTEM "xmltv.dtd"><tv>'+"".join(f'<channel id="k{i}"><display-name>{k}</display-name></channel>' for i,k in enumerate(KAN))+"".join(f'<programme start="{z(bas0+j*3000)}" stop="{z(bas0+(j+1)*3000)}" channel="k{i}"><title>{PR[(i+j)%7]}</title><desc>Program açıklaması</desc></programme>' for i in range(len(KAN)) for j in range(30))+"</tv>"
istek=[]
class S(http.server.BaseHTTPRequestHandler):
    protocol_version="HTTP/1.1"
    def log_message(self,*a): pass
    def ver(self,b,t="application/json"):
        b=b.encode() if isinstance(b,str) else b; self.send_response(200); self.send_header("Content-Type",t); self.send_header("Content-Length",str(len(b))); self.end_headers(); self.wfile.write(b)
    def dosya(self,f):
        b=open(f,"rb").read(); r=self.headers.get("Range"); a=0; e=len(b)-1
        if r: q=r.split("=")[1].split("-"); a=int(q[0]); e=int(q[1]) if q[1] else e
        self.send_response(206 if r else 200); self.send_header("Accept-Ranges","bytes"); self.send_header("Content-Length",str(e-a+1))
        if r: self.send_header("Content-Range",f"bytes {a}-{e}/{len(b)}")
        self.end_headers(); self.wfile.write(b[a:e+1])
    def do_GET(self):
        u=urllib.parse.urlparse(self.path); q=dict(urllib.parse.parse_qsl(u.query)); p=u.path; istek.append(self.path)
        try:
            if p=="/player_api.php":
                a=q.get("action")
                if q.get("password")!="sifre": return self.ver('{"user_info":{"auth":0}}')
                J=json.dumps
                if not a: return self.ver(J({"user_info":{"auth":1,"exp_date":str(simdi+9000000),"max_connections":"2","active_cons":"0"},"server_info":{"timezone":"Europe/Istanbul"}}))
                if a.endswith("_categories"): return self.ver(J([{"category_id":"1","category_name":{"live":"Ulusal","vod_":"Yerli Filmler","seri":"Yerli Diziler"}[a[4:8]]},{"category_id":"2","category_name":"Diğerleri"},{"category_id":"3","category_name":"XXX Adults"}]))
                if a=="get_live_streams": return self.ver(J([{"num":i+1,"name":k,"stream_id":i+10,"stream_icon":"","epg_channel_id":f"k{i}","category_id":"1" if i<6 else "2","tv_archive":1 if i<2 else 0,"tv_archive_duration":3} for i,k in enumerate(KAN)]+[{"num":99,"name":"GIZLI KANAL","stream_id":99,"stream_icon":None,"epg_channel_id":None,"category_id":"3","tv_archive":0}]))
                if a=="get_vod_streams": return self.ver(J([{"num":i,"name":n,"stream_id":100+i,"stream_icon":"","rating":7.5+i/10,"added":str(simdi-i),"category_id":"1","container_extension":"mkv"} for i,n in enumerate(["Gece Yolu (2021)","Uzak Kıyı","Son Durak","Mavi Oda","Rüzgâr Sesi","Dağın Ardı","İki Şehir"])]))
                if a=="get_series": return self.ver(J([{"num":i,"name":n,"series_id":200+i,"cover":"","category_id":"1","rating":"8.1","releaseDate":"2024-01-01"} for i,n in enumerate(["Sokak Lambası","Eski Mahalle","Dönüş"])]))
                if a=="get_vod_info": return self.ver(J({"info":{"plot":"Bir gece yolculuğunda karşılaşan iki yabancının hikâyesi.","cast":"Oyuncu Bir, Oyuncu İki","genre":"Dram","releasedate":"2021-05-01","rating":"7.6","duration":"01:42:00"}}))
                if a=="get_series_info": return self.ver(J({"info":{"plot":"Bir sokağın insanları."},"episodes":{str(s):[{"id":str(s*100+b),"episode_num":b,"title":f"Bölüm {b}","container_extension":"mkv","season":s,"info":{}} for b in range(1,5)] for s in (1,2)}}))
                return self.ver("[]")
            if p=="/xmltv.php": return self.ver(epg(),"text/xml")
            if p=="/liste.m3u": return self.ver("#EXTM3U\n"+"".join(f'#EXTINF:-1 group-title="Radyo",Radyo {i}\nhttp://10.0.2.2:8000/live/a/b/{i}.ts\n' for i in range(3)),"text/plain")
            if p.startswith("/movie") or p.startswith("/series"): return self.dosya("f.mkv")
            if p.startswith("/live") or p.startswith("/timeshift"): return self.dosya("v.ts")
            self.send_response(404); self.send_header("Content-Length","0"); self.end_headers()
        except (BrokenPipeError,ConnectionResetError): self.close_connection=True
threading.Thread(target=http.server.ThreadingHTTPServer(("0.0.0.0",8000),S).serve_forever,daemon=True).start()

# --- sahte TV: aynı şifreli protokol ---
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
KOD="ABCDEFGH2345"; AN=AESGCM(hashlib.pbkdf2_hmac("sha256",KOD.encode(),b"bariptv-1",60000,32)); tvkayit=[]; komutlar=[]; tvek=[]
def al(c):
    n=struct.unpack(">I",tam(c,4))[0]; b=tam(c,n); return json.loads(AN.decrypt(b[:12],b[12:],None))
def tam(c,n):
    b=b""
    while len(b)<n:
        x=c.recv(n-len(b)); 
        if not x: raise EOFError
        b+=x
    return b
def gonder(c,j): iv=os.urandom(12); b=iv+AN.encrypt(iv,json.dumps(j).encode(),None); c.sendall(struct.pack(">I",len(b))+b)
def tv():
    s=socket.create_server(("0.0.0.0",47200))
    while True:
        c,_=s.accept()
        try:
            j=al(c)
            if j["t"]=="esit":
                m={k["k"]:k for k in tvkayit+tvek}
                for k in j["k"]:
                    if k["k"] not in m or k["t"]>m[k["k"]]["t"]: m[k["k"]]=k
                tvkayit[:]=list(m.values()); gonder(c,{"ad":"Salon TV","tv":True,"k":tvkayit})
            else: komutlar.append(j); gonder(c,{"oynuyor":True,"ko":30000,"su":90000,"oge":j.get("oge") or (komutlar[0].get("oge") if komutlar else None)})
        except Exception as e: print("sahte tv", repr(e))
        finally: c.close()
threading.Thread(target=tv,daemon=True).start()

P="com.barslan.iptv"; APK="iptv/build/outputs/apk/debug/iptv-debug.apk"
def ac(*e): sh("shell","am","start","-W","-n",f"{P}/.MainActivity",*e)
sh("install","-r","-g",APK,t=300); sh("shell","settings","put","global","hide_error_dialogs","1"); sh("shell","settings","put","secure","immersive_mode_confirmations","confirmed"); sh("shell","cmd","uimode","night","no"); sh("shell","settings","put","system","accelerometer_rotation","0")
def ekle():
    bas("Sunucu, ör"); yaz("http://10.0.2.2:8000"); bas("Kullanıcı adı"); yaz("ali"); bas("Şifre"); yaz("sifre"); tus(4 if False else 111,1)
for _ in range(12):   # sanal cihaz oturana kadar bekle; kendi ana ekranı donarsa "Wait" de
    if bul("Wait", agac()): bas("Wait",2)
    time.sleep(4)
def telefon():
    ac("--es","tv","0"); time.sleep(6); cek("01-bos"); bas("Liste ekle"); ekle(); cek("02-ekle"); bas("Ekle",9)
    if not var("Canlı kanallar","liste eklendi"): cek("02b-hata")
    cek("03-ana"); bas("Canlı",3); cek("04-canli"); var("Ana Haber|Haber" if False else "TRT 1","kanal adı sade")
    print("yetişkin gizli:", not bul("GIZLI KANAL", agac()))
    bas("TRT 1",2,uzun=True); cek("05-menu"); bas("Favorilere ekle",2)
    bas("TRT 1",7); cek("06-oynatici"); time.sleep(3); akiyor("canlı"); sh("shell","input","tap","540","500"); time.sleep(1); cek("07-kontrol"); time.sleep(4)
    sh("shell","input","tap","540","500"); time.sleep(.3); bas("Duraklat",9); cek("07b-durdu"); bas("Oynat",7); sh("shell","input","tap","540","500"); time.sleep(.6); cek("07c-geride"); time.sleep(5); akiyor("durdurulup sürdürülen canlı"); bas("Diğer",1.5); cek("08-diger"); bas("Yayın bilgisi",2); cek("08b-bilgi"); tus(4,3); cek("09-mini"); bas("Kapat",1)
    bas("Yayın akışı",3); cek("10-rehber"); tus(4)
    bas("Filmler",3); cek("11-filmler"); bas("Uzak Kıyı",4); cek("12-film"); bas("Oynat",9); cek("13-altyazi")
    bas("Altyazı ve çeviri",1.5); cek("14-altyazi-menu"); bas("diline çevir",2); time.sleep(30); bas("Oynat",1) if 0 else None; cek("15-ceviri"); print("ceviri logu", sh("logcat","-d","-s","MlKitTranslate:*")[-300:])
    akiyor("film"); tus(4,2); bas("Kapat",1)
    cek("16-film-sonra"); bas("İndir",8); cek("16b-indir"); tus(4,1); bas("Diziler",3); bas("Sokak Lambası",4); cek("17-dizi"); tus(4)
    bas("Ara",2); bas("Kanal, film"); yaz("haber"); time.sleep(2); cek("18-ara"); tus(111); 
    bas("Ana",3); cek("19-ana-dolu"); sh("shell","input","swipe","540","1500","540","900","300"); time.sleep(1); 
    if bas("Şu an yayında",3): cek("19b-suan"); tus(4)
    sh("shell","input","swipe","540","900","540","1700","300"); time.sleep(1); bas("B",1.5); cek("19c-profil"); bas("Profil ekle",1.5); bas("Ad",.5); yaz("Eda"); tus(111); bas("Kaydet",2); cek("19d-profil2"); bas("E",1.5); bas("Ben",2); bas("Kitaplığım",2); cek("20-kitaplik"); tus(4)
    tvek.append({"k":"fav:tv1","v":json.dumps({"a":"tv1","k":"x","t":0,"ad":"TVden Gelen","g":"Salon","n":5,"sira":1}),"t":int(time.time()*1000),"s":False})
    sh("shell","am","start","-W","-a","android.intent.action.VIEW","-d","'bariptv://esles?kod=ABCD-EFGH-2345&h=10.0.2.2&p=47200'",P); time.sleep(8)
    print("ESITLEME telefondan TV'ye:", sorted({k["k"].split(":")[0] for k in tvkayit}), "kaynak geçti:", any(k["k"].startswith("kaynak:") for k in tvkayit)); var("TVden Gelen","TV'den favori geldi")
    bas("Filmler",3); bas("Uzak Kıyı",3); cek("21-film-tv"); bas("TV'de oynat",4); cek("22-kumanda"); print("KOMUT", [k["t"] for k in komutlar][:4], [k.get("oge",{}).get("ad") for k in komutlar if k["t"]=="oynat"]); tus(4); tus(4)
    bas("Ayarlar",3); cek("23-ayarlar"); sh("shell","input","swipe","540","1900","540","500","300"); time.sleep(1); cek("24-ayarlar2")
    sh("shell","cmd","uimode","night","yes"); time.sleep(3); bas("Ana",3); cek("25-gece"); bas("Canlı",3); cek("26-gece-canli"); bas("Tümü",2); bas("ATV",2,uzun=True); bas("Çoklu ekrana ekle",3); bas("Kanal ekle",1.5); bas("TRT 1",7); cek("27-coklu"); tus(4)
def televizyon():
    sh("shell","am","force-stop",P); sh("shell","wm","size","1920x1080"); sh("shell","wm","density","320"); sh("shell","settings","put","system","user_rotation","0"); time.sleep(3)
    ac("--es","tv","1"); time.sleep(10); cek("30-tv-ana"); tus(20); tus(23,3); tus(22,1); cek("31-tv-canli"); tus(22); tus(20); time.sleep(1.5); cek("32-tv-canli2"); tus(23,8); cek("33-tv-oynat"); tus(20,3); tus(23,1.5); cek("34-tv-kontrol"); tus(4,1); tus(21,2); cek("35-tv-liste"); tus(4,1); tus(4,3); cek("36-tv-donus")
    ac(); 
    for i in range(6): tus(21,.3)
    tus(19,.3); tus(19,.3); tus(19,.3); tus(20,.4); tus(20,.4); tus(23,3); cek("37-tv-rehber"); tus(22,.8); tus(22,.8); tus(20,.8); cek("38-tv-rehber2"); tus(23,2); cek("39-tv-program"); tus(4,1)
    sh("shell","am","force-stop",P); ac(); time.sleep(5); tus(20,.4); tus(20,.4); tus(20,.4); tus(23,3); tus(22,.8); tus(22,.8); cek("40-tv-film"); akiyor("TV canlı", False); tus(23,4); cek("41-tv-detay")
def kumanda():
    # Önce telefon kipinde Prizma TV, sahte TV ile eşleşmiş durumda; kumanda oradan okur
    sh("shell","am","force-stop",P); sh("shell","wm","size","reset"); sh("shell","wm","density","reset"); time.sleep(2); ac("--es","tv","0"); time.sleep(6)
    sh("install","-r","-g","kumanda/build/outputs/apk/debug/kumanda-debug.apk",t=300)
    # Kayıtlı bir TV varmış gibi başlasın diye IP ile eklenemez; bölüm ayrıca sınanır
    komutlar.clear(); sh("shell","am","start","-W","-n","com.barslan.kumanda/.MainActivity","--ez","prizma","true"); time.sleep(9); cek("50-kumanda")
    var("Bağlı","kumanda bağlı"); bas("NTV",5); bas("+",2); cek("51-kumanda-ac"); print("KOMUT kumandadan:", [(k["t"],k.get("c") or k.get("oge",{}).get("ad")) for k in komutlar if k["t"]!="durum"])
def kisa():
    ac("--es","tv","0"); time.sleep(6); bas("Liste ekle"); ekle(); bas("Ekle",9); var("Canlı kanallar","liste eklendi"); bas("Canlı",3)
    bas("Ana",3); bas("Ben",2); cek("60-kim"); bas("Profil ekle",3); cek("61-yeni"); bas("Ad",.8); yaz("Eda"); tus(111); bas("Ninja",1) or bas("Astronot",1); cek("62-secili"); sh("shell","input","swipe","540","1900","540","900","300"); time.sleep(1); bas("Kaydet",3); cek("63-ana"); bas("Eda",2); cek("64-kim2"); bas("Ben",3); bas("Canlı",3)
    bas("TRT 1",2,uzun=True); bas("Favorilere ekle",2); bas("Tümü",2); bas("NTV",2,uzun=True); bas("Favorilere ekle",2)
    bas("ATV",7); time.sleep(3); akiyor("canlı"); tus(4,2); bas("Kapat",1)
    sh("shell","am","start","-W","-a","android.intent.action.VIEW","-d","'bariptv://esles?kod=ABCD-EFGH-2345&h=10.0.2.2&p=47200'",P); time.sleep(8); tus(3,2)
def anaekran():
    import glob
    sh("install","-r","-g",glob.glob("tv/build/outputs/apk/release/*.apk")[0],t=300); sh("shell","am","start","-W","-n","com.barslan.anaekran/com.barslan.tv.MainActivity"); time.sleep(9); cek("42-home")
    for i in range(3): tus(20,.6)
    time.sleep(1); cek("43-home-kanal"); print("KOMUT kanallarım satırı:", bool(bul("Kanallarım", agac())))
for f in ([kisa, kumanda] if os.environ.get('KISA') else [telefon, televizyon, anaekran, kumanda]):
    try: f()
    except Exception as e: print("HATA", f.__name__, repr(e)); cek("hata-"+f.__name__)
l=sh("logcat","-d","-b","crash"); open("ekran/log.txt","w").write(l+"\n---\n"+sh("logcat","-d","-t","3000","*:W")[-60000:]); print("ÇÖKME:", l[-6000:] or "yok")
