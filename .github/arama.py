"""Tabela aramasının dizini: ligler, takımlar, oyuncular (beinsports.com.tr ve tff.org). Bir önceki listeyle karşılaştırıp transferleri yazar."""
import urllib.request,datetime,re,os,json,time,html
from concurrent.futures import ThreadPoolExecutor
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
CIKTI=os.environ.get("CIKTI","c"); os.makedirs(CIKTI,exist_ok=True); S="https://beinsports.com.tr"; K="https://www.tff.org/Default.aspx?pageID="
L=[('18', 'Trendyol Süper Lig', 'super-lig'), ('19', 'Ziraat Türkiye Kupası', 'ziraat-turkiye-kupasi'), ('130', 'Trendyol 1. Lig', 'tff-1-lig'), ('39', 'UEFA Şampiyonlar Ligi', 'sampiyonlar-ligi'), ('46', 'UEFA Avrupa Ligi', 'uefa-avrupa-ligi'), ('410', 'UEFA Konferans Ligi', 'uefa-konferans-ligi'), ('17', 'Premier League', 'ingiltere-premier-ligi'), ('60', 'LaLiga', 'ispanya-la-liga'), ('20', 'Serie A', 'italya-serie-a-ligi'), ('11', 'Bundesliga', 'almanya-bundesliga'), ('88', 'Ligue 1', 'fransa-ligue-1'), ('56', 'Portekiz Ligi', 'portekiz-super-ligi'), ('1', 'Eredivisie', 'hollanda-eredivisie-ligi'), ('31', 'Championship', 'ingiltere-sampiyonluk-ligi'), ('10', '2. Bundesliga', 'almanya-bundesliga-2-ligi'), ('8', 'LaLiga 2', 'ispanya-2-ligi'), ('40', 'Serie B', 'italya-serie-b-ligi'), ('12', 'Ligue 2', 'fransa-ligue-2'), ('15', 'Belçika 1. Ligi', 'belcika-1-ligi'), ('4', 'UEFA Uluslar Ligi', 'uefa-uluslar-ligi'), ('418', '2026 Dünya Kupası', '2026-dunya-kupasi')]
def al(u,enc="utf8"):
    for n in range(3):
        time.sleep(.3)
        try: return urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=30).read().decode(enc,"replace")
        except Exception as e:
            k=getattr(e,"code",0)
            if k in(403,404) or n==2: print("HATA",k or e,u); return ""
            time.sleep(3)
def veri(h):
    m=re.search(r'id="__NEXT_DATA__"[^>]*>(.*?)</script>',h,re.S); return json.loads(m[1])["props"]["pageProps"] if m else {}
T={}; O={}; out=[]
# Günün maçlarında geçen bütün ligler: son bir yılın hafta sonları ve hafta içleri
G={}; bugun=datetime.date.today()
def gunler(d):
    try: j=json.loads(al(f"{S}/api/livescore?d={d}&s=0") or "{}")
    except Exception: return {}
    g={}
    def gez(o):
        if isinstance(o,dict):
            if "country" in o and "name" in o and isinstance(o["country"],dict) and o.get("sportId") in(None,0,1): g[o.get("id")]=(o["name"].strip(),o.get("rewriteId") or "",o["country"].get("name") or "",o.get("logo") or "")
            for v in o.values(): gez(v)
        elif isinstance(o,list):
            for v in o: gez(v)
    gez(j); return g
with ThreadPoolExecutor(3) as p:
    for g in p.map(gunler,[bugun-datetime.timedelta(days=n) for n in sorted(set(range(1,370,9))|set((bugun.weekday()+1)%7+7*k for k in range(0,52,2)))]): G.update(g)
print("gorulen lig",len(G)); bilinen={int(i) for i,_,_ in L}
for i,(ad,sl,ulke,logo) in sorted(G.items(),key=lambda x:(x[1][2],x[1][0])): print("  LIG",i,ulke,"|",ad,"|",sl)
EK=[(i,ad,sl) for i,(ad,sl,ulke,logo) in G.items() if i not in bilinen and sl]
for i,ad,slug in [(int(i),a,b) for i,a,b in L]+EK:
    v=veri(al(f"{S}/lig/{slug}/puan-durumu")); t=v.get("teams") or []; no=((v.get("orgData") or {}).get("activeOrganization") or {}).get("id")
    if i not in bilinen and (no!=i or not t): print("ATLA",i,ad,slug,no,len(t)); continue
    print(ad,len(t))
    if i not in bilinen: out.append(["L",i,ad,G[i][2],G[i][3],slug])
    for x in t:
        if x.get("rewriteId") and x["id"] not in T: T[x["id"]]=(x,ad)
print("takim",len(T))
def kadro(v):
    x,ad=v; return v,(veri(al(f"{S}/takim/{x['rewriteId']}/kadro")).get("data") or [])
bos=0; bosluk=set()
with ThreadPoolExecutor(4) as p:
    for (x,ad),k in p.map(kadro,list(T.values())):
        bos+=not k; k or bosluk.add(x['name']); milli=ad in("UEFA Uluslar Ligi","2026 Dünya Kupası") or "Milli" in ad
        out.append(["T",x["id"],x["name"],x.get("abbreviation") or "",x.get("logo") or "",x["rewriteId"],ad])
        for o in k:
            if o.get("rewriteId") and (o["rewriteId"] not in O or not milli): O[o["rewriteId"]]=[o["name"],x["name"],o.get("position") or ""]
print("oyuncu",len(O),"bos kadro",bos)
duz=lambda s: re.sub(r"\s+"," ",html.unescape(re.sub(r"<[^>]+>"," ",s))).strip()
nt=0; TO={}; gorulen=set()
for sayfa in (976,971,1596):
    h=al(K+str(sayfa),"cp1254"); g=dict(re.findall(r'grupID=(\d+)#grp"[^>]*>(?:\s*<[^>]+>)*([^<]+)',h)); print(sayfa,"grup",g)
    for gi in (g or {"0":""}):
        h=al(f"{K}{sayfa}&grupID={gi}","cp1254"); tk={}
        for i,ad in re.findall(r'lnkTakim" href="[^"]*kulupI[dD]=(\d+)">\d+\.([^<]*)</a>',h): tk[i]=duz(ad)
        for i,ad in tk.items(): out.append(["F",i,ad,"","",f"tff:{sayfa}:{gi}",""]); nt+=1
        # Yalnızca son üç haftada oynananlar; eski oyuncular önceki listeden taşınır
        mac=set(); hf=re.search(r"\((\d+)\.hafta\)",h); hf=int(hf[1]) if hf else 1
        for w in (hf,hf-1,hf-2):
            if w<1: continue
            for b in al(f"{K}{sayfa}&grupID={gi}&hafta={w}","cp1254").split('lblTarih">')[1:]:
                g3=re.match(r"(\d\d)\.(\d\d)\.(\d{4})",b); mi=re.search(r"macId=(\d+)",b[:2500])
                if g3 and mi and 0<=(bugun-datetime.date(int(g3[3]),int(g3[2]),int(g3[1]))).days<=24: mac.add(mi[1])
        mac-=gorulen; gorulen|=mac
        def m(i):
            h=al(f"{K}29&macId={i}","cp1254"); r=[]
            ta={n:duz(a) for n,a in re.findall(r'lnkTakim([12])"[^>]*>([^<]*)',h)}
            for y,ad,oz,t in re.findall(r'id="[^"]*?Takim([12])[^"]*?_(rpt(?:Kadrolar|Yedekler)[^"]*)"([^>]*)>([^<]*)<',h):
                k=re.search(r"kisi[Ii][dD]=(\d+)",oz)
                if k and duz(t): r.append((k[1],duz(t),ta.get(y,"")))
            return r
        with ThreadPoolExecutor(3) as p:
            for r in p.map(m,sorted(mac)):
                for k,ad,t in r: TO.setdefault(k,(ad,t))
        print(sayfa,gi,"takim",len(tk),"mac",len(mac),"oyuncu",len(TO),flush=True)
        if not TO and mac: i=sorted(mac)[0]; h=al(f"{K}29&macId={i}","cp1254"); j=h.find("rptKadrolar"); print(h[j-200:j+900])
E=os.environ.get("ESKI","yok")
if os.path.exists(E+"/arama.tsv"):
    for r in open(E+"/arama.tsv"):
        q=r.rstrip("\n").split("\t")
        if q[0]=="P": TO.setdefault(q[1],(q[2],q[3]))
        elif q[0]=="O" and q[3] in bosluk: O.setdefault(q[1],[q[2],q[3],q[4] if len(q)>4 else ""])
tem=lambda s:str(s).replace("\t"," ").replace("\n"," ")
with open(CIKTI+"/arama.tsv","w") as f:
    f.write(f"V\t{bugun}\n")
    for r in out: f.write("\t".join(map(tem,r))+"\n")
    for s,(a,t,m) in O.items(): f.write("\t".join(map(tem,["O",s,a,t,m]))+"\n")
    for k,(a,t) in TO.items(): f.write("\t".join(map(tem,["P",k,a,t]))+"\n")
print("alt lig takim",nt,"oyuncu",len(TO),"boyut",os.path.getsize(CIKTI+"/arama.tsv"))

# ---- transferler: her oyuncunun bilinen son takımına (son.tsv) göre
def oku(yol): return [r.rstrip("\n").split("\t") for r in open(yol)] if os.path.exists(yol) else []
eski={r[0]:r[1] for r in oku(E+"/son.tsv")}; tr=[r for r in oku(E+"/transfer.tsv") if len(r)==5]
yeni={s:(a,t) for s,(a,t,m) in O.items()}; yeni.update({"tff:"+k:v for k,v in TO.items()})
if eski and (len(O)<sum(not k.startswith("tff:") for k in eski)*.5 or len(T)<300): raise SystemExit("Liste eksik geldi, yazılmadı")
milliler={x["name"] for x,ad in T.values() if ad in("UEFA Uluslar Ligi","2026 Dünya Kupası")}
kadrolu=__import__("collections").Counter(eski.values())
for k,(ad,t) in yeni.items():
    if not t or t in milliler: continue
    e=eski.get(k)
    # Takımı değişen; ya da kadrosu zaten bilinen takıma dışarıdan gelen
    if eski and ((e and e!=t) or (e is None and not k.startswith("tff:") and kadrolu[t]>=11)): tr.insert(0,[str(bugun),k,ad,e or "",t])
    eski[k]=t
sinir=str(bugun-datetime.timedelta(days=400)); tr=[r for r in tr if r[0]>=sinir]
yaz=lambda ad,l: open(CIKTI+"/"+ad,"w").write("".join("\t".join(map(tem,r))+"\n" for r in l))
if sum(r[0]==str(bugun) for r in tr)>400: raise SystemExit("Çok fazla değişim, yazılmadı")
yaz("transfer.tsv",tr); yaz("son.tsv",sorted(eski.items())); print("transfer",len(tr),"bilinen oyuncu",len(eski))
