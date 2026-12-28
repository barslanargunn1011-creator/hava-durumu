import urllib.request,re,os,json,html
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)","Accept":"text/html,application/json"}
os.makedirs("c",exist_ok=True)
def al(u,g=0,n=None):
    try:
        r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=25); d=r.read(); s=r.status; t=r.headers.get("Content-Type") or ""; w=r.geturl()
    except Exception as e: d=b""; s=getattr(e,"code",str(e)[:60]); t="";w=u
    print("AL",s,len(d),t,w[:150],flush=True); x=d.decode("iso-8859-9" if "8859-9" in t else "utf8","replace")
    if n and not re.search(rb"AIza|sk_live|eyJ[A-Za-z0-9_-]{30}",d): open("c/"+n,"wb").write(d)
    if g and d: print("    ",re.sub(r"\s+"," ",x[:g]))
    return x
def duz(d): d=re.sub(r"(?s)<(script|style).*?</\1>","",d); return re.sub(r"[\s|]*\|[\s|]*"," | ",html.unescape(re.sub(r"<[^>]+>","|",d)))
for h in ("sultanlar.volleystation.com","efeler.volleystation.com"):
    al(f"https://{h}/robots.txt",300); d=al(f"https://{h}/tr/",0,h[:3]+".html"); print("     LINK",sorted(set(re.findall(r'href="([^"]+)"',d)))[:50]); 
    for p in ("schedule","standings","stat-rankings","matches"): t=duz(al(f"https://{h}/tr/{p}/",0,h[:3]+"_"+p+".html")); print("     ",t[:900])
d=al("https://tvf.org.tr/lig-fikstur/kadinlar-1-ligi",0,"tvf1.html"); print("     ",duz(d)[-2500:]); print("     TVFLINK",sorted(set(x for x in re.findall(r'href="([^"]+)"',d) if re.search("lig|puan|fikstur|sultan|efeler",x)))[:40])
d=al("https://fikstur.tvf.org.tr/",0,"tvff.html"); print("     ",duz(d)[:1500])
M="https://api.motogp.pulselive.com/motogp/v1/"; al(M+"results/events?seasonUuid=e88b4e43-2209-47aa-8e83-0e0b1cedde6e&isFinished=true",900); al(M+"results/categories?seasonUuid=e88b4e43-2209-47aa-8e83-0e0b1cedde6e",400); al(M+"events?seasonYear=2027",700); al(M+"results/standings?seasonUuid=e88b4e43-2209-47aa-8e83-0e0b1cedde6e&categoryUuid=e8c110ad-64aa-4e8e-8a86-f2f152f6a942",900)
J="https://api.jolpi.ca/ergast/f1/"; al(J+"2026/constructorstandings.json",500); al(J+"2026.json",900); al(J+"2027.json",500); al(J+"2026/23/results.json",900); al("https://api.openf1.org/v1/drivers?session_key=latest",500)
for u in ("https://www.nfl.com/scores/","https://www.nfl.com/standings/","https://www.wtatennis.com/scores","https://www.ufc.com/event/ufc-337","https://ehfcl.eurohandball.com/men/2026-27/matches/","https://www.eurohandball.com/en/competitions/"): t=duz(al(u)); print("     ",t[1500:3300])
al("https://api.wtatennis.com/tennis/players/ranked?page=0&pageSize=3&type=rankSingles&sort=asc&metric=SINGLES&at=2026-12-28",500); al("https://api.wtatennis.com/tennis/matches/global?page=0&pageSize=3&states=L%2C%20C&type=S",500)
