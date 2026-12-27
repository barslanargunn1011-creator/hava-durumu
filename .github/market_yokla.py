import json,urllib.request,time
A="https://api.marketfiyati.org.tr/api/v2/"
def p(yol,g):
    r=urllib.request.Request(A+yol,json.dumps(g).encode(),{"Content-Type":"application/json","Accept":"application/json","User-Agent":"MarketFiyatlari/1.0"})
    t=time.time()
    try:
        with urllib.request.urlopen(r,timeout=25) as x: b=x.read(); print("##",yol,x.status,len(b),round(time.time()-t,2),dict(x.headers).get("Content-Type")); return json.loads(b)
    except urllib.error.HTTPError as e: print("##",yol,"HATA",e.code,e.read()[:400]); return None
    except Exception as e: print("##",yol,"HATA",repr(e)[:300]); return None
K={"latitude":39.9208,"longitude":32.8541}
n=p("nearest",{**K,"distance":3}); 
if n: print(type(n).__name__,len(n)); print(json.dumps(n[:3] if isinstance(n,list) else n,ensure_ascii=False)[:1500]); from collections import Counter; print(Counter(x.get("marketName") for x in n))
ids=[x["id"] for x in n] if n else []
for q in ("bebek bezi","aptamil","süt 1 lt"):
    s=p("search",{**K,"keywords":q,"pages":0,"size":4,"distance":3,"depots":ids[:60]})
    if s: print(q,{k:(v if not isinstance(v,(list,dict)) else type(v).__name__+str(len(v))) for k,v in s.items()}); print(json.dumps(s.get("content",[])[:2],ensure_ascii=False)[:3500]); print("FACET",json.dumps(s.get("facetMap"),ensure_ascii=False)[:900])
s=p("search",{**K,"keywords":"sütaş yoğurt","pages":0,"size":3,"distance":3,"depots":ids})
if s and s.get("content"):
    i=s["content"][0]["id"]
    for g in ({"identity":i,"identityType":"id","keywords":""},):
        x=p("searchByIdentity",{**K,**g,"distance":3,"depots":ids}); print(json.dumps(x,ensure_ascii=False)[:1200])
    x=p("searchSmilarProduct",{**K,"id":i,"keywords":s["content"][0]["title"],"distance":3,"depots":ids}); print(json.dumps(x,ensure_ascii=False)[:500])
x=p("searchByIdentity",{**K,"identity":"8690504055051","identityType":"barcode","distance":3,"depots":ids}); print(json.dumps(x,ensure_ascii=False)[:600])
x=p("searchByCategories",{**K,"menuCategory":True,"keywords":"Bebek Bezi","pages":0,"size":3,"distance":3,"depots":ids}); print(json.dumps(x,ensure_ascii=False)[:600])
