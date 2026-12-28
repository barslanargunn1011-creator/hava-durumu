import urllib.request,re,os,json
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)","Accept":"text/html,application/json"}
os.makedirs("c",exist_ok=True)
def al(n,u):
    try:
        r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=30); d=r.read(); s=r.status; t=r.headers.get("Content-Type"); g=r.geturl()
    except Exception as e: d=b""; s=getattr(e,"code",str(e)[:80]); t="";g=""
    print("AL",n,s,len(d),t,g[:140] or u,flush=True); open("c/"+n,"wb").write(d); return d.decode("utf8","replace")
def nx(n,h):
    m=re.search(r'<script id="__NEXT_DATA__"[^>]*>(.*?)</script>',h,re.S)
    if m: open("c/"+n+".json","w").write(m[1]); print("   NEXT",n,len(m[1]))
h=al("nba_games.html","https://www.nba.com/games?date=2026-12-27"); nx("nba_games",h); g=re.findall(r'href="(/game/[a-z]+-vs-[a-z]+-\d+)',h); print("   ",g[:4])
if g: nx("nba_game",al("nba_game.html","https://www.nba.com"+g[0])); nx("nba_box",al("nba_box.html","https://www.nba.com"+g[0]+"/box-score"))
nx("nba_st",al("nba_st.html","https://www.nba.com/standings")); nx("nba_sch",al("nba_sch.html","https://www.nba.com/schedule"))
h=al("tbf.html","https://www.tbf.org.tr/"); print("   ",sorted(set(re.findall(r'href="([^"]+)"',h)))[:120])
for i,p in enumerate(("ligler/bsl-2026-2027","ligler/basketbol-super-ligi","ligler","ligler/bsl-2026-2027/fikstur","ligler/bsl-2026-2027/mac-programi")): h=al(f"tbf{i}.html","https://www.tbf.org.tr/"+p); print("   ",sorted(set(x for x in re.findall(r'href="([^"]+)"',h) if re.search("mac|fikst|puan|bsl|istat",x)))[:40])
h=al("bcl.html","https://www.championsleague.basketball/en/games"); nx("bcl",h); g=sorted(set(re.findall(r'href="(/en/games/\d[^"]*)"',h))); print("   ",g[:5],sorted(set(re.findall(r'https://[a-z0-9.-]*(?:fiba|basketball)[a-z0-9./-]*',h)))[:30])
if g: h=al("bclg.html","https://www.championsleague.basketball"+g[0]); nx("bclg",h)
al("bcls.html","https://www.championsleague.basketball/en/standings")
