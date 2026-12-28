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
def nuxt(n,h):
    m=re.search(r'<script[^>]*id="__NUXT_DATA__"[^>]*>(.*?)</script>',h,re.S); print("  NUXT",n,len(m[1]) if m else 0)
    if m: open("c/"+n+".json","w").write(m[1])
nuxt("tbf_ana",al(T+"/")); h=al(T+"/ligler/bsl-2026-2027/takim-detay/265990/maclar"); nuxt("tbf_tmac",h); nuxt("tbf_tkad",al(T+"/ligler/bsl-2026-2027/takim-detay/265990/kadro"))
i=re.findall(r'mac-detay/(\d+)',h); print("MAC",i[:5])
B="https://www.championsleague.basketball"
def rsc(h): return "".join(json.loads('"'+x+'"') for x in re.findall(r'self\.__next_f\.push\(\[1,"((?:[^"\\]|\\.)*)"\]\)',h))
def cek(t,k,b):
    i=t.find(k+b)
    try: return json.JSONDecoder().raw_decode(t[i+len(k):])[0] if i>=0 else None
    except Exception as e: return str(e)
from collections import Counter
t=rsc(al(B+"/en/games")); g=cek(t,'"games":','[{"gameId"'); print(type(g),len(g or [])); json.dump(g,open("c/bcl_games.json","w"))
if isinstance(g,list): print(Counter((x["round"]["roundName"],x["statusCode"],x["liveGameStatus"]) for x in g))
t=rsc(al(B+"/en/games/136223-VILN-SAB")); print("MACANAHTAR",len(t),[k for k,_ in Counter(re.findall(r'"([A-Za-z]{4,30})":',t)).most_common(260)]); open("c/bcl_mac.txt","w").write(re.sub(r'AIza[\w-]+|[A-Fa-f0-9]{32}','X',t))
t=rsc(al(B+"/en/standings")); i=t.find('"standings"'); print("PUAN",[k for k,_ in Counter(re.findall(r'"([A-Za-z]{4,30})":',t)).most_common(120)],t[i:i+900]); open("c/bcl_puan.txt","w").write(re.sub(r'AIza[\w-]+|[A-Fa-f0-9]{32}','X',t))
