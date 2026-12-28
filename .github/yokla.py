import urllib.request,re,os,json
UA={"User-Agent":"BurakMaclar/0.1 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True)
def al(n,u,g=0):
    try:
        r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=25); d=r.read(); s=r.status; t=r.headers.get("Content-Type")
    except Exception as e: d=b""; s=getattr(e,"code",str(e)[:80]); t=""
    print("AL",n,s,len(d),t,u[:130],flush=True); open("c/"+n,"wb").write(d)
    if g and d: print("   ",d[:g].decode("utf8","replace").replace("\n"," | "))
    return d
for h in ("www.euroleaguebasketball.net","api-live.euroleague.net","live.euroleague.net","feeds.incrowdsports.com","www.nba.com","cdn.nba.com","stats.nba.com","www.tbf.org.tr","www.basketbolsuperligi.org","bsl.org.tr","www.tblstat.net","www.championsleague.basketball","www.fiba.basketball","www.eurobasket.com","www.basketball-reference.com"): al("r_"+h,f"https://{h}/robots.txt",500)
E="https://api-live.euroleague.net/"
al("el_games.json",E+"v2/competitions/E/seasons/E2026/games?limit=400",400)
al("el_games1.json",E+"v1/results?seasonCode=E2026",300)
al("el_st.json",E+"v3/competitions/E/seasons/E2026/rounds/19/basicstandings",300)
al("el_box.json",E+"v3/competitions/E/seasons/E2026/games/180/stats",600); al("el_box2.json","https://live.euroleague.net/api/Boxscore?gamecode=180&seasoncode=E2026",400); al("el_hdr.json","https://live.euroleague.net/api/Header?gamecode=180&seasoncode=E2026",400)
al("eu_games.json",E+"v2/competitions/U/seasons/U2026/games?limit=400",200)
al("nba_sb.json","https://cdn.nba.com/static/json/liveData/scoreboard/todaysScoreboard_00.json",500); al("nba_sch.json","https://cdn.nba.com/static/json/staticData/scheduleLeagueV2.json",200)
