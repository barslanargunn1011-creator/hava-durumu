import urllib.request,re,os,json
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)","Accept":"text/html,application/json"}
os.makedirs("c",exist_ok=True)
def al(u,n=None):
    try:
        r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=30); d=r.read(); s=r.status
    except Exception as e: d=b""; s=getattr(e,"code",str(e)[:80])
    if n: print("AL",s,len(d),u,flush=True); open("c/"+n,"wb").write(d)
    return d.decode("utf8","replace")
T="https://www.tbf.org.tr"; h=al(T+"/ligler/bsl-2026-2027/maclar"); js=set(re.findall(r'"(/_nuxt/[^"]+\.js)"',h)); tum=js|{"/_nuxt/"+x for x in re.findall(r'"\./([A-Za-z0-9_-]+\.js)"',al(T+"/_nuxt/Q42suTnw.js"))}
gor=set()
for x in tum:
    t=al(T+x)
    for k in ("get-all-matches-for-filter","get-daily-matches","get-match-report-with-players","mac-header","mac-istatistik","mac-ozet","get-standings-table","get-point-leaders","get-featured-9","get-leagues-and-seasons-by-prefix","get-league-weeks","get-player-detail-profile","get-team-active-player"):
        for m in re.finditer(k,t):
            s=t[max(0,m.start()-420):m.end()+160]
            if k in gor: continue
            gor.add(k); print("##",k,x,"\n  ",s)
al(T+"/api/League/get-featured-9-leagues","f9.json"); al(T+"/api/League/get-leagues-and-seasons-by-prefix?prefix=bsl-2026-2027","pre.json")
B="https://www.championsleague.basketball"
for p in ("/en/games/136223","/en/games/136223-VILN-SAB","/en/games/136223-viln-sab"): 
    h=al(B+p); print("BCL",p,len(h))
h=al(B+"/en/games"); print(sorted(set(re.findall(r'href="(/en/[^"]*)"',h)))[:80])
