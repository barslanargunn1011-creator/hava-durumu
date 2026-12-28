import urllib.request,re,os,json,html
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True)
def al(u,cp="utf8"):
    try:
        r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=30); d=r.read(); s=r.status
    except Exception as e: d=b""; s=getattr(e,"code",str(e)[:80])
    print("AL",s,len(d),u[:150],flush=True); return d.decode(cp,"replace")
def duz(d): d=re.sub(r"(?s)<(script|style).*?</\1>","",d); return re.sub(r"[\s|]*\|[\s|]*"," | ",html.unescape(re.sub(r"<[^>]+>","|",d)))
T="https://www.tff.org/default.aspx?pageID="
d=al(T+"198","cp1254"); L=sorted(set(re.findall(r'href="[^"]*pageI[dD]=(\d+)[^"]*"[^>]*>\s*(?:<[^>]+>\s*)*([^<]{3,60})',d))); print("MENU",[x for x in L if re.search("Lig|Kupa|Puan|Fikst",x[1])])
for p in ("976","971","1535","1536","1596","142","600","203","973","977","978","979","980"):
    t=duz(al(T+p,"cp1254")); i=t.find("Puan Cetveli",3000); m=re.search(r"[^|]{5,80}Sezonu Fikstürü",t); print("  ",p,(m and m[0]) or t[t.find("Ligler | »"):][:120], "| hafta", len(re.findall(r"\d+\.Hafta",t)),"| tarih",len(re.findall(r"\d\d\.\d\d\.20\d\d",t)),"| O G B M", t.count("O | G | B | M"))
F="https://api.fifa.com/api/v3/"
j=json.loads(al(F+"competitions/all?language=en&count=800") or "{}").get("Results",[]); ist={"SCO","GRE","KSA","USA","ARG","BRA","AUT","SUI","CRO","DEN","NOR","SWE","POL","CZE","UKR","ROU","JPN","MEX","AUS","SRB","AZE","CYP"}
c=json.loads(al(F+"calendar/matches?from=2026-12-01T00:00:00Z&to=2026-12-28T00:00:00Z&language=en&count=2000") or "{}").get("Results",[])
from collections import defaultdict
g=defaultdict(list)
for m in c:
    k=(m.get("Home") or {}).get("IdCountry")
    if k in ist: g[(k,m["IdCompetition"],(m["CompetitionName"] or [{}])[0].get("Description"),m["IdSeason"],m["IdStage"])].append(m)
print("MAC",len(c))
for k,v in sorted(g.items(),key=lambda x:(x[0][0],-len(x[1])))[:90]:
    s=sum(1 for m in v if m.get("HomeTeamScore") is not None and m.get("MatchStatus")==0); print("  FIFA",k[:3],len(v),"skorlu",s)
for k,v in g.items():
    if k[2] in("Premiership","Super League 1","Saudi Pro League","Super League","Major League Soccer","Pro League") : 
        st=json.loads(al(F+f"calendar/{k[1]}/{k[3]}/{k[4]}/Standing?language=en") or "{}").get("Results",[]); print("  TABLO",k[0],k[2],len(st),[( (x["Team"]["Name"] or [{}])[0].get("Description"),x["Played"],x["Points"]) for x in st[:3]])
