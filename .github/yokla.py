import urllib.request,re,os,html
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True)
def al(u):
    try: r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=25); return r.read().decode("windows-1254","replace")
    except Exception as e: print("HATA",e,u); return ""
print(al("https://www.tff.org/robots.txt")[:400])
g=al("https://www.tff.org/default.aspx?pageID=1596&grupID=3944"); m=re.findall(r"macId=(\d+)",g); print(m[:3])
h=al("https://www.tff.org/default.aspx?pageID=29&macId="+m[0]); l=re.findall(r'href="([^"]*kisi[^"]*)"[^>]*>([^<]*)',h,re.I); print(l[:4])

from collections import Counter
def bak(k):
    t=al("https://www.tff.org/Default.aspx?pageId=30&kisiId="+k); i=t.find("OyuncuDisplay1"); x=t[i:]; x=x[:x.find("</form>")]
    print("\n=====",k,len(x)); l=re.findall(r'<(?:span|a|img)[^>]*id="[^"]*OyuncuDisplay1_([^"]*)"([^>]*)>([^<]{0,60})',x)
    print([(a,c) for a,b,c in l if c.strip()][:70]); print("RESIM",[b[:160] for a,b,c in l if "src=" in b][:4])
    d=re.sub(r"(?s)<(script|style).*?</\1>","",x); d=html.unescape(re.sub(r"\s*<[^>]+>\s*","|",d)); print(re.sub(r"[\s|]*\|[\s|]*"," | ",d)[:1800])
bak(re.search(r"kisiId=(\d+)",l[2][0])[1]); bak(re.search(r"kisiId=(\d+)",l[14][0])[1])
g=al("https://www.tff.org/default.aspx?pageID=198"); m=re.findall(r"macId=(\d+)",g)[:1]; h=al("https://www.tff.org/default.aspx?pageID=29&macId="+m[0]); l=re.findall(r'href="([^"]*kisi[^"]*)"[^>]*>([^<]*)',h,re.I); print(l[:3]); bak(re.search(r"kisiId=(\d+)",l[3][0])[1])
