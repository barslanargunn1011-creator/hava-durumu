import urllib.request,re,os,json,time,html
from concurrent.futures import ThreadPoolExecutor
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True); S="https://beinsports.com.tr"; K="https://www.tff.org/Default.aspx?pageID="
L=[('18', 'Trendyol Süper Lig', 'super-lig'), ('19', 'Ziraat Türkiye Kupası', 'ziraat-turkiye-kupasi'), ('130', 'Trendyol 1. Lig', 'tff-1-lig'), ('39', 'UEFA Şampiyonlar Ligi', 'sampiyonlar-ligi'), ('46', 'UEFA Avrupa Ligi', 'uefa-avrupa-ligi'), ('410', 'UEFA Konferans Ligi', 'uefa-konferans-ligi'), ('17', 'Premier League', 'ingiltere-premier-ligi'), ('60', 'LaLiga', 'ispanya-la-liga'), ('20', 'Serie A', 'italya-serie-a-ligi'), ('11', 'Bundesliga', 'almanya-bundesliga'), ('88', 'Ligue 1', 'fransa-ligue-1'), ('56', 'Portekiz Ligi', 'portekiz-super-ligi'), ('1', 'Eredivisie', 'hollanda-eredivisie-ligi'), ('31', 'Championship', 'ingiltere-sampiyonluk-ligi'), ('10', '2. Bundesliga', 'almanya-bundesliga-2-ligi'), ('8', 'LaLiga 2', 'ispanya-2-ligi'), ('40', 'Serie B', 'italya-serie-b-ligi'), ('12', 'Ligue 2', 'fransa-ligue-2'), ('15', 'Belçika 1. Ligi', 'belcika-1-ligi'), ('4', 'UEFA Uluslar Ligi', 'uefa-uluslar-ligi'), ('418', '2026 Dünya Kupası', '2026-dunya-kupasi')]
def al(u,enc="utf8"):
    for n in range(3):
        time.sleep(.5)
        try: return urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=30).read().decode(enc,"replace")
        except Exception as e:
            k=getattr(e,"code",0)
            if k in(403,404,500) or n==2: print("HATA",k or e,u); return ""
            time.sleep(3)
def veri(h):
    m=re.search(r'id="__NEXT_DATA__"[^>]*>(.*?)</script>',h,re.S); return json.loads(m[1])["props"]["pageProps"] if m else {}
T={}; O={}; out=[]
for i,ad,slug in L:
    t=veri(al(f"{S}/lig/{slug}/puan-durumu")).get("teams") or []; print(ad,len(t))
    for x in t:
        if x.get("rewriteId") and x["id"] not in T: T[x["id"]]=(x,ad)
print("takim",len(T))
def kadro(v):
    x,ad=v; return v,(veri(al(f"{S}/takim/{x['rewriteId']}/kadro")).get("data") or [])
bos=0
with ThreadPoolExecutor(3) as p:
    for (x,ad),k in p.map(kadro,list(T.values())):
        bos+=not k; milli=ad in("UEFA Uluslar Ligi","2026 Dünya Kupası")
        out.append(["T",x["id"],x["name"],x.get("abbreviation") or "",x.get("logo") or "",x["rewriteId"],ad])
        for o in k:
            if o.get("rewriteId") and (o["rewriteId"] not in O or not milli): O[o["rewriteId"]]=[o["name"],x["name"],o.get("position") or ""]
print("oyuncu",len(O),"bos kadro",bos)
duz=lambda s: re.sub(r"\s+"," ",html.unescape(re.sub(r"<[^>]+>"," ",s))).strip()
nt=0; TO={}
for sayfa in (976,971,1596):
    h=al(K+str(sayfa),"cp1254"); g=dict(re.findall(r'grupID=(\d+)#grp"[^>]*>(?:\s*<[^>]+>)*([^<]+)',h)); print(sayfa,"grup",g)
    for gi in (g or {"0":""}):
        h=al(f"{K}{sayfa}&grupID={gi}","cp1254"); tk={}
        for i,ad in re.findall(r'lnkTakim" href="[^"]*kulupI[dD]=(\d+)">\d+\.([^<]*)</a>',h): tk[i]=duz(ad)
        for i,ad in tk.items(): out.append(["F",i,ad,"","",f"tff:{sayfa}:{gi}",""]); nt+=1
        hf=re.search(r"\((\d+)\.hafta\)",h); hf=int(hf[1]) if hf else 1; mac=set()
        for w in (hf,hf-1):
            if w>0: mac|=set(re.findall(r"macId=(\d+)",al(f"{K}{sayfa}&grupID={gi}&hafta={w}","cp1254")))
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
tem=lambda s:str(s).replace("\t"," ").replace("\n"," ")
with open("c/arama.tsv","w") as f:
    for r in out: f.write("\t".join(map(tem,r))+"\n")
    for s,(a,t,m) in O.items(): f.write("\t".join(map(tem,["O",s,a,t,m]))+"\n")
    for k,(a,t) in TO.items(): f.write("\t".join(map(tem,["P",k,a,t]))+"\n")
print("alt lig takim",nt,"oyuncu",len(TO),"boyut",os.path.getsize("c/arama.tsv"))
