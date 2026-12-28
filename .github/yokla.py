import urllib.request,re,os,html
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True)
def al(u):
    try: r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=25); d=r.read().decode("utf8","replace"); print("AL",r.status,len(d),r.geturl()); return d
    except Exception as e: print("AL",getattr(e,"code",e),u); return ""
print(al("https://footystats.org/robots.txt")[:1800])
al("https://footystats.org/tr/"); al("https://footystats.org/spain/la-liga")
for u in ("https://footystats.org/legal/terms","https://footystats.org/terms","https://footystats.org/tr/legal/terms-of-service"):
    t=re.sub(r"\s+"," ",html.unescape(re.sub(r"<[^>]+>"," ",al(u))))
    for m in list(re.finditer(r"(?i)scrap|automated|robot|crawl|reproduce",t))[:6]: print("  ..",t[max(0,m.start()-150):m.start()+250])
