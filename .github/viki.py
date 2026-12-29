"""Yayıncıda bulunmayan ülke kupaları: İtalya Kupası ve altı Arap ligi.
Kaynak İngilizce Vikipedi (CC BY-SA); uygulamada kupanın sayfasında yazar. Çıktı puan.py ile aynı biçimde: lig/<id>.tsv
Takım eşlemesi viki_takim.tsv: sayfa adı, takım no, ad, kısa ad, logo, slug, kademe. 900000 üstü numaralar bizde sayfası olmayan takımlardır."""
import urllib.request as u,urllib.parse as q,json,re,os,datetime as D,zlib,time,sys
UA={"User-Agent":"BurakMaclar/1.0 (https://github.com/barslanargunn1011-creator/hava-durumu; kisisel Android uygulamasi)"}; V=os.environ.get("VERI","veri"); bug=D.date.today()
s=bug.year-(bug.month<7); ad=f"{s}/{s+1}"; sz=f"{s}–{(s+1)%100:02d}"
KUPA={9001:f"{sz} Coppa Italia"}
TUR={"Preliminary round":"Ön eleme","First round":"1. tur","Second round":"2. tur","Round of 64":"Son 64","Round of 32":"Son 32","Round of 16":"Son 16","Quarter-finals":"Çeyrek final","Semi-finals":"Yarı final","Final":"Final"}
AY={a:i+1 for i,a in enumerate("January February March April May June July August September October November December".split())}
E={}
for l in open(os.path.join(os.path.dirname(os.path.abspath(__file__)),"viki_takim.tsv")): p=l.rstrip("\n").split("\t"); E[p[0]]=p
# "Al-Faisaly FC", "Al Faisaly" gibi yazılışlar aynı takımdır
duz=lambda t: re.sub(r"^al|(?:sfc|fc|sc|club)$","",re.sub(r"[^a-z0-9()]","",t.lower())); F={duz(k):v for k,v in E.items()}
tk=lambda t: E.get(t) or F.get(duz(t))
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
    return tk(a) or print("TAKIM YOK",a)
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

# ---- Arap ligleri: resmî sıra, ev-deplasman sonuç tablosu ve gol krallığı. Kaynakta maç tarihi yok.
LIGLER={9011:"Saudi Pro League",9012:"Qatar Stars League",9013:"UAE Pro League",9014:"Egyptian Premier League",9015:"Botola Pro",9016:"Tunisian Ligue Professionnelle 1"}
def temiz(w): return re.sub(r"<!--.*?-->","",w,flags=re.S)
def modul(w,ad):
    """{{#invoke:<ad>|main ...}} çağrısının alanları; ilk çağrı esas alınır."""
    m=re.search(r"\{\{\s*#invoke:\s*"+ad,w,re.I)
    if not m: return {}
    d=0; j=m.start(); p=[]; son=j; k=0
    while j<len(w):
        x=w[j:j+2]
        if x in("{{","[["): d+=1; j+=2; continue
        if x in("}}","]]"):
            d-=1
            if not d: p.append(w[son:j]); break
            j+=2; continue
        if w[j]=="|" and d==1: p.append(w[son:j]); son=j+1
        j+=1
    return {a.strip():b.strip() for a,b in(y.split("=",1) for y in p[1:] if "=" in y)}
def tablo(w):
    """Vikipedi tablosunu birleşik hücreleri açarak satırlara çevirir."""
    i=w.find("{|"); s=w.find("\n|}",i)
    if i<0: return []
    r=[]; tut={}
    for sat in re.split(r"\n\|-[^\n]*",w[i:s])[0:]:
        h=[]
        for l in sat.split("\n"):
            l=l.strip()
            if not l or l[0] not in "|!" or l[:2] in("|+",): continue
            h+=re.split(r"\|\|(?![^\[]*\]\])|!!",l[1:])
        if not h: continue
        c=[]; h=h[::-1]; n=0
        while h or n in tut:
            if n in tut:
                v,k=tut[n]; c.append(v); 
                if k>1: tut[n]=(v,k-1)
                else: del tut[n]
            else:
                x=h.pop(); a=re.match(r"^([^\[\{|]*=[^\[\{|]*)\|(?!\|)(.*)$",x,re.S); v=a[2] if a else x; k=re.search(r'rowspan\s*=\s*"?(\d+)',a[1]) if a else None
                v=v.strip(); c.append(v)
                if k and int(k[1])>1: tut[n]=(v,int(k[1])-1)
            n+=1
        r.append(c)
    return r
yazi=lambda v: re.sub(r"'''?|\s+"," ",re.sub(r"\{\{[^{}]*\}\}|<ref.*?(?:/>|</ref>)|<[^>]*>","",re.sub(r"\[\[(?:[^\]|]*\|)?([^\]]*)\]\]",r"\1",v),flags=re.S)).strip()
HAK=(("champions league elite","Champions","Asya Şampiyonlar Ligi Elite"),("champions league two","Europa","Asya Şampiyonlar Ligi 2"),("caf champions","Champions","Afrika Şampiyonlar Ligi"),("caf confederation","Europa","Afrika Konfederasyon Kupası"),("gulf","Conference","Körfez Şampiyonlar Ligi"),
     ("relegation play","Relegation_PO","Düşme barajı"),("relegation round","Relegation_G","Düşme grubu"),("relegation","Relegation","Küme düşme"),("championship","Champions_G","Şampiyonluk grubu"))
def hak(t): 
    t=t.lower(); return next(((a,b) for k,a,b in HAK if k in t),("",""))
for no,lg in LIGLER.items():
    w=temiz(sayfa(f"{sz} {lg}")); y=temiz(sayfa(f"Template:{sz} {lg} table")) if w and not re.search(r"#invoke:\s*sports table",w,re.I) else w
    P,R=modul(y,"sports table"),modul(w,"sports results")
    if not P and not R: print("YAZILMADI",no,"sayfa boş"); continue
    # Sıralama ile sonuç tablosu aynı takıma ayrı kısaltma verebilir
    KP,KR={},{}
    for d,kod in((P,KP),(R,KR)):
        for a,b in d.items():
            m=re.match(r"name_(\w+)$",a); x=re.search(r"\[\[([^\]|]+)",b) if m else None
            if m: kod[m[1]]=tk(x[1].strip() if x else "-"+yazi(b)) or print("TAKIM YOK",no,b)
    sira=[x.strip() for x in P.get("team_order","").split(",") if x.strip()] or [P[f"team{n}"] for n in range(1,40) if P.get(f"team{n}")]
    S=[]; T={}; sayi=lambda a:int(re.match(r"-?\d+",P.get(a,"").strip() or "0")[0]) if re.match(r"-?\d+",P.get(a,"").strip() or "0") else 0
    for n,c in enumerate(sira,1):
        t=KP.get(c) or KR.get(c)
        if not t: print("KOD YOK",no,c); continue
        T[t[1]]=t; q_=P.get(f"result{n}","") or P.get(f"result_{c}",""); h=hak(P.get("text_"+q_,"")) if q_ else ("",""); h=("Relegation_G","Düşme grubu") if no==9014 and "Releg" in h[0] else h
        S.append(["S",t[1]]+[str(sayi(f"{k}_{c}")) for k in("win","draw","loss","gf","ga","adjust_points")]+list(h))
    M=[]
    for a,b in R.items():
        m=re.match(r"match_([A-Z0-9]+)_([A-Z0-9]+)$",a); s_=re.match(r"\D{0,40}?(\d+)\s*[–−-]\s*(\d+)",yazi(b)) if m else None
        e,d=(KR.get(m[1]) or KP.get(m[1]),KR.get(m[2]) or KP.get(m[2])) if s_ else (None,None)
        if e and d: M.append(["R",e[1],d[1],s_[1],s_[2]]); T[e[1]]=e; T[d[1]]=d
    K=[]; i=re.search(r"^=+\s*(?:Top\s*)?(?:goal\s*)?-?scorers\s*=+\s*$",w,re.M|re.I)
    if i:
        g=tablo(w[i.end():]); b=[x.lower() for x in map(yazi,g[0])] if g else []
        bul=lambda *k: next((n for n,x in enumerate(b) if any(z in x for z in k)),-1); o,c,s_=bul("player","scorer"),bul("club","team"),next((n for n,x in enumerate(b) if x.startswith("goals") and "scor" not in x),-1)
        if min(o,c,s_)>=0:
            for x in g[1:]:
                if len(x)<=max(o,c,s_): continue
                gs=re.match(r"\d+",yazi(x[s_])); kl=re.search(r"\[\[([^\]|]+)",x[c]); ka=yazi(x[c]); t=tk(kl[1].strip()) if kl else None; t=t or next((z for z in T.values() if z[2].lower().replace("-"," ")==ka.lower().replace("-"," ")),None)
                if gs and yazi(x[o]): K.append(["K",yazi(x[o]),t[1] if t else "0",t[2] if t else ka,gs[0]])
    yol=f"{V}/lig/{no}.tsv"; eski=sum(l[0]=="S" for l in open(yol)) if os.path.exists(yol) else 0
    if len(S)<max(8,eski*.8): print("YAZILMADI",no,len(S),eski); continue
    gu=(P.get("update") or "").strip(); gg=re.match(r"(\d{1,2}) ([A-Z][a-z]+) (\d{4})",gu); gu=f"{gg[3]}-{AY[gg[2]]:02d}-{int(gg[1]):02d}" if gg and gg[2] in AY else ""
    with open(yol,"w") as f: f.write(f"L\t{no}\t{ad}\t{bug}\t{gu}\n"); [f.write("\t".join(["T",*t[1:6]])+"\n") for t in T.values()]; [f.write("\t".join(p)+"\n") for p in S+M+K]
    print(no,lg,"sira",len(S),"sonuc",len(M),"gol",len(K),"guncel",gu)
