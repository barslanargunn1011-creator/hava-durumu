import urllib.request,urllib.parse,json,os,re,html
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True)
def al(u):
    try: r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=25); return r.status,r.read().decode()
    except Exception as e: return getattr(e,"code",str(e)[:50]),""
def kirp(x,d=0):
    if isinstance(x,dict): return {k:kirp(v,d+1) for k,v in x.items()} if d<4 else "{..}"
    if isinstance(x,list): return [kirp(v,d+1) for v in x[:1]]
    return x
s,t=al("https://www.live-football-api.com/docs"); t=re.sub(r"(?s)<(script|style|svg).*?</\1>","",t); t=re.sub(r"\s+"," ",html.unescape(re.sub(r"<[^>]+>"," ",t)))
for m in list(re.finditer(r"GET /(player_search|team_squad) Returns",t))[:3]: print("##",t[m.start():m.start()+1700])
print("contract" in t.lower(),[t[m.start()-80:m.start()+80] for m in re.finditer("contract",t.lower())][:4])
