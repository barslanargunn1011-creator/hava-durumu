import urllib.request,urllib.parse,json,os,re,html
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True)
def al(u):
    try: r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=25); return r.status,r.read().decode()
    except Exception as e: return getattr(e,"code",str(e)[:50]),""
def kirp(x,d=0):
    if isinstance(x,dict): return {k:kirp(v,d+1) for k,v in x.items()} if d<4 else "{..}"
    if isinstance(x,list): return [kirp(v,d+1) for v in x[:1]]
    return x
for p in ("dusan-vlahovic","halil-dervisoglu"):
    s,h=al("https://beinsports.com.tr/oyuncu/"+p); i=h.find('__NEXT_DATA__'); q=json.loads(h[h.index('>',i)+1:h.index('</script>',i)])["props"]["pageProps"]
    k=q["player"]; print(p,list(q.keys()),list(k.keys())); print(json.dumps({a:b for a,b in kirp(k).items() if a!="seasonalInformation"},ensure_ascii=False)[:2500])
def wd(ad):
    s,t=al("https://www.wikidata.org/w/api.php?"+urllib.parse.urlencode(dict(action="wbsearchentities",search=ad,language="tr",uselang="tr",type="item",limit=3,format="json"))); l=json.loads(t)["search"] if t else []; print("WD",ad,s,[(x["id"],x.get("description")) for x in l])
    if l:
        s,t=al(f"https://www.wikidata.org/w/api.php?action=wbgetentities&ids={l[0]['id']}&props=claims&format=json"); c=json.loads(t)["entities"][l[0]["id"]]["claims"]
        for a,b in (("P569","dogum"),("P19","yer"),("P2048","boy"),("P2067","kilo"),("P741","ayak"),("P552","el"),("P2446","transfermarkt"),("P413","mevki")):
            if a in c: print("  ",b,json.dumps(c[a][0]["mainsnak"].get("datavalue",{}).get("value"))[:160])
for a in ("Dušan Vlahović","Halil Dervişoğlu","Emmanuel Agbadou","Wilfred Ndidi","Rıdvan Yılmaz","Kaan Çinkaya","Umut Nayir","Franculino Djú"): wd(a)
s,t=al("https://www.live-football-api.com/docs"); t=re.sub(r"(?s)<(script|style|svg).*?</\1>","",t); t=re.sub(r"\s+"," ",html.unescape(re.sub(r"<[^>]+>"," ",t)))
for m in list(re.finditer(r"GET /player Returns|GET /player [A-Z]",t))[:3]: print("##",t[m.start():m.start()+1900])
