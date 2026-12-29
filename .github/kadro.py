"""beIN'de kadrosu olmayan takımların güncel kadrosu: İngilizce Wikipedia'daki "Current squad" bölümü (CC BY-SA). Çıktı: kadro/<takım no>.tsv (no, mevki, ad, ülke)"""
import urllib.request as u,urllib.parse as q,json,re,os,time,html
UA={"User-Agent":"BurakMaclar/1.0 (https://github.com/barslanargunn1011-creator/hava-durumu; kisisel Android uygulamasi)"}; V=os.environ.get("VERI","veri")+"/kadro"; os.makedirs(V,exist_ok=True)
def api(**k):
    x="https://en.wikipedia.org/w/api.php?"+q.urlencode({**k,"format":"json","formatversion":2,"maxlag":5})
    for n in range(5):
        time.sleep(.6)
        try:
            j=json.loads(u.urlopen(u.Request(x,headers=UA),timeout=60).read())
            if "error" in j: raise ValueError(j["error"].get("code"))
            return j
        except Exception as e:
            if n==4: raise
            time.sleep(8*(n+1))
def duz(s):
    s=re.sub(r"<ref.*?(</ref>|/>)|<!--.*?-->","",s,flags=re.S)
    s=re.sub(r"\{\{\s*sort\s?name\s*\|([^|}]*)\|([^|}]*)[^}]*\}\}",r"\1 \2",s,flags=re.I); s=re.sub(r"\{\{\s*(?:nowrap|nobold|small|lang\|\w+)\s*\|([^}]*)\}\}",r"\1",s,flags=re.I)
    s=re.sub(r"\[\[(?:[^|\]]*\|)?([^\]]*)\]\]",r"\1",s); s=re.sub(r"\{\{[^}]*\}\}","",s); return re.sub(r"\s+"," ",html.unescape(re.sub(r"<[^>]+>|'''?","",s))).strip()
P={"GK":"K","DF":"D","MF":"O","FW":"F"}
def sablonlar(w):
    for m in re.finditer(r"\{\{\s*(?:fs player|football squad player|fs2 player|efs player|extended football squad player)\s*[|\n]",w,re.I):
        i=m.end()-1; d=2
        while i<len(w) and d>0:
            if w[i:i+2]=="{{" : d+=2; i+=2
            elif w[i:i+2]=="}}": d-=2; i+=2
            else: i+=1
        yield m.start(),w[m.end():i-2]
def alanlar(s):
    r={}; d=0; p=""; l=[]
    for c in s:
        if c in "[{": d+=1
        elif c in "]}": d-=1
        if c=="|" and d==0: l.append(p); p=""
        else: p+=c
    for x in l+[p]:
        if "=" in x: a,b=x.split("=",1); r[a.strip().lower()]=b.strip()
    return r
KOTU=re.compile(r"loan|reserve|academy|former|retired|youth|under-|U\d\d|women|other players|second team|B team|notable|captain|coach|staff|development|international",re.I); IYI=re.compile(r"squad|players|roster|first[- ]team",re.I)
def kadro(w):
    bas=[(m.start(),len(m[1]),duz(m[2])) for m in re.finditer(r"^(=+)\s*(.*?)\s*=+\s*$",w,re.M)]; B={}
    for k,s in sablonlar(w):
        b=[x for x in bas if x[0]<k]; ad=b[-1][2] if b else ""; a=alanlar(s); n=duz(a.get("name",a.get("first","")+" "+a.get("last","")))
        if a.get("last") and not a.get("name"): n=duz(a.get("first","")+" "+a["last"])
        o=duz(a.get("other",""))
        if n and not re.search(r"on loan (?:at|to)",o,re.I): B.setdefault((b[-1][0] if b else 0,ad),[]).append((re.sub(r"\D","",a.get("no",""))[:2],P.get(duz(a.get("pos","")).upper()[:2],""),n,duz(a.get("nat",""))))
    I=[(k,v) for k,v in B.items() if len(v)>=11 and not KOTU.search(k[1])]
    return (max((x for x in I if IYI.search(x[0][1])),key=lambda x:len(x[1]),default=None) or (I[0] if I else (0,[])))[1]
T=[r.rstrip("\n").split("\t") for r in open(os.path.dirname(os.path.abspath(__file__))+"/kadro.tsv")]; ok=0; yok=[]
for i in range(0,len(T),20):
    G=T[i:i+20]; j=api(action="query",titles="|".join(x[2] for x in G),redirects=1,prop="revisions",rvprop="content",rvslots="main")["query"]; Y={}
    for a in("normalized","redirects"):
        for r in j.get(a,[]): Y[r["from"]]=r["to"]
    S={p["title"]:p["revisions"][0]["slots"]["main"]["content"] for p in j["pages"] if "revisions" in p}
    for k,ad,t in G:
        while t in Y: t=Y[t]
        w=S.get(t,""); l=kadro(w)
        if not l:
            # Kadro ayrı şablonda duran takımlar
            m=re.search(r"\{\{\s*((?:[^{}|\n]*?)(?:current )?(?:squad|roster)[^{}|\n]*)\s*\}\}",w,re.I)
            if m:
                try: p=api(action="query",titles="Template:"+m[1].strip(),redirects=1,prop="revisions",rvprop="content",rvslots="main")["query"]["pages"][0]; l=kadro(p["revisions"][0]["slots"]["main"]["content"]) if "revisions" in p else []
                except Exception: pass
        if len(l)<11: yok.append(ad+"|"+t); continue
        ok+=1; open(f"{V}/{k}.tsv","w").write(f"V\t{t}\n"+"\n".join("\t".join(x) for x in dict.fromkeys(l))+"\n")
print("KY kadro",ok,"/",len(T)); print("KY yok",yok)
if ok<len(T)*.4: raise SystemExit(1)
