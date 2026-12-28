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
for h in ("www.tvf.org.tr","tvf.org.tr","fikstur.tvf.org.tr","www.voleybolunsultanlari.com","www.cev.eu","www.volleyballworld.com","en.volleyballworld.com","www.formula1.com","api.jolpi.ca","api.openf1.org","www.motogp.com","api.motogp.pulselive.com","www.atptour.com","www.wtatennis.com","api.wtatennis.com","www.flashscore.com.tr"): al(f"https://{h}/robots.txt",700)
al("https://api.jolpi.ca/ergast/f1/current/driverstandings.json",500); al("https://api.jolpi.ca/ergast/f1/2026/results.json?limit=5",300); al("https://api.openf1.org/v1/sessions?year=2026&session_type=Race",400)
h=al("https://beinsports.com.tr/formula-1/yaris-takvimi"); h=al("https://beinsports.com.tr/formula-1/puan-durumu")
al("https://api.motogp.pulselive.com/motogp/v1/results/seasons",300)
for u in ("https://www.tvf.org.tr/","https://fikstur.tvf.org.tr/","https://tvf.org.tr/fikstur"): 
    h=al(u); print("    ",sorted(set(x for x in re.findall(r'href="([^"]+)"',h) if re.search("fikst|puan|lig|sultan|efeler|mac|sonuc",x,re.I)))[:40])
