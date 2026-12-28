import urllib.request,re,os,json,gzip,csv,io,collections
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True)
def al(u,ham=False):
    try: r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=60); d=r.read(); print("AL",r.status,len(d),r.headers.get("last-modified"),u[:120]); return d if ham else d.decode("utf8","replace")
    except Exception as e: print("AL",getattr(e,"code",e),u[:120]); return b"" if ham else ""
for h in ("www.transfermarkt.com.tr","www.transfermarkt.com"): 
    t=al(f"https://{h}/robots.txt"); m=re.search(r"(?is)user-agent:\s*\*(.*?)(?=user-agent:|$)",t); print(re.sub(r"\s+"," ",m[1])[:900] if m else t[:300])
for u in ("https://api.github.com/repos/dcaribou/transfermarkt-datasets",):
    j=json.loads(al(u) or "{}"); print({k:j.get(k) for k in("pushed_at","description","archived","stargazers_count")},(j.get("license") or {}).get("spdx_id"))
t=al("https://raw.githubusercontent.com/dcaribou/transfermarkt-datasets/master/README.md"); print(t[:3500]); L=sorted(set(re.findall(r"https?://[^\s)\"'>]+",t))); print([x for x in L if re.search("r2.dev|players|csv|s3|kaggle|data.world",x)])
for u in [x for x in L if "r2.dev" in x][:1]+["https://pub-e682421888d945d684bcae8890b0ec20.r2.dev/data/players.csv.gz"]:
    if not u.endswith("players.csv.gz"): continue
    d=al(u,True)
    if d:
        r=list(csv.DictReader(io.StringIO(gzip.decompress(d).decode()))); print(len(r),list(r[0].keys())); 
        a=[x for x in r if x.get("last_season") in("2026",)]; print("2026 sezonu",len(a),collections.Counter(x["current_club_domestic_competition_id"] for x in a).most_common(40))
        for ad in ("Vlahovi","Ndidi","Agbadou","Halil Derv","Franculino","Kaan Çinkaya"):
            for x in r:
                if ad in x["name"]: print({k:x[k] for k in("player_id","name","last_season","date_of_birth","city_of_birth","foot","height_in_cm","contract_expiration_date","market_value_in_eur","current_club_name") if k in x})
