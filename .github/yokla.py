import urllib.request,re,os,json,time
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True); S="https://beinsports.com.tr"
def al(u,b=False):
    time.sleep(.4)
    try: r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=25); d=r.read().decode("utf8","replace"); print("AL",r.status,len(d),r.geturl()); return d
    except Exception as e: print("AL",getattr(e,"code",e),u); return ""
r=al(S+"/robots.txt"); print(r[:1500])
for u in re.findall(r"(?i)sitemap:\s*(\S+)",r)+[S+"/sitemap.xml"]:
    x=al(u); l=re.findall(r"<loc>([^<]+)",x); print(len(l),l[:40])
h=al(S+"/arama?q=osimhen"); print(re.sub(r"<[^>]+>"," ",h)[:300])
h=al(S+"/"); js=sorted(set(re.findall(r'/_next/static/[^"]+\.js',h))); print(len(js))
for j in js:
    t=al(S+j)
    for m in re.finditer(r'["`](/api/[^"`]{2,80})["`]?',t): print("  API",m[1])
    for m in list(re.finditer(r'(?i)(arama|search)[^"`]{0,60}["`]',t))[:6]: print("  ARA",t[max(0,m.start()-60):m.end()+40].replace("\n"," "))
m=re.search(r'buildManifest[^"]*',h); b=re.search(r'"buildId":"([^"]+)',h)
if b:
    t=al(f"{S}/_next/static/{b[1]}/_buildManifest.js"); print(t[:3000])
