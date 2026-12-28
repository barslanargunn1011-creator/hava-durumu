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
T="https://www.tbf.org.tr"; h=al(T+"/ligler/bsl-2026-2027/maclar")
t=al(T+"/_nuxt/Q42suTnw.js"); print("ROTA",sorted(set(re.findall(r'path:[`"]([^`"]*(?:mac|oyuncu|takim)[^`"]*)[`"]',t)))[:40])
for x in ("DTi_SUxQ","BNn8VO4w","Dz2UsV8K","CSkfhw8U","D7N5E3Ls"): print(x,sorted(set(re.findall(r'[`"](/?[^`"\s]*mac-?[Dd]etay[^`"\s]*)[`"]',al(T+f"/_nuxt/{x}.js"))))[:10])
for u in ("https://cdn.nba.com/headshots/nba/latest/260x190/201142.png","https://cdn.nba.com/logos/nba/1610612745/primary/L/logo.svg","https://cdn.nba.com/logos/nba/1610612745/global/L/logo.svg","https://cdn.nba.com/logos/nba/1610612745/primary/L/logo.png"): al(u)
B="https://www.championsleague.basketball"
def rsc(h): return "".join(json.loads('"'+x+'"') for x in re.findall(r'self\.__next_f\.push\(\[1,"((?:[^"\\]|\\.)*)"\]\)',h))
def cek(t,k):
    i=t.find(k)
    if i<0: return None
    i=t.index(t[i+len(k)],i+len(k)); 
    try: return json.JSONDecoder().raw_decode(t[i:])[0]
    except Exception as e: return str(e)
t=rsc(al(B+"/en/games")); g=cek(t,'"games":'); print(type(g),len(g or [])); json.dump(g,open("c/bcl_games.json","w"))
from collections import Counter
print(Counter((x["round"]["roundName"],x["statusCode"],x["liveGameStatus"]) for x in g))
print("ANAHTAR",Counter(re.findall(r'"([A-Za-z]{4,30})":',t)).most_common(120))
t=rsc(al(B+"/en/games/136223-VILN-SAB")); print("MACANAHTAR",len(t),Counter(re.findall(r'"([A-Za-z]{4,30})":',t)).most_common(200))
t=rsc(al(B+"/en/standings")); print("PUANANAHTAR",len(t),Counter(re.findall(r'"([A-Za-z]{4,30})":',t)).most_common(120)); i=t.find('"standings"'); print(t[i:i+1500])
print(re.findall(r'https://assets\.fiba\.basketball/image/upload/[^"\\\s]{0,60}(?:136223|680|logo)[^"\\\s]*',t)[:6])
