import urllib.request,re,os,json
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)","Accept":"text/html,application/json"}
os.makedirs("c",exist_ok=True)
def al(u):
    try:
        r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=30); d=r.read(); s=r.status; g=r.geturl()
    except Exception as e: d=b""; s=getattr(e,"code",str(e)[:80]); g=""
    print("AL",s,len(d),u,flush=True); return d.decode("utf8","replace")
def nx(h):
    m=re.search(r'<script id="__NEXT_DATA__"[^>]*>(.*?)</script>',h,re.S); return json.loads(m[1])["props"]["pageProps"] if m else {}
def yaz(n,o): json.dump(o,open("c/"+n+".json","w"),ensure_ascii=False)
p=nx(al("https://www.nba.com/games?date=2026-12-27")); print(list(p)); yaz("nba_games",{k:p.get(k) for k in p if k in("gameCardFeed","games","scoreboard")})
p=nx(al("https://www.nba.com/game/okc-vs-hou-0022600446/box-score")); print(list(p)); yaz("nba_box",p.get("game")); 
p=nx(al("https://www.nba.com/standings")); print(list(p)); yaz("nba_st",{k:p[k] for k in p if "stand" in k.lower()})
p=nx(al("https://www.nba.com/schedule")); print(list(p),len(json.dumps(p)))
p=nx(al("https://www.nba.com/player/1628983/shai-gilgeous-alexander")); print(list(p)); yaz("nba_oy",{k:p[k] for k in p if k in("player","playerInfo","stats")})
T="https://www.tbf.org.tr"
def nuxt(n,h):
    m=re.search(r'<script[^>]*id="__NUXT_DATA__"[^>]*>(.*?)</script>',h,re.S); print("  NUXT",n,bool(m),len(m[1]) if m else 0)
    if m: open("c/"+n+".json","w").write(m[1])
h=al(T+"/ligler/bsl-2026-2027/maclar"); nuxt("tbf_maclar",h); l=sorted(set(re.findall(r'href="(/[^"]*mac[^"]*)"',h))); print(l[:12])
for a in [x for x in l if re.search(r'\d{5}',x)][:1]: h=al(T+a); nuxt("tbf_mac",h); print(sorted(set(re.findall(r'href="(/[^"]*mac-detay[^"]*)"',h)))[:10])
nuxt("tbf_puan",al(T+"/ligler/bsl-2026-2027/puan-durumu")); nuxt("tbf_lider",al(T+"/ligler/bsl-2026-2027/liderler/sayi")); nuxt("tbf_takim",al(T+"/ligler/bsl-2026-2027/takim-detay/265990/genel-bakis"))
js=set(re.findall(r'"(/_nuxt/[^"]+\.js)"',h)); y=set()
for x in js: y|=set(re.findall(r'["`](https?://[^"`\s]{5,90}api[^"`\s]{0,80}|/?api/[^"`\s]{3,90})["`]',al(T+x)))
print("TBFAPI",sorted(y)[:60])
B="https://www.championsleague.basketball"
def rsc(h): return "".join(json.loads('"'+x+'"') for x in re.findall(r'self\.__next_f\.push\(\[1,"((?:[^"\\]|\\.)*)"\]\)',h))
h=al(B+"/en/games"); t=rsc(h); print("RSC",len(t)); i=t.find('"gameId"'); print(t[max(0,i-300):i+2500]); l=sorted(set(re.findall(r'/en/games/[0-9A-Za-z-]+',h+t))); print(l[:8],len(l))
if l: t=rsc(al(B+l[0])); print("RSCG",len(t)); i=t.find('oxscore'); print(t[max(0,i-200):i+2500])
