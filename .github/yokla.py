import urllib.request,re,os,json,time
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True); S="https://beinsports.com.tr"
def al(u,n=0):
    time.sleep(.4)
    try: r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=30); return r.read().decode("utf8","replace")
    except Exception as e: print("HATA",getattr(e,"code",e),u); return ""
def veri(h):
    m=re.search(r'id="__NEXT_DATA__"[^>]*>(.*?)</script>',h,re.S); return json.loads(m[1])["props"]["pageProps"] if m else {}
x=al(S+"/sitemap-0.xml"); sl=sorted({u.split("/lig/")[1].split("/")[0] for u in re.findall(r"<loc>([^<]+)",x) if "/lig/" in u}); print(len(sl),sl)
p=veri(al(S+"/lig/super-lig/puan-durumu")); a=p.get("activeLeagues") or []; print("aktif",len(a)); print(json.dumps(a[:1],ensure_ascii=False)[:500])
for l in a: print("  A",l.get("id"),l.get("name"),l.get("rewriteId"),(l.get("country") or {}).get("name") if isinstance(l.get("country"),dict) else l.get("country"),l.get("sportId"))
bak={l.get("rewriteId") for l in a}|set(sl)
for s in sorted(x for x in bak if x):
    q=veri(al(f"{S}/lig/{s}/puan-durumu")); o=q.get("orgData") or {}; print("  L",s,(o.get("activeOrganization") or {}).get("id"),(o.get("activeOrganization") or {}).get("name"),(o.get("activeSeason") or {}).get("name"),"takim",len(q.get("teams") or []))
# gunun maclarindaki ligler: iki hafta sonu
g={}
for d in ("2026-12-05","2026-12-06","2026-11-28","2026-11-01","2026-10-24","2026-12-09"):
    try: j=json.loads(al(f"{S}/api/livescore?d={d}&s=0") or "{}")
    except Exception as e: print(e); continue
    def gez(o):
        if isinstance(o,dict):
            if "country" in o and "name" in o and isinstance(o["country"],dict): g[(o["country"].get("name"),o["name"],o.get("rewriteId"),o.get("id"))]=1
            for v in o.values(): gez(v)
        elif isinstance(o,list):
            for v in o: gez(v)
    gez(j)
for k in sorted(g,key=str): print("  G",k)
for u in ("https://www.thesportsdb.com/robots.txt","https://www.thesportsdb.com/api/v1/json/123/all_leagues.php","https://www.thesportsdb.com/api/v1/json/123/lookuptable.php?l=4351&s=2026","https://www.thesportsdb.com/api/v1/json/123/search_all_teams.php?l=Brazilian%20Serie%20A","https://www.thesportsdb.com/api/v1/json/123/eventsseason.php?id=4351&s=2026"):
    h=al(u); print("AL",u,len(h),h[:700].replace("\n"," "))
