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
def nuxt(n,h):
    m=re.search(r'<script[^>]*id="__NUXT_DATA__"[^>]*>(.*?)</script>',h,re.S)
    if not m: print("NUXT YOK",n); return {}
    open("/tmp/"+n+".json","w").write(m[1]); d=coz("/tmp/"+n+".json")["data"]; print("NUXT",n,list(d)); return d
d=nuxt("ana",al(T+"/")); mid=None
for k,v in d.items():
    if "atch" in k: print("--",k); sh(v); a=json.dumps(v,default=str); m=re.findall(r'"(?:matchId|macId|mac_ID|musabaka_ID|id)": (\d+)',a); print(m[:10]); mid=mid or (m and m[0])
if mid:
    for u in ("/mac-detay/"+mid,"/ligler/bsl-2026-2027/mac-detay/"+mid):
        d=nuxt("mac",al(T+u))
        for k,v in d.items():
            if "match" in k: print("--",k); sh(v)
B="https://www.championsleague.basketball"
def rsc(h): return "".join(json.loads('"'+x+'"') for x in re.findall(r'self\.__next_f\.push\(\[1,"((?:[^"\\]|\\.)*)"\]\)',h))
t=rsc(al(B+"/en/games/136223-VILN-SAB"))
for k in ('"Starter"','"HalfTimeScore"','"FGIM"','"periods"','"referees"','istransformedheadshot','"statistics":','"winLoss"'):
    i=t.find(k); print("@@",k,i,t.count(k),t[max(0,i-1300):i+1500].replace("\n"," "))
t=rsc(al(B+"/en/standings"))
for k in ('"gamesWon"',): i=t.find(k); print("@@",k,i,t.count(k),t[max(0,i-900):i+900])
