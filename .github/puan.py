"""Kaynakta puan tablosu olmayan liglerin maçları. Uygulama tabloyu bunlardan hesaplar.
Çıktı: lig/<id>.tsv (bu sezonun maçları ve takımları). Arşiv: maclar.tsv."""
import urllib.request,datetime as D,json,time,os,sys
from concurrent.futures import ThreadPoolExecutor
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}; S="https://beinsports.com.tr"; V=os.environ.get("VERI","veri"); bug=D.date.today()
# Yarı sezonu ayrı numarayla gelen ligler tek sayfada toplanır; en son başlayan yarı gösterilir
ES={115:9,52:408,77:89}
# id: sezonun başladığı ay
LIG={8:7,40:7,79:7,24:7,101:7,65:7,85:7,100:7,95:7,54:7,96:7,103:7,55:9,84:1,87:1,83:1,14:1,91:1,74:1,92:7,9:0,408:0,89:0,
     # Ülke ve kıta kupaları ile tablosu hesaplanan üç alt lig
     61:8,411:7,34:7,23:7,62:7,93:7,6:7,53:7,63:7,57:7,72:7,3:1,117:0,102:7,82:1,76:1}
def gun(d):
    for n in range(3):
        time.sleep(.3)
        try: return json.loads(urllib.request.urlopen(urllib.request.Request(f"{S}/api/livescore?d={d}&s=0",headers=UA),timeout=30).read())
        except Exception as e: h=e; time.sleep(3)
    print("HATA",d,h); return {}
tem=lambda s:str("" if s is None else s).replace("\t"," ").replace("\n"," ").strip()
M={}; T={}; yol=V+"/maclar.tsv"
if os.path.exists(yol):
    for r in open(yol):
        p=r.rstrip("\n").split("\t")
        if p[0]=="T": T[p[1]]=p
        elif p[0]=="M": M[p[2]]=p
# Listeye yeni lig eklenince arşiv bir kez baştan taranır
im=V+"/ligler.txt"; eski=set(open(im).read().split()) if os.path.exists(im) else set(); ilk=not M or bool({str(x) for x in LIG}-eski); aralik=range(-370 if ilk else -5,15); hata=0
with ThreadPoolExecutor(3) as p:
    for j in p.map(gun,[bug+D.timedelta(days=n) for n in aralik]):
        g=(j.get("Data") or {}).get("scores") if j else None
        if g is None: hata+=1; continue
        for x in g:
            l=x.get("league") or {}; i=l.get("id")
            if ES.get(i,i) not in LIG or l.get("sportId") not in(None,0,1): continue
            for m in x.get("matches") or []:
                a,b,s=m.get("homeTeam") or {},m.get("awayTeam") or {},m.get("score") or {}
                if not a.get("id") or not b.get("id"): continue
                for t in(a,b): T[str(t["id"])]=["T",str(t["id"]),tem(t.get("name")),tem(t.get("abbreviation")),tem(t.get("logo")),tem(t.get("rewriteId"))]
                k=str(m.get("matchId") or m.get("id")); M[k]=["M",str(i),k,tem(m.get("matchDate"))[:16],tem(m.get("liteMatchStatus")),str(a["id"]),str(b["id"]),tem(s.get("homeScore")),tem(s.get("awayScore"))]
if hata>len(aralik)*.3: sys.exit("Kaynak cevap vermiyor, yazılmadı")
sinir=str(bug-D.timedelta(days=400)); M={k:p for k,p in M.items() if p[3]>=sinir}
os.makedirs(V+"/lig",exist_ok=True)
for i,ay in LIG.items():
    v=sorted((p for p in M.values() if ES.get(int(p[1]),int(p[1]))==i),key=lambda p:p[3])
    oyn=[p for p in v if p[4]=="matchEnded"]
    if not oyn: print("BOS",i); continue
    son=oyn[-1]; g=D.date.fromisoformat(son[3][:10])
    if ay==0: v=[p for p in v if p[1]==son[1]]; bas=[p for p in v if p[3][:10]>=str(g-D.timedelta(days=200))]; v=bas
    else: b=D.date(g.year-(g.month<ay),ay,1); v=[p for p in v if p[3][:10]>=str(b)]
    y=int(v[0][3][:4]); ad=f"{y}/{y+1}" if ay in(7,9) and i!=92 or i==92 else str(y)
    tk={t for p in v for t in p[5:7]}
    with open(f"{V}/lig/{i}.tsv","w") as f:
        f.write(f"L\t{i}\t{ad}\t{bug}\n"); [f.write("\t".join(T[t])+"\n") for t in sorted(tk,key=int)]; [f.write("\t".join(p)+"\n") for p in v]
    print(i,ad,v[0][3][:10],v[-1][3][:10],"mac",len(v),"takim",len(tk))
with open(yol,"w") as f:
    kul={t for p in M.values() for t in p[5:7]}
    for k in sorted(kul,key=int): f.write("\t".join(T[k])+"\n")
    for k in sorted(M,key=int): f.write("\t".join(M[k])+"\n")
open(im,"w").write(" ".join(map(str,LIG)))
print("arsiv",len(M),"hata",hata)
