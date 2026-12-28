import urllib.request,re,os,gzip,csv,io,unicodedata,html
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True)
def al(u,ham=False):
    try: d=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=60).read(); return d if ham else d.decode("windows-1254","replace")
    except Exception as e: print("HATA",e,u); return b"" if ham else ""
def sade(s): return " ".join(re.findall(r"[a-z0-9]+",re.sub(r"[\u0300-\u036f]","",unicodedata.normalize("NFD",s.replace("İ","i").replace("I","i").lower().replace("ı","i").replace("ø","o").replace("đ","d").replace("ł","l").replace("ß","ss").replace("æ","ae")))))
r=list(csv.DictReader(io.StringIO(gzip.decompress(al("https://pub-e682421888d945d684bcae8890b0ec20.r2.dev/data/players.csv.gz",True)).decode())))
o=[]
for x in r:
    if (x["last_season"] or "0")<"2024" or not x["date_of_birth"]: continue
    y=re.sub(r"\s+"," ",x["city_of_birth"].replace("\xa0"," ")).strip()
    f={"left":"L","right":"R","both":"B"}.get(x["foot"],""); v=x["market_value_in_eur"]; v=str(int(float(v))//1000) if v else ""
    if not(f or v or x["height_in_cm"]): continue
    o.append("\t".join([x["date_of_birth"][:10].replace("-",""),sade(x["name"]),f,x["height_in_cm"].split(".")[0],y,x["contract_expiration_date"][:10].replace("-",""),v,sade(x["current_club_name"])]))
o.sort(); d="\n".join(o); open("c/oyuncular.tsv","w").write(d); print("SATIR",len(o),len(d.encode()),len(gzip.compress(d.encode()))); print(o[5000])
for k in ("3604","1000"):
    t=al(f"https://www.tff.org/default.aspx?pageID=28&kulupID={k}"); print(k,len(t),re.findall(r"<title>([^<]*)",t),len(set(re.findall(r"kisiI[dD]=(\d+)",t)))); print(re.findall(r'kisiI[dD]=(\d+)"[^>]*>([^<]*)',t)[:8]); print(sorted(set(re.findall(r'href="([^"]*(?:kadro|oyuncu|Kadro)[^"]*)"',t)))[:10])
    d=html.unescape(re.sub(r"\s*<[^>]+>\s*","|",re.sub(r"(?s)<(script|style).*?</\1>","",t[t.find("KulupBilgi"):]))); print(re.sub(r"[\s|]*\|[\s|]*"," | ",d)[:900])
g=al("https://www.tff.org/default.aspx?pageID=198"); print("SL kulup",sorted(set(re.findall(r'kulupI[dD]=(\d+)">(?:\d+\.)?([^<]*)',g)))[:40])
