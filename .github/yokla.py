import urllib.request,re,os,json
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)","Accept":"text/html,application/json"}
os.makedirs("c",exist_ok=True)
def al(u,n=None,b=False):
    try:
        r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=30); d=r.read(); s=r.status; t=r.headers.get("Content-Type")
    except Exception as e: d=b""; s=getattr(e,"code",str(e)[:80]); t=""
    print("AL",s,len(d),t,u[:150],flush=True)
    if n: open("c/"+n,"wb").write(d)
    return d if b else d.decode("utf8","replace")
T="https://www.tbf.org.tr"
import sys; sys.path.insert(0,".github")
from nuxt import coz,sh
B="https://www.championsleague.basketball"
def rsc(h): return "".join(json.loads('"'+x+'"') for x in re.findall(r'self\.__next_f\.push\(\[1,"((?:[^"\\]|\\.)*)"\]\)',h))
from collections import Counter
h=al(B+"/en/games/136223-VILN-SAB"); t=rsc(h)
print("GORSEL",Counter(re.sub(r'\d+','N',x) for x in re.findall(r'https://assets\.fiba\.basketball/image/upload/[^"\\\s?]{5,140}',h+t)).most_common(25))
print("OGELER",sorted(set(re.findall(r'(?:headshot|logo|flag)[a-z_]*--[a-z]+_\d+[^"\\\s?]{0,40}',h+t)))[:20])
for k in ('"personId":189095','"gameDetails":','"gameInformation"','"teamAPlayers"','"roster":'):
    for m in list(re.finditer(re.escape(k),t))[:2]: print("@@",k,m.start(),t[max(0,m.start()-250):m.start()+450].replace("\n"," "))
print(re.findall(r'"([A-Za-z]{3,30})":\[\{"personId"',t))
E="https://api-live.euroleague.net/"
for n,u in (("lead","v3/competitions/E/statistics/players/leaders?category=Score&SeasonCode=E2026&SeasonMode=Single&StatisticMode=PerGame&limit=10"),("lead2","v2/competitions/E/seasons/E2026/leaders"),("ust","v3/competitions/U/seasons/U2026/rounds/10/basicstandings"),("uround","v2/competitions/U/seasons/U2026/rounds"),("eround","v2/competitions/E/seasons/E2026/rounds"),("plst","v3/competitions/E/statistics/players/traditional?SeasonMode=Single&SeasonCode=E2026&StatisticMode=PerGame&limit=5"),("clubs","v2/competitions/E/seasons/E2026/clubs"),("ppl","v2/competitions/E/seasons/E2026/clubs/IST/people")):
    d=al(E+u,"el_"+n+".json"); print("  ",n,d[:900])
for p in ("ribaund","asist","top-calma","blok","verimlilik","mvp","uclu","ucluk"):
    h=al("https://www.tbf.org.tr/ligler/bsl-2026-2027/liderler/"+p); m=re.search(r'<script[^>]*id="__NUXT_DATA__"[^>]*>(.*?)</script>',h,re.S)
    if m: open("/tmp/a.json","w").write(m[1]); print("  ",p,[k for k in coz("/tmp/a.json")["data"] if "leaders" in k])
print("LINK",sorted(set(re.findall(r'liderler/([a-z0-9-]+)',h))))
