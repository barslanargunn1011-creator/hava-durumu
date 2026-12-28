import urllib.request,json,os
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True)
def J(u):
    try: r=urllib.request.urlopen(urllib.request.Request("https://beinsports.com.tr"+u,headers=UA),timeout=25); d=r.read(); return json.loads(d),len(d)
    except Exception as e: return {"hata":str(e)[:60]},0
bjk={}
for t in (439,436,88,9):
    for s in list(range(2026,1995,-1)) if t==439 else (2026,2020,2012,2005):
        j,n=J(f"/api/fixture/team?s={s}&t={t}"); l=j.get("Data") or []
        ad=set((m.get("homeTeam")or{}).get("name","") for m in l); print(t,s,n,len(l),j.get("hata",""),[ (m["homeTeam"]["name"],m["awayTeam"]["name"]) for m in l[:1]],flush=True)
        if t==439: bjk[s]=l
c={}
for s,l in bjk.items():
    for m in l:
        for k in("homeTeam","awayTeam"):
            x=m[k]
            if x["name"] in("Fenerbahçe","Galatasaray"): c.setdefault((x["name"],x["id"]),[]).append((s,m.get("homeTeamScore"),m.get("awayTeamScore")))
for k,v in c.items(): print(k,len(v),v[-3:])
print(json.dumps(bjk[2026][3],ensure_ascii=False)[:1500])
g,_=J("/api/livescore?d=2026-12-24&s=0")
def bul(x):
    if isinstance(x,dict):
        if "homeTeam" in x and x["homeTeam"].get("id")==439: return x
        for v in x.values():
            r=bul(v)
            if r: return r
    if isinstance(x,list):
        for v in x:
            r=bul(v)
            if r: return r
m=bul(g); print(m["id"]); d,_=J(f"/api/livescore/detail?i={m['id']}&ai={m['awayTeam']['id']}&hi=439"); x=d.get("Data",d); print(list(x.keys())); print("GECMIS",len(x.get("previousFixture") or []))
for k in x:
    if "revious" in k or "ast" in k or "orm" in k: print(k,json.dumps(x[k],ensure_ascii=False)[:700])
