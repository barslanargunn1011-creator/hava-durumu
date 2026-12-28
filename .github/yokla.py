import urllib.request,re,os
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True)
def al(n,u):
    try: d=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=40).read()
    except Exception as e: d=b""; print("HATA",u,e)
    open("c/"+n,"wb").write(d); print("AL",n,len(d)); return d.decode("cp1254","replace")
T="https://www.tff.org/default.aspx?pageID="
d=al("a.html",T+"976&grupID=3542&hafta=5"); print(re.findall(r"\(\d+\.hafta\)",d))
d=al("b.html",T+"1596&grupID=3945&hafta=3"); print(re.findall(r"\(\d+\.hafta\)",d))
d=al("c.html",T+"198&hafta=15"); k=re.findall(r'macId=(\d+)',d); 
for i,x in enumerate(sorted(set(k))[:9]): m=al(f"m{i}.html",T+"29&macId="+x); print(sorted(set(re.findall(r'(?:icon|Images)[^"\' ]*(?:kart|gol)[^"\' ]*',m,re.I))),re.findall(r'rptGol[^"]*ctl\d+_[^"]*"[^>]*>[^<]*',m)[:4])
