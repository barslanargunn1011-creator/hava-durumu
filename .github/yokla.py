import urllib.request,re,os,html,json
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
def al(u,enc="utf8"):
    try:
        r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=25); d=r.read(); s=r.status; h=r.headers.get("content-type")
    except Exception as e: d=b""; s=getattr(e,"code",str(e)[:160]); h=""
    print("\nAL",s,len(d),h,u[:170],flush=True); return d.decode(enc,"replace")
os.makedirs("c",exist_ok=True)
al("https://fys.tff.org/TFFUploadFolder/KulupLogolari/012763_120x120.jpg"); al("http://fys.tff.org/TFFUploadFolder/KulupLogolari/012763_120x120.jpg")
B="https://www.tff.org/default.aspx?pageID="
h=al(B+"29&macId=0","windows-1254")
for u in ("976","976&hafta=16","976&hafta=17","976&hafta=18","971"):
    h=al(B+u,"windows-1254"); print("HAFTA",re.findall(r"\((\d+)\.hafta\)",h)[:3])
    for p in h.split('lblTarih">')[1:4]: print("  ",re.sub(r"\s+"," ",p[:1500])[:1100])
    m=re.findall(r'lblSkor"[^>]*macId=(\d+)[^>]*>(.{0,120})',h); print("SKOR",m[:12])
    i=h.find("grvACetvel"); print("PUAN",re.sub(r"\s+"," ",re.sub(r"<[^>]+>"," ",h[i:i+6000]))[:500])
print(re.findall(r'https?:[^"\']*KulupLogolari[^"\']*',al(B+"29&macId="+m[0][0],"windows-1254"))[:4] if m else "")
for u in ("https://tbf.org.tr/","https://www.tbf.org.tr/"): al(u)
