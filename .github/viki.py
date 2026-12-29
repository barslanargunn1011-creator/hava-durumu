"""Yayıncıda bulunmayan ülke kupaları: İtalya Kupası ve Fransa Kupası.
Kaynak İngilizce Vikipedi (CC BY-SA); uygulamada kupanın sayfasında yazar. Çıktı puan.py ile aynı biçimde: lig/<id>.tsv
Takım eşlemesi viki_takim.tsv: sayfa adı, takım no, ad, kısa ad, logo, slug, kademe. 900000 üstü numaralar bizde sayfası olmayan takımlardır."""
import urllib.request as u,urllib.parse as q,json,re,os,datetime as D,zlib,time,sys
UA={"User-Agent":"BurakMaclar/1.0 (https://github.com/barslanargunn1011-creator/hava-durumu; kisisel Android uygulamasi)"}; V=os.environ.get("VERI","veri"); bug=D.date.today()
s=bug.year-(bug.month<7); ad=f"{s}/{s+1}"; sz=f"{s}–{(s+1)%100:02d}"
KUPA={9001:f"{sz} Coppa Italia",9002:f"{sz} Coupe de France"}
TUR={"Preliminary round":"Ön eleme","First round":"1. tur","Second round":"2. tur","Round of 64":"Son 64","Round of 32":"Son 32","Round of 16":"Son 16","Quarter-finals":"Çeyrek final","Semi-finals":"Yarı final","Final":"Final"}
AY={a:i+1 for i,a in enumerate("January February March April May June July August September October November December".split())}
E={}
for l in open(os.path.join(os.path.dirname(os.path.abspath(__file__)),"viki_takim.tsv")): p=l.rstrip("\n").split("\t"); E[p[0]]=p
def sayfa(t):
    for n in range(3):
        try:
            p=json.loads(u.urlopen(u.Request("https://en.wikipedia.org/w/api.php?"+q.urlencode(dict(action="query",titles=t,redirects=1,prop="revisions",rvprop="content",rvslots="main",format="json",formatversion=2,maxlag=5)),headers=UA),timeout=40).read())["query"]["pages"][0]
            return p["revisions"][0]["slots"]["main"]["content"] if "revisions" in p else ""
        except Exception as e: print("HATA",t,repr(e)[:90]); time.sleep(8)
    return ""
def kutular(w):
    """Maç kutularını iç içe süslü parantezleri sayarak ayırır; her birinin turu üstündeki başlıktır."""
    w=re.sub(r"<!--.*?-->","",w,flags=re.S); tur=""; r=[]
    for m in re.finditer(r"^==+[ \t]*(.+?)[ \t]*==+[ \t]*$|\{\{\s*football box(?: collapsible)?\s*(?=[|\n])",w,re.M|re.I):
        if m[1]:
            if re.match(r"==[^=]|===[^=]",m[0]) and not m[1].startswith("Group"): tur=m[1]
            continue
        d=0; j=m.start()
        while j<len(w):
            if w[j:j+2]=="{{": d+=1; j+=2
            elif w[j:j+2]=="}}":
                d-=1; j+=2
                if not d: break
            else: j+=1
        a={}; [a.setdefault(x[1],x[2].strip()) for x in re.finditer(r"^\s*\|\s*(\w+)\s*=[ \t]*(.*)$",w[m.start():j-2],re.M)]; r.append((tur,a))
    return r
def takim(v):
    m=re.search(r"\[\[([^\]|]+)(?:\|([^\]]+))?\]\]",v); a=m[1] if m else "-"+re.sub(r"'''|\s*\(\d+\)|<.*","",v).strip()
    if not v.strip() or "inner" in a or "TBD" in a or "oser" in a: return None
    return E.get(a) or print("TAKIM YOK",a)
def zaman(a):
    g=re.search(r"(\d{1,2})(?:\s*[–-]\s*\d{1,2})?(?:\s+\w+\s*[–-]\s*\d{1,2})?\s+([A-Z][a-z]+)\s+(\d{4})",a.get("date","")); s=re.search(r"(\d{1,2}):(\d{2})",a.get("time",""))
    if not g or g[2] not in AY: return None
    t=D.datetime(int(g[3]),AY[g[2]],int(g[1]))
    # Tarihi aralık olan ya da saati yazmayan maç gece yarısı durur: uygulama saat göstermez
    if not s or re.search(r"\d\s*[–-]\s*\d",a["date"]): return t
    return t+D.timedelta(hours=int(s[1]),minutes=int(s[2]))-D.timedelta(hours=2 if "ummer" in a["time"] or "CEST" in a["time"] else 1)
os.makedirs(V+"/lig",exist_ok=True)
for no,ad_ in KUPA.items():
    M=[];T={}
    for tur,a in kutular(sayfa(ad_)):
        if tur not in TUR: continue
        x,y,z=takim(a.get("team1","")),takim(a.get("team2","")),zaman(a)
        if not x or not y or not z: continue
        sk=re.match(r"\s*(\d+)\s*[–−-]\s*(\d+)",a.get("score","")); pn=re.match(r"\s*(\d+)\s*[–−-]\s*(\d+)",a.get("penaltyscore",""))
        for t in(x,y): T[t[1]]=["T",*t[1:6]]
        nt=TUR[tur]+(f", penaltılar {pn[1]}-{pn[2]}" if pn else ", uzatmada" if sk and "a.e.t" in a.get("score","")+a.get("aet","") else "")
        M.append(["M",str(no),str(-(zlib.crc32(f"{no}{tur}{x[1]}{y[1]}".encode())%2000000000)-10),z.strftime("%Y-%m-%dT%H:%M"),"matchEnded" if sk else "preMatch",x[1],y[1],sk[1] if sk else "",sk[2] if sk else "",nt])
    M.sort(key=lambda p:p[3]); yol=f"{V}/lig/{no}.tsv"; eski=sum(l[0]=="M" for l in open(yol)) if os.path.exists(yol) else 0
    if not M or len(M)<eski*.8 and bug.month not in(7,8): print("YAZILMADI",no,len(M),eski); continue
    with open(yol,"w") as f: f.write(f"L\t{no}\t{ad}\t{bug}\n"); [f.write("\t".join(T[t])+"\n") for t in sorted(T,key=int)]; [f.write("\t".join(p)+"\n") for p in M]
    print(no,ad,"mac",len(M),"takim",len(T),"saatsiz",sum(p[3].endswith("00:00") for p in M))
