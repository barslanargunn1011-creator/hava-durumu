import urllib.request,re,os,html
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
def al(u):
    try: r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=25); d=r.read(); s=r.status
    except Exception as e: d=getattr(e,"read",lambda:b"")(); s=getattr(e,"code",str(e)[:80])
    print("\nAL",s,len(d),u,flush=True); return d.decode("utf8","replace")
os.makedirs("c",exist_ok=True)
print(al("https://www.live-football-api.com/robots.txt")[:600])
t=al("https://www.live-football-api.com/docs"); t=re.sub(r"(?s)<(script|style|svg).*?</\1>","",t); t=html.unescape(re.sub(r"<[^>]+>"," ",t)); t=re.sub(r"\s+"," ",t)
for k in ("GET /matches","/live_match_details","statistics","/leagues","possession"):
    for m in list(re.finditer(re.escape(k),t))[:4]: print("##",k,":",t[max(0,m.start()-100):m.start()+1300])
