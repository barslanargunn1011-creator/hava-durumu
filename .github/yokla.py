import urllib.request,re,os,html
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
os.makedirs("c",exist_ok=True)
def al(u):
    try:
        r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=20); d=r.read(); s=r.status; w=r.geturl()
    except Exception as e: d=b""; s=getattr(e,"code",str(e)[:60]); w=u
    print("AL",s,len(d),w[:140],flush=True); return d.decode("utf8","replace")
def duz(d): d=re.sub(r"(?s)<(script|style).*?</\1>","",d); return re.sub(r"[\s|]*\|[\s|]*"," | ",html.unescape(re.sub(r"<[^>]+>","|",d)))
for h in ("yenibeygir.com","www.yenibeygir.com","www.liderform.com.tr","www.hipodrom.com","www.atyarisi.com","www.sonduzluk.com","www.altiliganyan.com","www.ganyancanavari.com","www.bilyoner.com","www.misli.com","www.4nala.com","www.birebin.com","www.nesine.com","www.yarisdergisi.com"):
    t=al(f"https://{h}/robots.txt"); m=re.search(r"(?is)user-agent:\s*\*(.*?)(?=user-agent:|$)",t); print("     *:",re.sub(r"\s+"," ",m[1])[:350] if m else "yok", "| AI:",[x for x in ("ClaudeBot","anthropic-ai","GPTBot") if x.lower() in t.lower()])
    if h!="yenibeygir.com": x=al(f"https://{h}/"); print("     ",duz(x)[:500]); print("     LINK",sorted(set(y for y in re.findall(r'href="([^"]+)"',x) if re.search("yaris|program|sonuc|kosu|bulten",y,re.I)))[:12])
