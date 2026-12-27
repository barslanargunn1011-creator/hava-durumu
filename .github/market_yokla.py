import json,urllib.request,urllib.parse,time
from collections import Counter
H={"Content-Type":"application/json","Accept":"application/json","User-Agent":"MarketFiyatlari/1.0 (Android)"}
def al(u,g=None):
    try:
        with urllib.request.urlopen(urllib.request.Request(u,json.dumps(g).encode() if g else None,H),timeout=25) as x: return json.loads(x.read())
    except Exception as e: return "HATA "+repr(e)[:200]
for q in ("karakaya mahallesi keçiören","karakaya keçiören ankara"): print("HARITA",q,json.dumps(al("https://harita.marketfiyati.org.tr/Service/api/v1/AutoSuggestion/Search?words="+urllib.parse.quote(q)),ensure_ascii=False)[:1500])
o=al("https://nominatim.openstreetmap.org/search?format=json&limit=5&countrycodes=tr&q="+urllib.parse.quote("Karakaya Mahallesi, Keçiören, Ankara")); print("OSM",json.dumps(o,ensure_ascii=False)[:1200])
if isinstance(o,list) and o:
    la,lo=float(o[0]["lat"]),float(o[0]["lon"]); n=al("https://api.marketfiyati.org.tr/api/v2/nearest",{"latitude":la,"longitude":lo,"distance":3}); print("SUBE",la,lo,dict(Counter(x["marketName"] for x in n)),[(x["sellerName"],x["marketName"],round(x["distance"])) for x in n[:8]])
