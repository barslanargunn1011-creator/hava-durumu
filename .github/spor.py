"""Voleybol (tvf.org.tr puan durumu ve genel fikstür dosyası) ve Formula 1 (Jolpica açık verisi). Çıktı: spor/voleybol.tsv, spor/f1.tsv"""
import urllib.request as u,re,os,io,time,json,datetime as D,html,zipfile,xml.etree.ElementTree as ET,sys
UA={"User-Agent":"BurakMaclar/1.0 (https://github.com/barslanargunn1011-creator/hava-durumu; kisisel Android uygulamasi)"}; V=os.environ.get("VERI","veri")+"/spor"; os.makedirs(V,exist_ok=True); bug=D.date.today()
def al(x):
    for n in range(3):
        try: time.sleep(.5); return u.urlopen(u.Request(x,headers=UA),timeout=40).read()
        except Exception as e: h=e; time.sleep(4*(n+1))
    raise h
tem=lambda s:re.sub(r"\s+"," ",str("" if s is None else s)).strip()
def yaz(ad,l,en):
    if len(l)<en: print("AZ",ad,len(l)); return False
    open(f"{V}/{ad}","w").write("\n".join("\t".join(tem(y) for y in x) for x in l)+"\n"); print("OK",ad,len(l)); return True
def tablo(b):
    """xlsx'i ek paket olmadan okur: satırlar {sütun harfi: değer}"""
    z=zipfile.ZipFile(io.BytesIO(b)); n={"m":"http://schemas.openxmlformats.org/spreadsheetml/2006/main"}
    s=["".join(t.text or "" for t in x.iter("{%s}t"%n["m"])) for x in ET.fromstring(z.read("xl/sharedStrings.xml")).findall("m:si",n)]
    for r in ET.fromstring(z.read("xl/worksheets/sheet1.xml")).iter("{%s}row"%n["m"]):
        d={}
        for c in r:
            v=c.find("m:v",n); i=c.find("m:is",n); k=re.match("[A-Z]+",c.get("r"))[0]
            if i is not None: d[k]="".join(t.text or "" for t in i.iter("{%s}t"%n["m"]))
            elif v is not None: d[k]=s[int(v.text)] if c.get("t")=="s" else v.text
        yield d
def voleybol():
    L=[]
    for kod,ad in(("VSL","sultanlar-ligi"),("SGEL","efeler-ligi")):
        h=al("https://tvf.org.tr/lig/"+ad).decode("utf8","ignore"); n=0
        for r in re.findall(r"<tr[^>]*>(?:(?!</tr>).)*?TakimLogo.*?</tr>",h,re.S):
            t=[tem(html.unescape(re.sub(r"<[^>]+>"," ",x))) for x in re.findall(r"<td[^>]*>(.*?)</td>",r,re.S)]
            if len(t)<18 or not t[0].isdigit(): continue
            n+=1; L.append(["P",kod,t[0],t[1],re.search(r'src="([^"]+)"',r)[1],(re.search(r"--row-accent:\s*(#\w+)",r) or ["",""])[1]]+t[2:])
        print(kod,n)
    y=bug.year-(bug.month<7); x=list(tablo(al(f"https://tvf.org.tr/_dosyalar/Lig_Sezon_Arsivi/Genel_Fiksturler/{y}-{y+1}_genel_fikstur.xlsx"))); b={tem(v):k for k,v in x[0].items()}
    for r in x[1:]:
        g=lambda a:r.get(b.get(a,""),"")
        lig=tem(g("LİG")); 
        if lig in("UP2","BVA CUP","MG","") or tem(g("KATEGORİ")) not in("BYK",""): continue
        try: t=D.date(1899,12,30)+D.timedelta(days=int(float(g("TARİH"))))
        except ValueError: continue
        try: s=round(float(g("SAAT"))*1440); saat=f"{s//60:02d}:{s%60:02d}"
        except ValueError: saat=""
        if g("A TAKIMI") and g("B TAKIMI"): L.append(["M",f"{t} {saat}".strip(),lig,g("E-K"),g("A TAKIMI"),g("B TAKIMI"),g("SONUÇ"),g("SALON (ŞEHİR*)"),g("İL (ÜLKE*)"),g("TV"),tem(g("HAFTA")).split(".")[0],g("TÜR"),tem(g("GRUP")).split(".")[0]])
    yaz("voleybol.tsv",[["V",bug]]+L,150)
def f1():
    A="https://api.jolpi.ca/ergast/f1/"; j=lambda x:json.loads(al(A+x))["MRData"]
    for y in(bug.year,bug.year-1):
        T=j(f"{y}/?limit=100")["RaceTable"]["Races"]
        if T: break
    L=[["V",y]]
    for r in T:
        c=r["Circuit"]; L.append(["Y",r["round"],r["raceName"],c["Location"]["country"],c["Location"]["locality"],c["circuitName"],r["date"]+" "+r.get("time","")[:5]]+[f"{k}={r[k]['date']} {r[k].get('time','')[:5]}" for k in("FirstPractice","SecondPractice","ThirdPractice","SprintQualifying","Sprint","Qualifying") if k in r])
    for s in j(f"{y}/driverstandings/?limit=100")["StandingsTable"]["StandingsLists"][:1]:
        for d in s["DriverStandings"]:
            p=d["Driver"]; t=(d.get("Constructors") or [{}])[-1]; L.append(["D",d.get("position",""),p["givenName"]+" "+p["familyName"],p.get("code",""),p.get("permanentNumber",""),p.get("nationality",""),t.get("name",""),t.get("constructorId",""),d["points"],d["wins"],p["driverId"]])
    for s in j(f"{y}/constructorstandings/?limit=100")["StandingsTable"]["StandingsLists"][:1]:
        for d in s["ConstructorStandings"]: t=d["Constructor"]; L.append(["C",d.get("position",""),t["name"],t["constructorId"],d["points"],d["wins"]])
    o=0
    while True:
        m=j(f"{y}/results/?limit=100&offset={o}")
        for r in m["RaceTable"]["Races"]:
            for d in r["Results"]: L.append(["R",r["round"],d["position"],d["Driver"]["givenName"]+" "+d["Driver"]["familyName"],d["Constructor"]["name"],d["Constructor"]["constructorId"],(d.get("Time") or {}).get("time") or d["status"],d["points"],d["grid"],"1" if (d.get("FastestLap") or {}).get("rank")=="1" else ""])
        o+=100
        if o>=int(m["total"]) or o>2000: break
    yaz("f1.tsv",L,20)
def eski(ad):
    try: return [r.rstrip("\n").split("\t") for r in open(f"{V}/{ad}")]
    except OSError: return []
def motogp():
    A="https://api.motogp.pulselive.com/motogp/v1/results/"; j=lambda x:json.loads(al(A+x)); S=[x for x in j("seasons") if x["year"]<=bug.year+1]; S.sort(key=lambda x:-x["year"])
    for z in S:
        b=[e for e in j(f"events?seasonUuid={z['id']}&isFinished=true") if not e.get("test")]
        if b: break
    # Yeni sezonun ilk yarışı bitene kadar biten sezon gösterilir
    n=[e for e in j(f"events?seasonUuid={z['id']}&isFinished=false") if not e.get("test")]; T=sorted(b+n,key=lambda e:e["date_end"]); y=z["year"]
    es=eski("motogp.tsv"); es=es if es and es[0][1]==str(y) else []; kat=next(k["id"] for k in j(f"categories?seasonUuid={z['id']}") if k["name"].startswith("MotoGP")); L=[["V",y]]; R=[]; bit={e["id"] for e in b}
    for i,e in enumerate(T,1):
        s=[]; hz=[r for r in es if r[0]=="R" and r[1]==str(i)]; yy=next((r for r in es if r[0]=="Y" and r[1]==str(i) and r[4]==e["circuit"]["place"]),None)
        if yy and e["id"] in bit and hz: L.append(yy); R+=hz; continue
        for x in j(f"sessions?eventUuid={e['id']}&categoryUuid={kat}"):
            d=x["date"][:16].replace("T"," "); 
            if x["type"] in("RAC","SPR","Q","PR"): s.append((x["type"]+(str(x.get("number") or "") if x["type"]=="Q" else ""),d,x["id"]))
        yar=next((d for t,d,_ in s if t=="RAC"),e["date_end"]+" 12:00"); L.append(["Y",i,e["name"].title(),e["country"]["name"],e["circuit"]["place"],e["circuit"]["name"],yar]+[f"{t}={d}" for t,d,_ in s if t!="RAC"])
        for t,d,q in s:
            if t in("RAC","SPR") and e["id"] in bit:
                for c in j(f"session/{q}/classification?test=false")["classification"]:
                    R.append(["R" if t=="RAC" else "S",i,c.get("position") or "",c["rider"]["full_name"],(c.get("team") or {}).get("name",""),(c.get("constructor") or {}).get("name",""),(c.get("time") if c.get("position")==1 else "+"+c["gap"]["first"]) if c.get("status")=="INSTND" and c.get("position") else c.get("status",""),c.get("points") or 0,0,"",c["rider"].get("number","")])
    top={}; mar={}
    for r in R:
        k=r[3]; x=top.setdefault(k,[0,0,r[4],r[5],r[10] if len(r)>10 else ""]); x[0]+=int(float(r[7])); x[1]+=r[0]=="R" and str(r[2])=="1"; x[2],x[3]=r[4],r[5]
    for y0 in{(r[0],str(r[1])) for r in R}:
        en={}
        for r in R:
            if (r[0],str(r[1]))==y0: en[r[5]]=max(en.get(r[5],0),int(float(r[7])))
        for k,v in en.items(): mar.setdefault(k,[0,0])[0]+=v
    for r in R:
        if r[0]=="R" and str(r[2])=="1": mar[r[5]][1]+=1
    for n0,(k,x) in enumerate(sorted(top.items(),key=lambda a:(-a[1][0],-a[1][1])),1): L.append(["D",n0,k,"",x[4],"",x[2],x[3],x[0],x[1],""])
    for n0,(k,x) in enumerate(sorted(mar.items(),key=lambda a:-a[1][0]),1): L.append(["C",n0,k,k,x[0],x[1]])
    yaz("motogp.tsv",L+R,60)
def nfl():
    import csv; from zoneinfo import ZoneInfo as Z
    g=list(csv.DictReader(io.StringIO(al("https://github.com/nflverse/nfldata/raw/master/data/games.csv").decode()))); y=max(int(x["season"]) for x in g if x["home_score"]); L=[["V",y]]
    son={x[a] for x in g if x["season"]==str(y) for a in("home_team","away_team")}
    for t in csv.DictReader(io.StringIO(al("https://github.com/nflverse/nflverse-data/releases/download/teams/teams_colors_logos.csv").decode())):
        if t["team_abbr"] in son: L.append(["T",t["team_abbr"],t["team_name"],t["team_nick"],t["team_conf"],t["team_division"],re.sub(r"/\d+px-","/250px-",t["team_logo_wikipedia"])])
    for x in g:
        if x["season"]!=str(y): continue
        d=D.datetime.fromisoformat(x["gameday"]+" "+(x["gametime"] or "13:00")).replace(tzinfo=Z("America/New_York"))
        L.append(["M",x["week"],x["game_type"],int(d.timestamp()),x["away_team"],x["away_score"],x["home_team"],x["home_score"],x["overtime"],x["stadium"]])
    yaz("nfl.tsv",L,200)
def ufc():
    K=lambda t:tem(html.unescape(re.sub(r"<[^>]+>"," ",t))); B="https://www.ufc.com"; h=al(B+"/events").decode("utf8","ignore"); es=eski("ufc.tsv"); var={r[1] for r in es if r[0]=="F" and r[8]}; L=[["V",bug]]; gor=set()
    for p in re.split(r'<div class="c-card-event--result__info">',h)[1:]:
        u0=re.search(r'href="(/event/[^"#]+)',p); t=re.search(r'data-main-card-timestamp="(\d+)"',p)
        if not u0 or not t or u0[1] in gor: continue
        gor.add(u0[1]); k=u0[1].split("/")[-1]; al_=lambda c:K((re.search(c,p,re.S) or ["",""])[1]); no=re.match(r"ufc-(\d+)$",k)
        L.append(["E",k,("UFC "+no[1]) if no else "UFC Fight Night" if "fight-night" in k else "UFC",al_(r'headline">(.*?)</h3>'),t[1],al_(r"<h5>(.*?)</h5>"),al_(r'class="locality">(.*?)</span>'),al_(r'class="country">(.*?)</span>')])
        gec=int(t[1])<time.time()-43200
        if gec and k in var: L+=[r for r in es if r[0]=="F" and r[1]==k]; continue
        try: e=al(B+u0[1]).decode("utf8","ignore")
        except Exception as x: print("UFC yok",k,str(x)[:50]); continue
        yer=sorted((m.start(),a) for a,q in(("Ana kart",'id="main-card"'),("Ön eleme",'id="prelims-card"'),("Erken ön eleme",'id="early-prelims"')) for m in list(re.finditer(q,e))[:1]); fid=set()
        for m in re.finditer(r'<div class="c-listing-fight" data-fmid="(\d+)".*?(?=<div class="c-listing-fight" data-fmid|<footer|$)',e,re.S):
            if m[1] in fid: continue
            fid.add(m[1]); f=m[0]; bol=[a for q,a in yer if q<m.start()]; g=lambda c:K((re.search(c,f,re.S) or ["",""])[1])
            ad=[g(rf'corner-name--{c}">(.*?)</div>') for c in("red","blue")]; re_=[(re.search(rf'corner-image--{c}">.*?<img src="([^"]+)"',f,re.S) or ["",""])[1] for c in("red","blue")]
            ou=[g(rf'corner-body--{c}">.*?c-listing-fight__outcome[ -]*[a-z-]*">(.*?)</div>') for c in("red","blue")]; ka="K" if "win" in ou[0].lower() else "M" if "win" in ou[1].lower() else "B" if any("draw" in o.lower() for o in ou) else "N" if any("no contest" in o.lower() for o in ou) else ""
            if all(ad): L.append(["F",k,bol[-1] if bol else "Ana kart",g(r'class-text">(.*?)</div>'),ad[0],ad[1],re_[0],re_[1],ka,g(r'result-text round">(.*?)</div>'),g(r'result-text time"[^>]*>(.*?)</div>'),g(r'result-text method">(.*?)</div>')])
    yaz("ufc.tsv",L,15)
def tenis():
    A="https://api.wtatennis.com/tennis/"; j=lambda x:json.loads(al(A+x)); L=[["V",bug]]
    for r in j("players/ranked?page=0&pageSize=100&type=rankSingles&sort=asc&metric=SINGLES"): L.append(["R",r["ranking"],r["player"]["fullName"],r["player"]["countryCode"],r["points"],r.get("movement") or 0])
    for x in j(f"tournaments/?page=0&pageSize=80&excludeLevels=ITF&from={bug-D.timedelta(days=45)}&to={bug+D.timedelta(days=150)}").get("content",[]):
        i=x["tournamentGroup"]["id"]; b,s=D.date.fromisoformat(x["startDate"]),D.date.fromisoformat(x["endDate"]); L.append(["T",i,x["title"].split(" - ")[0],x["tournamentGroup"].get("level",""),x.get("city") or "",x.get("country") or "",b,s,x.get("surface") or ""])
        if b-D.timedelta(days=2)<=bug<=s+D.timedelta(days=3):
            try: M=j(f"tournaments/{i}/{x['year']}/matches?states=L,C,U,F,P")["matches"]
            except Exception as h: print("TENIS yok",i,str(h)[:60]); continue
            for m in M:
                if m.get("DrawMatchType")!="S" or m.get("DrawLevelType")!="M": continue
                st=[f"{m.get(f'ScoreSet{n}A') or ''}-{m.get(f'ScoreSet{n}B') or ''}" for n in range(1,4)]
                L.append(["M",i,(m.get("MatchTimeStamp") or "")[:16],m.get("MatchState"),m.get("RoundID"),(m.get("PlayerNameFirstA","")+" "+m.get("PlayerNameLastA","")),m.get("PlayerCountryA"),(m.get("PlayerNameFirstB","")+" "+m.get("PlayerNameLastB","")),m.get("PlayerCountryB")," ".join(q for q in st if q!="-"),m.get("Winner") or ""])
    yaz("tenis.tsv",L,90)
IS=(voleybol,f1,motogp,nfl,ufc,tenis); h=0
for f in IS:
    try: f()
    except Exception as e: h+=1; print("HATA",f.__name__,repr(e)[:200])
sys.exit(h==len(IS))
