import urllib.request,re,os
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True)
def al(n,u):
    try: d=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=40).read()
    except Exception as e: d=b""; print("HATA",u,e)
    open("c/"+n,"wb").write(d); print("AL",n,len(d)); return d.decode("cp1254","replace")
T="https://www.tff.org/default.aspx?pageID="
for n,p in (("lig2","976"),("lig3","971"),("pgl","1596")):
    d=al(n+".html",T+p); g=sorted(set(re.findall(r'href="([^"]*grup[^"]*)"',d,re.I))); print(n,"GRUP",len(g),g[:8]); h=sorted(set(re.findall(r'href="([^"]*hafta=[^"]*)"',d,re.I))); print("HAFTA",len(h),h[:3])
    if g:
        u=g[-1].replace("&amp;","&"); d2=al(n+"_g.html",u if u.startswith("http") else "https://www.tff.org/"+u.lstrip("/")); h=sorted(set(re.findall(r'href="([^"]*hafta=[^"]*)"',d2,re.I))); print("HAFTA2",len(h),h[:3])
        if h: u=h[0].replace("&amp;","&"); al(n+"_h.html",u if u.startswith("http") else "https://www.tff.org/"+u.lstrip("/"))
    m=re.findall(r'macId=(\d+)',d)
    if m: al(n+"_mac.html",T+"29&macId="+m[0])
