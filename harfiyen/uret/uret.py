"""Harfiyen'in kelime dosyalarını ve çember bölümlerini üretir (elle çalıştırılır): python3 harfiyen/uret/uret.py
kelimeler.txt: elle seçilmiş, herkesin bildiği gizli kelimeler. Tahminlerde Klavye'nin sözlüğü de geçerli sayılır."""
import random,re,os,collections
os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)),"..",".."))
AT={"payı","arap","lan","saye","rubai","kağan","salak","kebapçı","at","kapağ","külot","kanun1"}
H="abcçdefgğhıijklmnoöprsştuüvyz"
sec=sorted({w for w in open("harfiyen/uret/kelimeler.txt",encoding="utf-8").read().split() if w not in AT and re.fullmatch(f"[{H}]+",w)})
soz=set(sec)
for f in("tr.txt","tr_more.txt"):
    for l in open("klavye/src/main/assets/dict/"+f,encoding="utf-8"): soz.add(l.split("\t")[0].split(" ")[0].strip())
soz=sorted(w for w in soz if re.fullmatch(f"[{H}]{{3,7}}",w))
r=random.Random(2026)
A="harfiyen/src/main/assets/"
open(A+"sozluk.txt","w",encoding="utf-8").write("\n".join(soz))
giz=[]
for n in(4,5,6,7):
    l=[w for w in sec if len(w)==n]; r.shuffle(l); giz.append(" ".join(l)); print(n,len(l))
open(A+"gizli.txt","w",encoding="utf-8").write("\n".join(giz))
C=collections.Counter
def alt(b): c=C(b); return [w for w in sec if 3<=len(w)<=len(b) and not C(w)-c]
def yerles(ks,W=8,Hh=8):
    en=None
    for _ in range(60):
        g={}; yer=[]
        def uygun(w,x,y,d):
            dx,dy=(1,0) if d==0 else (0,1); kes=0
            if (x-dx,y-dy) in g or (x+dx*len(w),y+dy*len(w)) in g: return 0
            for i,h in enumerate(w):
                p=(x+dx*i,y+dy*i)
                if p in g:
                    if g[p][0]!=h or d in g[p][1]: return 0
                    kes+=1
                elif (p[0]+dy,p[1]+dx) in g or (p[0]-dy,p[1]-dx) in g: return 0
            return kes
        def koy(w,x,y,d):
            for i,h in enumerate(w):
                p=(x+(d==0)*i,y+(d==1)*i); g[p]=(h,(g[p][1] if p in g else set())|{d})
            yer.append((w,x,y,d))
        sira=ks[:1]+r.sample(ks[1:],len(ks)-1); koy(sira[0],0,0,0); kalan=sira[1:]
        for _ in range(3):
            for w in list(kalan):
                ad=[]
                for (px,py),(h,_) in g.items():
                    for i,c in enumerate(w):
                        if c==h:
                            for d in(0,1):
                                x,y=px-(d==0)*i,py-(d==1)*i
                                if uygun(w,x,y,d):
                                    xs=[p[0] for p in g]+[x,x+(d==0)*(len(w)-1)]; ys=[p[1] for p in g]+[y,y+(d==1)*(len(w)-1)]
                                    en_,bo=max(xs)-min(xs)+1,max(ys)-min(ys)+1
                                    if en_<=W and bo<=Hh: ad.append((en_*bo+r.random()*8,x,y,d))
                if ad: _,x,y,d=min(ad); koy(w,x,y,d); kalan.remove(w)
        if len(yer)>1:
            mx,my=min(p[0] for p in g),min(p[1] for p in g); s=(len(yer),-len(g))
            if en is None or s>en[0]: en=(s,[(w,x-mx,y-my,d) for w,x,y,d in yer])
    return en[1] if en else []
bol=[]; gor=set()
for b in [w for w in sec if 5<=len(w)<=7]:
    k="".join(sorted(b))
    if k in gor: continue
    a=alt(b)
    if len(a)<4: continue
    a=sorted(a,key=lambda w:-len(w)); a=[b]+[w for w in a if w!=b]; a=a[:1]+r.sample(a[1:],min(len(a)-1,8 if len(b)>5 else 6))
    y=yerles(a)
    if len(y)>=4: gor.add(k); bol.append((b,y))
# kolaydan zora; ama harfler art arda benzemesin
bol.sort(key=lambda q:(len(q[0])*1.0+len(q[1])*.45+r.random()*.9))
with open(A+"cember.txt","w",encoding="utf-8") as f:
    for b,y in bol:
        h=list(b)
        while "".join(h)==b: r.shuffle(h)
        f.write("".join(h)+" "+" ".join(f"{w},{x},{yy},{d}" for w,x,yy,d in y)+"\n")
print("bölüm",len(bol),C(len(b) for b,_ in bol),C(len(y) for _,y in bol))
