import urllib.request,re,os,json,time
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True); S="https://beinsports.com.tr"
def al(u):
    time.sleep(.5)
    try: r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=25); d=r.read().decode("utf8","replace"); print("AL",r.status,len(d),r.geturl()); return d
    except Exception as e: print("AL",getattr(e,"code",e),u); return ""
def veri(h):
    m=re.search(r'id="__NEXT_DATA__"[^>]*>(.*?)</script>',h,re.S); return json.loads(m[1])["props"]["pageProps"] if m else {}
def yaz(o,d=0,ad=""):
    if d>4: return
    if isinstance(o,dict):
        for k,v in o.items():
            if k in("layout","blocks","menus","seo","jsonLd","activeLeagues"): continue
            print("  "*d+k,type(v).__name__,len(v) if hasattr(v,"__len__") else "",str(v)[:120] if not isinstance(v,(dict,list)) else ""); yaz(v,d+1)
    elif isinstance(o,list) and o: yaz(o[0],d+1)
for u in ("/SiteSearch?q=osimhen","/widget/search?q=osimhen","/widget/search"):
    p=veri(al(S+u)); print(u,list(p)); yaz(p); print(json.dumps(p,ensure_ascii=False)[:200])
x=al(S+"/sitemap-0.xml"); l=re.findall(r"<loc>([^<]+)",x); print(len(l)); import collections; print(collections.Counter(a.split("/")[3] if a.count("/")>2 else a for a in l).most_common(20))
p=veri(al(S+"/lig/super-lig/puan-durumu")); print(list(p)); print({k:type(v).__name__ for k,v in p.items()})
