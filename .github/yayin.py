"""Yalnızca değişen uygulamaları derlemek için yardımcı (apk.yml kullanır).

  plan  : son yayındaki sürümlerle karşılaştırır, derlenecek klasörleri yazar
  topla : derlenen APK'ları dist/ içine kopyalar
  liste : dist/apps.json ve dist/derleme.json dosyalarını yazar

Yeni uygulama eklerken .github/uygulamalar.json içine "dosya.apk": "klasör" satırı eklemek yeter.
"""
import json, os, shutil, subprocess, sys

APKS = json.load(open(".github/uygulamalar.json", encoding="utf-8"))
REPO = os.environ.get("GITHUB_REPOSITORY", "")
# Kendi Gradle projesi ve apk.yml'de kendi işi olanlar
AYRI = ["muziktube"]
# Bunlardan biri değişirse bütün ana uygulamalar yeniden derlenir
ORTAK = ["build.gradle.kts", "gradle.properties", "yedekbag"]


def git(*a):
    return subprocess.run(["git", *a], capture_output=True, text=True).stdout.strip()


def surum(d):
    # Store'un sürümü, içindeki uygulama simgeleri değişince de artar (build.gradle.kts ile aynı liste)
    yol = os.path.join(d, "simge-yollari.txt")
    yollar = [s.strip() for s in open(yol, encoding="utf-8") if s.strip()] if os.path.exists(yol) else [d]
    return int(git("rev-list", "--count", "HEAD", "--", *yollar) or 0)


def gh(*a):
    r = subprocess.run(["gh", *a], capture_output=True, text=True)
    return r.stdout if r.returncode == 0 else None


def degisenler():
    """Son yayında olmayan ya da sürümü farklı olan klasörler. Emin olunamazsa hepsi."""
    hepsi = [d for d in APKS.values() if os.path.isdir(d)]
    if os.environ.get("HEPSI") == "true":
        return hepsi
    son = gh("api", f"repos/{REPO}/releases/latest")
    if not son:
        return hepsi
    son = json.loads(son)
    tag, dosyalar = son["tag_name"], {a["name"]: a["id"] for a in son["assets"] if a["size"] > 0}

    def oku(ad):
        t = gh("api", "-H", "Accept: application/octet-stream", f"repos/{REPO}/releases/assets/{dosyalar[ad]}") if ad in dosyalar else None
        return json.loads(t) if t else {}

    eski = oku("apps.json")
    taban = oku("derleme.json").get("commit") or tag
    if subprocess.run(["git", "merge-base", "--is-ancestor", taban, "HEAD"], capture_output=True).returncode != 0:
        return hepsi
    ortak = bool(git("diff", "--name-only", taban, "HEAD", "--", *ORTAK))
    return [d for apk, d in APKS.items()
            if os.path.isdir(d) and (apk not in dosyalar or eski.get(apk, {}).get("version") != 1000 + surum(d) or (ortak and d not in AYRI))]


def plan():
    liste = degisenler()
    gorev = [":tv:assembleRelease" if d == "tv" else f":{d}:assembleDebug" for d in liste if d not in AYRI]
    print("Derlenecek:", ", ".join(liste) or "yok (yalnızca liste/not değişti)")
    with open(os.environ["GITHUB_OUTPUT"], "a") as f:
        f.write(f"gorevler={' '.join(gorev)}\n" + "".join(f"{d}={'true' if d in liste else 'false'}\n" for d in AYRI))


def topla():
    os.makedirs("dist", exist_ok=True)
    gorev = os.environ["GOREVLER"].split()
    for apk, d in APKS.items():
        tur = "release" if d == "tv" else "debug"
        if f":{d}:assemble{tur.capitalize()}" in gorev:
            shutil.copy(f"{d}/build/outputs/apk/{tur}/{d}-{tur}.apk", f"dist/{apk}")


def notu(d):
    # Uygulamanın kendi güncelleme notu (guncelleme/<klasör>.txt'nin ilk satırı); yoksa son commit.
    # Notlar uygulama klasörünün dışında: not yazmak sürüm numarasını artırmasın.
    p = os.path.join("guncelleme", d + ".txt")
    if os.path.exists(p):
        for line in open(p, encoding="utf-8"):
            if line.strip():
                return line.strip()
    return git("log", "-1", "--format=%s", "--", d)


def son_apps_json():
    """Son yayındaki apps.json (yoksa boş)."""
    son = gh("api", f"repos/{REPO}/releases/latest")
    if not son:
        return {}
    dosya = next((a for a in json.loads(son)["assets"] if a["name"] == "apps.json" and a["size"] > 0), None)
    t = gh("api", "-H", "Accept: application/octet-stream", f"repos/{REPO}/releases/assets/{dosya['id']}") if dosya else None
    return json.loads(t) if t else {}


def liste():
    eksik = [a for a in APKS if not os.path.exists(f"dist/{a}")]
    if eksik:
        sys.exit("Yayında eksik APK var: " + ", ".join(eksik))
    for ad in os.listdir("dist"):  # listeden çıkarılan uygulamalar yayına girmesin
        if ad.endswith(".apk") and ad not in APKS:
            os.remove(f"dist/{ad}")
    ekranlar = sorted(os.listdir("ekranlar")) if os.path.isdir("ekranlar") else []
    # Klasörü bu depodan taşınmış uygulamalar: son yayındaki kaydı ve APK'sı olduğu gibi kalır
    eski = son_apps_json() if any(not os.path.isdir(d) for d in APKS.values()) else {}
    out = {}
    for apk, d in APKS.items():
        if not os.path.isdir(d):
            if apk in eski:
                out[apk] = eski[apk]
            continue
        n = surum(d)
        out[apk] = {"version": 1000 + n, "versionName": f"1.{n}", "change": notu(d),
                    "date": git("log", "-1", "--format=%cd", "--date=format:%d.%m.%Y %H:%M", "--", d),
                    "shots": [f"https://raw.githubusercontent.com/{REPO}/main/ekranlar/{f}?v={n}"
                              for f in ekranlar if f.rsplit("-", 1)[0] == d],
                    "size": os.path.getsize(f"dist/{apk}")}
    json.dump(out, open("dist/apps.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    json.dump({"commit": git("rev-parse", "HEAD")}, open("dist/derleme.json", "w"))


if __name__ == "__main__":
    {"plan": plan, "topla": topla, "liste": liste}[sys.argv[1]]()
