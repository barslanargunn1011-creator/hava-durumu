import urllib.request,re,os,json
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True); S="https://beinsports.com.tr"
def al(n,u,g=0):
    try:
        r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=25); d=r.read(); s=r.status; t=r.headers.get("Content-Type")
    except Exception as e: d=b""; s=getattr(e,"code",str(e)[:80]); t=""
    print("AL",n,s,len(d),t,u[:120],flush=True); open("c/"+n,"wb").write(d)
    if g and d: print("   ",d[:g].decode("utf8","replace").replace("\r","").replace("\n"," | "))
    return d
for h in ("www.euroleaguebasketball.net","api-live.euroleague.net","live.euroleague.net","www.nba.com","cdn.nba.com","www.tbf.org.tr","tbf.org.tr","www.basketbolsuperligi.org","www.bsl.org.tr","www.tblstat.net","www.championsleague.basketball","www.fiba.basketball","www.trtspor.com.tr","www.eurobasket.com"): al("r_"+h,f"https://{h}/robots.txt",600)
E="https://api-live.euroleague.net/"
al("el_games.json",E+"v2/competitions/E/seasons/E2026/games?limit=400",400)
al("el_st.json",E+"v3/competitions/E/seasons/E2026/rounds/19/basicstandings",300)
al("el_box.json",E+"v3/competitions/E/seasons/E2026/games/180/stats",500); al("el_box2.json","https://live.euroleague.net/api/Boxscore?gamecode=180&seasoncode=E2026",400); al("el_hdr.json","https://live.euroleague.net/api/Header?gamecode=180&seasoncode=E2026",400)
al("eu_games.json",E+"v2/competitions/U/seasons/U2026/games?limit=400",200)
al("nba_sb.json","https://cdn.nba.com/static/json/liveData/scoreboard/todaysScoreboard_00.json",500); al("nba_sch.json","https://cdn.nba.com/static/json/staticData/scheduleLeagueV2.json",200)
for r in ("fiba-sampiyonlar-ligi","eurocup","nba","tff-2-lig","tff-2-lig-beyaz-grup","tff-3-lig","uefa-uluslar-ligi","uluslar-ligi","2026-dunya-kupasi","euro-2028-elemeleri","avrupa-sampiyonasi-elemeleri","suudi-arabistan-ligi","suudi-arabistan-pro-lig","ingiltere-fa-cup","fa-cup","ispanya-kral-kupasi","ingiltere-lig-kupasi","italya-kupasi","almanya-kupasi","super-kupa","turkcell-super-kupa","tff-super-kupa","kadinlar-super-ligi","afc-sampiyonlar-ligi","coupe-de-france","avusturya-bundesliga","isvicre-super-ligi","japonya-j-1-ligi","ukrayna-premier-ligi","romanya-liga-1","iskocya-3-ligi","portekiz-2ligi","ingiltere-1-ligi","yunanistan-super-ligi","belcika-1-ligi","iskocya-premier-ligi","avrupa-basketbol-sampiyonasi"):
    h=al("t",S+f"/lig/{r}/puan-durumu").decode("utf8","replace"); m=re.search(r'<script id="__NEXT_DATA__"[^>]*>(.*?)</script>',h,re.S)
    if m:
        p=json.loads(m[1])["props"]["pageProps"]; o=p.get("orgData") or {}; d=p.get("data") or {}; print("   LIG",r,(o.get("activeOrganization") or {}).get("name"),(o.get("activeOrganization") or {}).get("id"),(o.get("activeSeason") or {}).get("name"),"puan",len(d.get("general") or []) if isinstance(d,dict) else "?","hafta",len(o.get("rounds") or []),"takim",len(p.get("teams") or []))
