import urllib.request,re,os,html
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True)
def al(u):
    try: r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=25); return r.read().decode("windows-1254","replace")
    except Exception as e: print("HATA",e,u); return ""
print(al("https://www.tff.org/robots.txt")[:400])
g=al("https://www.tff.org/default.aspx?pageID=1596&grupID=3944"); m=re.findall(r"macId=(\d+)",g); print(m[:3])
h=al("https://www.tff.org/default.aspx?pageID=29&macId="+m[0]); l=re.findall(r'href="([^"]*kisi[^"]*)"[^>]*>([^<]*)',h,re.I); print(l[:4])
u="https://www.tff.org/"+html.unescape(l[2][0]); print(u); t=al(u); i=t.find("ctl00_MPane"); 
print(len(t)); d=re.sub(r"(?s)<(script|style).*?</\1>","",t); d=html.unescape(re.sub(r"\s*<[^>]+>\s*","|",d)); d=re.sub(r"[\s|]*\|[\s|]*"," | ",d); j=d.find(l[2][1][:6]); print(d[max(0,j-300):j+3500])
print(re.findall(r'<span id="([^"]*)"[^>]*>([^<]{1,60})',t)[:60])
