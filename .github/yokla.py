import urllib.request,json,os,re
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True)
def al(u):
    try: r=urllib.request.urlopen(urllib.request.Request("https://beinsports.com.tr"+u,headers=UA),timeout=25); return r.status,r.read().decode()
    except Exception as e: return getattr(e,"code",str(e)[:50]),""
def bul(x,f):
    if isinstance(x,dict):
        if f(x): yield x
        for v in x.values(): yield from bul(v,f)
    if isinstance(x,list):
        for v in x: yield from bul(v,f)
for g in ("2026-12-24","2026-12-27","2026-12-20"):
    j=json.loads(al(f"/api/livescore?d={g}&s=0")[1]); ms=list(bul(j,lambda x:"homeTeam" in x and "awayTeam" in x)); print(g,len(ms),[x['homeTeam'].get('name') for x in ms][:14])
    for m in ms[:12]:
        s,t=al(f"/api/livescore/detail?i={(m.get('matchId') or m.get('id'))}&ai={m['awayTeam']['id']}&hi={m['homeTeam']['id']}")
        try: d=json.loads(t)
        except: print(g,"yok",s); continue
        lu=next(iter(bul(d,lambda x:"lineUps" in x)),{}).get("lineUps") or {}
        p=list(bul(lu,lambda x:"rewriteId" in x or "playerName" in x)); bos=[x for x in p if not x.get("rewriteId")]
        print(g,m['homeTeam']['name'],m['awayTeam']['name'],"oyuncu",len(p),"slugsuz",len(bos),[ (x.get('name') or x.get('playerName'),x.get('rewriteId')) for x in p[:2]],flush=True)
        if g=="2026-12-24" and p:
            for x in p[:3]+p[-3:]:
                s,h=al("/oyuncu/"+(x.get("rewriteId") or "yok")); i=h.find('__NEXT_DATA__'); q={}
                try: q=json.loads(h[h.index('>',i)+1:h.index('</script>',i)])["props"]["pageProps"]
                except Exception as e: pass
                k=(q.get("player") or {}); print("   ",x.get("rewriteId"),s,"sezon",len(k.get("seasonalInformation") or []),(k.get("player") or {}).get("name"))
    if ms: print("ORNEK",json.dumps(lu,ensure_ascii=False)[:700])
