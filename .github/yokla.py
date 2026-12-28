import urllib.request,re,os,html
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True)
def al(n,u):
    try: d=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=40).read()
    except Exception as e: d=b""; print("HATA",u,e)
    if n: open("c/"+n,"wb").write(d)
    return d.decode("cp1254","replace")
def duz(d): d=re.sub(r"(?s)<(script|style).*?</\1>","",d); return re.sub(r"[\s|]*\|[\s|]*"," | ",html.unescape(re.sub(r"<[^>]+>","|",d)))
T="https://www.tff.org/default.aspx?pageID="
bul=None
for g in range(3938,3950):
    d=al(None,T+f"1596&grupID={g}")
    for i,a in set(re.findall(r'kulupI[dD]=(\d+)">([^<]*)',d)):
        if re.search("BAĞLUM|KEÇİÖREN",a): print("BULDUM",g,i,a); bul=bul or (("BAĞLUM" in a) and (g,i))
    if bul and bul[0]==g: open("c/grup.html","wb").write(d.encode("cp1254","replace")); t=duz(d); k=t.find("Sezonu Fikst"); print(t[k:k+3300])
if bul:
    d=al("kulup.html",T+f"28&kulupId={bul[1]}"); t=duz(d); print("KULUP",len(d),re.findall(r'KulupLogolari[^"]*',d)[:2]); k=t.find("BAĞLUM",3000); print(t[k-200:k+4500]); print(sorted(set(re.findall(r'href="([^"]*(?:kulupI[dD]=%s|sezon)[^"]*)"'%bul[1],d)))[:25]); m=re.findall(r'macId=(\d+)',d); print("MAC",len(m),m[:3])
    if m: t=duz(al("kmac.html",T+"29&macId="+m[0])); k=t.find("Maç Kodu"); print(t[k-200:k+2500])
