import json,urllib.request,time
from collections import Counter
A="https://api.marketfiyati.org.tr/api/v2/"
def p(yol,g,ua="MarketFiyatlari/1.0 (Android)"):
    r=urllib.request.Request(A+yol,json.dumps(g).encode(),{"Content-Type":"application/json","Accept":"application/json","User-Agent":ua}); time.sleep(.3)
    try:
        with urllib.request.urlopen(r,timeout=25) as x: return json.loads(x.read())
    except urllib.error.HTTPError as e: return "HATA %d %s"%(e.code,e.read()[:200])
    except Exception as e: return "HATA "+repr(e)[:200]
print("ua", str(p("nearest",{"latitude":39.9208,"longitude":32.8541,"distance":3},"Python-urllib/3.12"))[:120])
for ad,la,lo in (("Pursaklar",40.0390,32.9000),("Pursaklar2",40.0389,32.8946),("Keçiören",39.9795,32.8670),("Altındağ",39.9560,32.8770),("Yenimahalle",39.9650,32.8110),("Etlik",39.9680,32.8390),("Mamak",39.9420,32.9230),("Batıkent",39.9680,32.7300),("Etimesgut",39.9570,32.6780),("Sincan",39.9660,32.5770),("Gölbaşı",39.7890,32.8080)):
    for km in ((1,3,5) if ad.startswith("Pur") else (3,)):
        n=p("nearest",{"latitude":la,"longitude":lo,"distance":km}); print("SUBE",ad,km,n if isinstance(n,str) else (dict(Counter(x["marketName"] for x in n)),[(x["sellerName"],round(x["distance"])) for x in n[:3]]))
n=p("nearest",{"latitude":40.0390,"longitude":32.9,"distance":5}); ids=[x["id"] for x in n] if isinstance(n,list) else []
for b in ("8000500179864","5449000000996","5449000054227","8690504080008","4015400736370","8690637001000"):
    x=p("searchByIdentity",{"latitude":40.039,"longitude":32.9,"distance":5,"identity":b,"identityType":"barcode","keywords":"","depots":ids}); print("BARKOD",b,x if isinstance(x,str) else (x["numberOfFound"],[c["title"] for c in x["content"][:1]]))
