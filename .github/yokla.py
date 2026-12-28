import urllib.request,urllib.parse,re,os,html,json
UA={"User-Agent":"BurakMaclar/1.0 (kisisel Android uygulamasi)"}
def al(u,enc="utf8"):
    try:
        r=urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=25); d=r.read(); s=r.status
    except Exception as e: d=b""; s=getattr(e,"code",str(e)[:60])
    print("\nAL",s,len(d),u[:170],flush=True); return d.decode(enc,"replace")
def kes(o,n=900): print(json.dumps(o,ensure_ascii=False)[:n])
def J(u):
    try: return json.loads(al(u))
    except Exception as e: print("HATA",e); return {}
os.makedirs("c",exist_ok=True)
M="https://api.motogp.pulselive.com/motogp/v1/"
s=J(M+"results/seasons"); c=[x for x in s if x["year"]==2026][0]["id"]
ev=J(M+f"results/events?seasonUuid={c}&isFinished=true"); kes(ev[-1:],1500); 
cat=J(M+f"results/categories?seasonUuid={c}"); kes(cat); mg=[x for x in cat if "MotoGP" in x["name"]][0]["id"]
for u in (f"results/standings?seasonUuid={c}&categoryUuid={mg}",f"results/standings?seasonYear=2026&categoryUuid={mg}",f"results/world-standings?seasonUuid={c}&categoryUuid={mg}",f"results/standings/world?seasonUuid={c}&categoryUuid={mg}"):
    kes(J(M+u),700)
kes(J("https://api.motogp.pulselive.com/motogp/v2/results/standings?seasonUuid=%s&categoryUuid=%s"%(c,mg)),900)
e=ev[-1]["id"]; ss=J(M+f"results/sessions?eventUuid={e}&categoryUuid={mg}"); kes(ss[-1:],900)
if ss:
    i=ss[-1]["id"]; kes(J(M+f"results/session/{i}/classification?test=false"),1200); kes(J(f"https://api.motogp.pulselive.com/motogp/v2/results/classifications?session={i}&test=false"),900)
kes(J(M+"events?seasonYear=2027")[:2],1500)
def duz(d): d=re.sub(r"(?s)<(script|style).*?</\1>","",d); return re.sub(r"[\s|]*\|[\s|]*"," | ",html.unescape(re.sub(r"<[^>]+>","|",d)))
t=al("https://fikstur.tvf.org.tr/robots.txt"); print(t[:1500])
t=al("https://fikstur.tvf.org.tr/","iso-8859-9"); print(duz(t)[:1200]); L=sorted(set(re.findall(r'(?:href|src|action)="([^"]+)"',t))); print(len(L),L[:80])
b=[x for x in L if re.search("puan|fikst|lig|grup",x,re.I)][:3]
for x in b:
    y=al(urllib.parse.urljoin("https://fikstur.tvf.org.tr/",html.unescape(x)),"iso-8859-9"); print(duz(y)[:1500]); i=y.find("<table"); print("HAM",re.sub(r"\s+"," ",y[i:i+2500]))
