"""Altı Arap liginin dün, bugün ve yarınki maçları: API-Football'un ücretsiz hesabı (günde 100 istek).
Anahtar yalnız ortam değişkeninden okunur, hiçbir çıktıya yazılmaz. Boşuna istek harcanmasın diye
bugünün listesi ancak başlamış ve bitmemiş maç varken yenilenir."""
import urllib.request as u,json,os,sys,datetime as D
K=os.environ.get("API_FOOTBALL","").strip(); Y=os.environ.get("CIKTI","canli")+"/gun.tsv"
if not K: sys.exit("Anahtar yok")
LIG={307:9011,305:9012,301:9013,233:9014,200:9015,202:9016}
T={p[0]:p[1:] for p in(l.rstrip("\n").split("\t") for l in open(os.path.join(os.path.dirname(os.path.abspath(__file__)),"gun_takim.tsv")))}
DR={"1H":"firstHalf","HT":"halfTime","2H":"secondHalf","ET":"extraTime","BT":"extraTime","P":"extraTime","LIVE":"live","INT":"live","SUSP":"live","FT":"matchEnded","AET":"matchEnded","PEN":"matchEnded","AWD":"decided","WO":"decided","PST":"postponed","CANC":"canceled","ABD":"canceled"}
simdi=D.datetime.now(D.timezone.utc).replace(tzinfo=None); bug=simdi.date(); M={}; bas=["","",""]
if os.path.exists(Y):
    for l in open(Y):
        p=l.rstrip("\n").split("\t")
        if p[0]=="G": bas=(p[1:]+["","",""])[:3]
        elif p[0]=="M" and p[3][:10]>=str(bug-D.timedelta(days=30)): M[p[2]]=p
def al(g):
    r=u.urlopen(u.Request(f"https://v3.football.api-sports.io/fixtures?date={g}",headers={"x-apisports-key":K}),timeout=40); j=json.loads(r.read())
    if j.get("errors"): print("HATA",g,j["errors"]); return False
    for k in [k for k,p in M.items() if p[3][:10]==str(g) and p[4]!="matchEnded"]: del M[k]
    n=0
    for x in j["response"]:
        i=LIG.get(x["league"]["id"])
        if not i: continue
        f,a,b,s=x["fixture"],x["teams"]["home"],x["teams"]["away"],x["goals"]; d=DR.get(f["status"]["short"],"preMatch"); var=d not in("preMatch","postponed","canceled")
        def t(z):
            v=T.get(str(z["id"])); 
            if not v: print("ESLESMEDI",i,z["id"],z["name"])
            return v or [str(950000+z["id"]),z["name"],"".join(c for c in z["name"] if c.isalpha())[:3].upper(),"",""]
        p=x["score"].get("penalty") or {}; nt=f'penaltılar {p["home"]}-{p["away"]}' if p.get("home") is not None else ""
        M[str(-f["id"])]=["M",str(i),str(-f["id"]),D.datetime.fromtimestamp(f["timestamp"],D.timezone.utc).strftime("%Y-%m-%dT%H:%M"),d,*t(a),*t(b),str(s["home"]) if var and s["home"] is not None else "",str(s["away"]) if var and s["away"] is not None else "",nt]; n+=1
    print(g,"mac",n,"kalan istek",r.headers.get("x-ratelimit-requests-remaining")); return True
az=str(simdi-D.timedelta(minutes=5))[:16].replace(" ","T")
acik=[p for p in M.values() if p[4] not in("matchEnded","decided","postponed","canceled") and p[3]<=az and p[3][:10]>=str(bug-D.timedelta(days=1))]
yeni=bas[0]!=str(bug); degis=False
if yeni:
    for n in(-1,0,1): degis|=al(bug+D.timedelta(days=n))
elif int(bas[1] or 0)<simdi.hour//6:   # günde birkaç kez saat değişikliği ve erteleme
    for n in(0,1): degis|=al(bug+D.timedelta(days=n))
elif acik:
    for g in sorted({p[3][:10] for p in acik}): degis|=al(D.date.fromisoformat(g))
if not degis: print("yenilenecek maç yok"); sys.exit(0)
os.makedirs(os.path.dirname(Y),exist_ok=True)
with open(Y,"w") as f: f.write(f"G\t{bug}\t{simdi.hour//6}\t{simdi:%Y-%m-%dT%H:%M}\n"); [f.write("\t".join(p)+"\n") for p in sorted(M.values(),key=lambda p:p[3])]
print("yazildi",len(M))
