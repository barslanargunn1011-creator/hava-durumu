"""Türkçe sözlüğü üretir (elle, GitHub Actions'ta): python3 uret.py <metin.gz> <çıktı klasörü>
Kelime sıklıkları OpenSubtitles 2018'den (OPUS), geçerlilik denetimi hunspell-tr ile."""
import subprocess, sys, os
metin, cikti = sys.argv[1:3]
SATIR = os.environ.get("SATIR", "45000000")
d = os.path.dirname(os.path.abspath(__file__))
subprocess.run(["g++", "-O3", "-std=c++17", "-o", "/tmp/say", d + "/say.cpp"], check=True)
oku = f"set +o pipefail; zcat {metin} | head -n {SATIR}"
subprocess.run(["bash", "-c", f"{oku} | /tmp/say kelime > /tmp/aday.txt"], check=True)
aday = [(int(a), b) for a, b in (l.split() for l in open("/tmp/aday.txt", encoding="utf8"))]

def buyut(w): return ("İ" if w[0] == "i" else w[0].upper()) + w[1:]
def yanlis(ws):
    r = subprocess.run(["hunspell", "-d", "tr_TR", "-i", "utf-8", "-l"], input="\n".join(ws), capture_output=True, text=True, check=True)
    return set(r.stdout.split())
kucuk = [w for _, w in aday if len(w) > 1 or w == "o"]
y = yanlis(kucuk)
dogru = [w for w in kucuk if w not in y]
b = {buyut(w): w for w in kucuk if w in y and len(w) > 2}
by = yanlis(list(b))
ad = {w for B, w in b.items() if B not in by}
sayi = {w: n for n, w in aday}
# Konuşma dilinde çok geçen ama hunspell'in tanımadığı biçimler
EK = "evet hayır tamam peki merhaba selam selamlar naber nasılsın iyiyim teşekkürler abi abla kanka tamamdır inşallah maşallah vallahi eyvallah hadi haydi aynen valla internet instagram whatsapp youtube telefon mesaj link video tiktok online".split()
kume = set(dogru) | ad | set(EK)
sirali = [w for w in kucuk if w in kume and (len(w) > 2 or sayi[w] > 20000)]
for w in EK:
    if w not in sirali: sirali.insert(3000, w)
ana, seyrek = sirali[:50000], [w for w in sirali[50000:220000] if len(w) < 24]
os.makedirs(cikti, exist_ok=True)
p = lambda s: open(f"{cikti}/tr{s}.txt", "w", encoding="utf8", newline="\n")
p("").write("\n".join(ana) + "\n")
def b36(n):
    s = ""
    while True:
        n, r = divmod(n, 36); s = "0123456789abcdefghijklmnopqrstuvwxyz"[r] + s
        if not n: return s
p("_more").write("".join(f"{w} {b36(i)}\n" for w, i in sorted((w, i) for i, w in enumerate(seyrek))))
p("_names").write("\n".join(sorted(ad & set(ana))) + "\n")
# Türkçe harfsiz yazılanlar: "degil" → "değil". Harfsiz hali de gerçek kelimeyse dokunulmaz.
T = str.maketrans("çğıöşüâîû", "cgiosuaiu")
yazim = {"herkez": "herkes", "yanlız": "yalnız", "yalnış": "yanlış", "şöför": "şoför", "süpriz": "sürpriz", "orjinal": "orijinal",
         "tabiki": "tabii ki", "eyer": "eğer", "deyil": "değil", "nasilsin": "nasılsın", "bügün": "bugün", "makina": "makine", "kirbit": "kibrit", "egsoz": "egzoz", "ünvan": "unvan", "klavuz": "kılavuz", "sarmısak": "sarımsak", "muhattap": "muhatap", "insiyatif": "inisiyatif", "laboratuar": "laboratuvar", "poaça": "poğaça", "pantalon": "pantolon", "kiprik": "kirpik", "mütevazi": "mütevazı", "meyva": "meyve", "aliminyum": "alüminyum", "direk": "direkt", "çünki": "çünkü", "napıyorsun": "ne yapıyorsun"}
yazim = {k: v for k, v in yazim.items() if " " not in v and k not in ("direk",)}
for w in ana[:35000]:
    a = w.translate(T)
    if a != w and len(a) > 2 and a not in kume: yazim.setdefault(a, w)
p("_typos").write("".join(f"{k} {v}\n" for k, v in yazim.items()))
subprocess.run(["bash", "-c", f"{oku} | /tmp/say ngram {cikti}/tr.txt {cikti}/tr"], check=True)
for f in sorted(os.listdir(cikti)): print(f, os.path.getsize(f"{cikti}/{f}"), sum(1 for _ in open(f"{cikti}/{f}", encoding="utf8")))
