import urllib.request,re,os,json
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)","Accept":"text/html,application/json"}
os.makedirs("c",exist_ok=True)
def al(u,g=0):
    try:
        r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=20); d=r.read(); s=r.status; t=r.headers.get("Content-Type"); w=r.geturl()
    except Exception as e: d=b""; s=getattr(e,"code",str(e)[:60]); t="";w=u
    print("AL",s,len(d),t,w[:140],flush=True); x=d.decode("utf8","replace")
    if g and d: print("    ",re.sub(r"\s+"," ",x[:g]))
    return x
def lk(h,p): print("     LINK",sorted(set(x for x in re.findall(r'href="([^"]+)"',h) if re.search(p,x,re.I)))[:45])
for h in ("www.tjk.org","www.thf.gov.tr","www.eurohandball.com","www.ehfcl.com","www.nfl.com","www.ufc.com","www.ufc.com.tr","www.tennisexplorer.com","www.rolandgarros.com","www.ittf.com","www.daviscup.com"): al(f"https://{h}/robots.txt",1000)
h=al("https://www.thf.gov.tr/"); lk(h,"lig|fikst|puan|musab")
h=al("https://www.nfl.com/schedules/"); print("NFL",len(re.findall("__NEXT_DATA__|nfl-o-matchup",h))); h=al("https://www.nfl.com/scores/"); h=al("https://www.nfl.com/standings/")
h=al("https://www.ufc.com/events"); lk(h,"/event/")
h=al("https://www.tjk.org/TR/YarisSever/Info/Page/GunlukYarisProgrami"); lk(h,"program|sonuc")
h=al("https://www.atptour.com/en/scores/current"); h=al("https://www.wtatennis.com/scores"); al("https://api.wtatennis.com/tennis/tournaments/?page=0&pageSize=5&from=2026-12-20&to=2027-01-10",600)
