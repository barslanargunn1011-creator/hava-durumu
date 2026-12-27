package com.barslan.galeri;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CountDownLatch;

/** Fotoğraf hesapları. Android'e bağlı değildir: yalnızca ARGB dizileriyle çalışır, bilgisayarda da denenebilir. */
public final class Isleme {
    private Isleme() {}

    /** Bütün değerler -1..1 (keskin, kenar 0..1); 0 = değişiklik yok. */
    public static final class Ayar {
        public float pozlama, kontrast, golge, parlak, ambiyans, doku, keskin, doygun, canli, sicak, kenar;
        /** 0–255 için eğri; null = düz. */
        public float[] egri;
        /** Her nokta: x, y, yarıçap (0–1, uzun kenara göre), parlaklık, kontrast, doygunluk. */
        public float[][] noktalar;
    }

    interface Satirlar { void yap(int y0, int y1); }

    static void bol(int h, Satirlar s) {
        int n = Math.max(1, Math.min(8, Runtime.getRuntime().availableProcessors()));
        if (h < 64 || n == 1) { s.yap(0, h); return; }
        CountDownLatch bitti = new CountDownLatch(n);
        Throwable[] hata = new Throwable[1];
        for (int i = 0; i < n; i++) {
            int a = h * i / n, b = h * (i + 1) / n;
            new Thread(() -> { try { s.yap(a, b); } catch (Throwable t) { hata[0] = t; } finally { bitti.countDown(); } }).start();
        }
        try { bitti.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        if (hata[0] != null) throw new IllegalStateException(hata[0]);
    }

    static float isik(int c) { return (0.299f * ((c >> 16) & 255) + 0.587f * ((c >> 8) & 255) + 0.114f * (c & 255)) / 255f; }
    static float kis(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }
    static float yumusak(float a, float b, float v) { float t = kis((v - a) / (b - a)); return t * t * (3 - 2 * t); }

    /** Küçültülmüş, bulanık ışıklılık haritası. */
    static final class Harita {
        final int w, h; final float[] v; final float kx, ky;
        Harita(int w, int h, float[] v, int gw, int gh) { this.w = w; this.h = h; this.v = v; kx = w / (float) gw; ky = h / (float) gh; }
        float al(float x, float y) {
            float fx = (x + .5f) * kx - .5f, fy = (y + .5f) * ky - .5f;
            if (fx < 0) fx = 0; if (fy < 0) fy = 0; if (fx > w - 1.001f) fx = Math.max(0, w - 1.001f); if (fy > h - 1.001f) fy = Math.max(0, h - 1.001f);
            int x0 = (int) fx, y0 = (int) fy, x1 = Math.min(w - 1, x0 + 1), y1 = Math.min(h - 1, y0 + 1);
            float ax = fx - x0, ay = fy - y0;
            return (v[y0 * w + x0] * (1 - ax) + v[y0 * w + x1] * ax) * (1 - ay) + (v[y1 * w + x0] * (1 - ax) + v[y1 * w + x1] * ax) * ay;
        }
    }

    static Harita kucult(int[] p, int w, int h, int en) {
        float k = Math.max(1f, Math.max(w, h) / (float) en);
        int gw = Math.max(1, Math.round(w / k)), gh = Math.max(1, Math.round(h / k));
        float[] o = new float[gw * gh];
        bol(gh, (a, b) -> {
            for (int y = a; y < b; y++) for (int x = 0; x < gw; x++) {
                int x0 = (int) ((long) x * w / gw), x1 = Math.max(x0 + 1, (int) ((long) (x + 1) * w / gw)), y0 = (int) ((long) y * h / gh), y1 = Math.max(y0 + 1, (int) ((long) (y + 1) * h / gh));
                float t = 0; for (int yy = y0; yy < y1; yy++) for (int xx = x0; xx < x1; xx++) t += isik(p[yy * w + xx]);
                o[y * gw + x] = t / ((x1 - x0) * (y1 - y0));
            }
        });
        return new Harita(gw, gh, o, w, h);
    }

    /** Kutu bulanıklığı; süre yarıçapa bağlı değildir. */
    static float[] kutu(float[] s, int w, int h, int r) {
        float[] t = new float[w * h], o = new float[w * h];
        bol(h, (a, b) -> { for (int y = a; y < b; y++) {
            int i = y * w; double q = 0; for (int x = -r; x <= r; x++) q += s[i + Math.max(0, Math.min(w - 1, x))];
            for (int x = 0; x < w; x++) { t[i + x] = (float) (q / (2 * r + 1)); q += s[i + Math.min(w - 1, x + r + 1)] - s[i + Math.max(0, x - r)]; }
        } });
        bol(w, (a, b) -> { for (int x = a; x < b; x++) {
            double q = 0; for (int y = -r; y <= r; y++) q += t[Math.max(0, Math.min(h - 1, y)) * w + x];
            for (int y = 0; y < h; y++) { o[y * w + x] = (float) (q / (2 * r + 1)); q += t[Math.min(h - 1, y + r + 1) * w + x] - t[Math.max(0, y - r) * w + x]; }
        } });
        return o;
    }

    /** Kenarları koruyan yumuşatma (guided filter): ışık çevresinde hale oluşturmaz. */
    static float[] kenarKoru(float[] s, int w, int h, int r, float e) {
        float[] m = kutu(s, w, h, r), k = new float[s.length];
        for (int i = 0; i < s.length; i++) k[i] = s[i] * s[i];
        k = kutu(k, w, h, r);
        float[] a = new float[s.length], b = new float[s.length];
        for (int i = 0; i < s.length; i++) { float var = k[i] - m[i] * m[i]; a[i] = var / (var + e); b[i] = m[i] * (1 - a[i]); }
        a = kutu(a, w, h, r); b = kutu(b, w, h, r);
        for (int i = 0; i < s.length; i++) a[i] = a[i] * s[i] + b[i];
        return a;
    }

    public static int[] uygula(int[] p, int w, int h, Ayar a) {
        Harita t0 = kucult(p, w, h, 320);
        int r0 = Math.max(2, Math.max(t0.w, t0.h) / 22);
        Harita taban = new Harita(t0.w, t0.h, kenarKoru(t0.v, t0.w, t0.h, r0, 0.012f), w, h);
        Harita orta = null;
        if (a.doku != 0) { Harita o0 = kucult(p, w, h, 1100); orta = new Harita(o0.w, o0.h, kenarKoru(o0.v, o0.w, o0.h, Math.max(2, Math.max(o0.w, o0.h) / 170), 0.0035f), w, h); }
        final Harita ortaS = orta;
        float uzun = Math.max(w, h);
        int nn = a.noktalar == null ? 0 : a.noktalar.length;
        float[][] nr = new float[nn][];
        for (int i = 0; i < nn; i++) nr[i] = renk(p, w, h, a.noktalar[i][0], a.noktalar[i][1]);
        int[] o = new int[p.length];
        bol(h, (ya, yb) -> {
            for (int y = ya; y < yb; y++) for (int x = 0; x < w; x++) {
                int i = y * w + x, c = p[i];
                float r = ((c >> 16) & 255) / 255f, g = ((c >> 8) & 255) / 255f, b = (c & 255) / 255f;
                if (a.sicak != 0) { r *= 1 + .13f * a.sicak; g *= 1 + .02f * a.sicak; b *= 1 - .17f * a.sicak; }
                float Y = .299f * r + .587f * g + .114f * b, d = taban.al(x, y);
                float us = -a.pozlama * .95f, kon = a.kontrast, doy = a.doygun;
                // Gölge ve parlak alanlar, pikselin değil çevresinin ışığına göre açılır: ayrıntı korunur
                us -= a.golge * 1.15f * (1 - yumusak(.08f, .62f, d));
                us -= a.parlak * 1.15f * yumusak(.42f, .95f, d);
                for (int k = 0; k < nn; k++) {
                    float[] q = a.noktalar[k]; float dx = x / uzun - q[0] * w / uzun, dy = y / uzun - q[1] * h / uzun;
                    float m = (dx * dx + dy * dy) / (q[2] * q[2]); if (m > 1) continue;
                    float fr = r - nr[k][0], fg = g - nr[k][1], fb = b - nr[k][2];
                    float g1 = (1 - m) * (1 - m) * (float) Math.exp(-(fr * fr + fg * fg + fb * fb) / .09f);
                    us -= q[3] * 1.2f * g1; kon += q[4] * g1; doy += q[5] * g1;
                }
                float Z = kis(Y);
                if (us != 0) Z = (float) Math.pow(Z, Math.pow(2, us));
                if (a.ambiyans != 0) { float f = Y - d; Z += a.ambiyans * .55f * f / (1 + 2.2f * Math.abs(f)); }
                if (ortaS != null) { float f = Y - ortaS.al(x, y); Z += a.doku * 1.5f * f / (1 + 5 * Math.abs(f)); }
                if (a.keskin > 0 && x > 0 && y > 0 && x < w - 1 && y < h - 1) {
                    float q = (isik(p[i - 1]) + isik(p[i + 1]) + isik(p[i - w]) + isik(p[i + w])) * .17f + (isik(p[i - w - 1]) + isik(p[i - w + 1]) + isik(p[i + w - 1]) + isik(p[i + w + 1])) * .08f;
                    float f = isik(c) - q; Z += a.keskin * 1.7f * f / (1 + 6 * Math.abs(f)) * yumusak(.004f, .02f, Math.abs(f));
                }
                Z = kis(Z);
                if (kon > 0) Z += Math.min(1, kon) * (Z * Z * (3 - 2 * Z) - Z) * 1.1f; else if (kon < 0) Z += -Math.max(-1, kon) * .5f * (.5f - Z);
                if (a.egri != null) { float f = kis(Z) * 255; int f0 = (int) f; Z = a.egri[f0] + (a.egri[Math.min(255, f0 + 1)] - a.egri[f0]) * (f - f0); }
                if (a.kenar > 0) { float dx = (x - w / 2f) / (w / 2f), dy = (y - h / 2f) / (h / 2f); Z *= 1 - a.kenar * .75f * yumusak(.35f, 1.35f, (float) Math.sqrt(dx * dx + dy * dy)); }
                Z = kis(Z);
                float oran = Y > .004f ? (float) Math.pow(Math.min(4, Z / Y), .85) : 1, ks = 1 + doy + a.ambiyans * .18f;
                if (a.canli != 0) { float mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b)); ks += a.canli * (1 - kis((mx - mn) / Math.max(.05f, mx))) * 1.1f; }
                oran *= Math.max(0, ks);
                r = Z + (r - Y) * oran; g = Z + (g - Y) * oran; b = Z + (b - Y) * oran;
                // Taşan renk beyaza kesilmesin: doygunluk, renk sığana kadar azaltılır
                float mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b)), s = 1;
                if (mx > 1) s = Math.min(s, (1 - Z) / (mx - Z)); if (mn < 0) s = Math.min(s, Z / (Z - mn));
                if (s < 1) { r = Z + (r - Z) * s; g = Z + (g - Z) * s; b = Z + (b - Z) * s; }
                o[i] = (c & 0xFF000000) | (Math.round(kis(r) * 255) << 16) | (Math.round(kis(g) * 255) << 8) | Math.round(kis(b) * 255);
            }
        });
        return o;
    }

    private static float[] renk(int[] p, int w, int h, float x, float y) {
        int cx = Math.min(w - 1, (int) (x * w)), cy = Math.min(h - 1, (int) (y * h)), k = Math.max(1, Math.max(w, h) / 250); float r = 0, g = 0, b = 0; int n = 0;
        for (int yy = Math.max(0, cy - k); yy <= Math.min(h - 1, cy + k); yy++) for (int xx = Math.max(0, cx - k); xx <= Math.min(w - 1, cx + k); xx++) { int c = p[yy * w + xx]; r += (c >> 16) & 255; g += (c >> 8) & 255; b += c & 255; n++; }
        return new float[]{r / n / 255, g / n / 255, b / n / 255};
    }

    /** Fotoğrafa bakıp dengeli ayar önerir. */
    public static Ayar oto(int[] p, int w, int h) {
        int[] s = new int[256]; double doy = 0; int n = 0, adim = Math.max(1, p.length / 200000);
        for (int i = 0; i < p.length; i += adim) { int c = p[i]; s[Math.round(isik(c) * 255)]++; int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255, mx = Math.max(r, Math.max(g, b)); doy += mx == 0 ? 0 : (mx - Math.min(r, Math.min(g, b))) / (double) mx; n++; }
        float lo = yuzde(s, n, .01f), m = yuzde(s, n, .5f), hi = yuzde(s, n, .99f); doy /= n;
        Ayar a = new Ayar();
        a.pozlama = Math.max(-.35f, Math.min(.55f, (.46f - m) * 1.1f));
        a.golge = Math.max(0, Math.min(.5f, (.3f - yuzde(s, n, .25f)) * 1.5f)); a.parlak = -Math.max(0, Math.min(.45f, (hi - .93f) * 5));
        a.kontrast = Math.max(.05f, Math.min(.5f, (.85f - (hi - lo)) * 1.4f)); a.ambiyans = .22f; a.doku = .14f; a.canli = (float) Math.max(0, Math.min(.35, (.42 - doy) * .9));
        // Soluk fotoğrafta uçlar tam siyah ve beyaza çekilir
        if (hi - lo < .8f) { a.egri = new float[256]; for (int i = 0; i < 256; i++) a.egri[i] = kis((i / 255f - lo * .8f) / Math.max(.2f, hi + (1 - hi) * .2f - lo * .8f)); a.kontrast = Math.min(a.kontrast, .2f); }
        return a;
    }
    private static float yuzde(int[] s, int n, float o) { int t = 0; for (int i = 0; i < 256; i++) { t += s[i]; if (t >= n * o) return i / 255f; } return 1; }

    /** Noktalardan (x artan, 0–1) taşma yapmayan yumuşak eğri. */
    public static float[] egri(float[] x, float[] y) {
        int n = x.length; float[] d = new float[n - 1], m = new float[n], o = new float[256];
        for (int i = 0; i < n - 1; i++) d[i] = (y[i + 1] - y[i]) / Math.max(1e-4f, x[i + 1] - x[i]);
        m[0] = d[0]; m[n - 1] = d[n - 2];
        for (int i = 1; i < n - 1; i++) m[i] = d[i - 1] * d[i] <= 0 ? 0 : 2 * d[i - 1] * d[i] / (d[i - 1] + d[i]);
        for (int q = 0; q < 256; q++) {
            float v = q / 255f; if (v <= x[0]) { o[q] = y[0]; continue; } if (v >= x[n - 1]) { o[q] = y[n - 1]; continue; }
            int i = 0; while (v > x[i + 1]) i++;
            float k = x[i + 1] - x[i], t = (v - x[i]) / k, t2 = t * t, t3 = t2 * t;
            o[q] = kis((2 * t3 - 3 * t2 + 1) * y[i] + (t3 - 2 * t2 + t) * k * m[i] + (-2 * t3 + 3 * t2) * y[i + 1] + (t3 - t2) * k * m[i + 1]);
        }
        return o;
    }

    // ---------- Eski fotoğraf onarma ----------

    /** yuz: yüzlerin x, y, yarıçapı (piksel); ağız ve göz çizik sanılmasın diye. cizik, kumlanma, renk: 0..1. Çizik ve tozları bulup doldurur, kumlanmayı azaltır, solmuş renkleri geri getirir. */
    public static int[] onar(int[] p, int w, int h, float cizik, float kumlanma, float renk, float[][] yuz) {
        int[] q = p.clone();
        if (cizik > 0) {
            // Önce ince çizik ve tozlar, sonra kalın çizikler
            int uz = Math.min(1600, Math.max(w, h));
            q = ince(q, w, h, cizikBul(q, w, h, cizik, Math.max(3, uz / 260), false, yuz));
            q = ince(q, w, h, cizikBul(q, w, h, cizik, Math.max(6, uz / 105), true, yuz));
        }
        if (kumlanma > 0) q = arindir(q, w, h, kumlanma);
        if (renk > 0) q = canlandir(q, w, h, renk);
        return q;
    }

    /** Çevresindeki dokuya göre belirgin biçimde açık ya da koyu, ince ve uzun ya da tek başına duran lekeler. */
    static boolean[] cizikBul(int[] p, int w, int h, float g, int r, boolean genis, float[][] yuz) {
        Harita s = kucult(p, w, h, 1600); int W = s.w, H = s.h; float[] v = s.v;
        float[] ac = uc(uc(v, W, H, r, false), W, H, r, true), kapa = uc(uc(v, W, H, r, true), W, H, r, false), fark = new float[v.length];
        for (int i = 0; i < v.length; i++) fark[i] = Math.max(v[i] - ac[i], kapa[i] - v[i]);
        // Yerel doku yoğunluğu: saç, kumaş gibi yerlerde eşik yükselir
        // (tavan: kalın bir çizik kendi eşiğini yükseltip saklanmasın)
        float[] tavan = new float[fark.length]; for (int i = 0; i < fark.length; i++) tavan[i] = Math.min(fark[i], .07f);
        float[] doku = kutu(tavan, W, H, Math.max(20, r * 4));
        boolean[] m = new boolean[v.length];
        float mut = .16f - .08f * g, kat = 4f - 1.9f * g;
        for (int i = 0; i < v.length; i++) m[i] = fark[i] > mut && fark[i] > doku[i] * kat;
        // Çok küçük ya da geniş kümeler çizik değildir
        int[] et = new int[v.length], yigin = new int[v.length]; int no = 0;
        for (int i = 0; i < v.length; i++) if (m[i] && et[i] == 0) {
            no++; int t = 0, u = 0, x0 = W, x1 = 0, y0 = H, y1 = 0; yigin[u++] = i; et[i] = no;
            while (t < u) { int j = yigin[t++], x = j % W, y = j / W; x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y);
                for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) { int xx = x + dx, yy = y + dy; if (xx < 0 || yy < 0 || xx >= W || yy >= H) continue; int k = yy * W + xx; if (m[k] && et[k] == 0) { et[k] = no; yigin[u++] = k; } } }
            double boy = Math.hypot(x1 - x0 + 1, y1 - y0 + 1), kalin = u / boy;
            float buyuk = Math.max(W, H);
            boolean cizgi = genis ? boy > buyuk * .11f && boy / kalin > 16 : boy > buyuk * .03f && boy / kalin > 11, toz = !genis && boy <= 11 && u >= 3 && g > .35f;
            if (yuz != null) for (float[] f : yuz) { float mx = (x0 + x1) / 2f * w / W, my = (y0 + y1) / 2f * h / H; if (Math.hypot(mx - f[0], my - f[1]) < f[2] * 1.1f) { toz = toz && Math.hypot(mx - f[0], my - f[1]) > f[2] * .75f; cizgi = cizgi && boy * w / W > f[2] * .9f; } }
            if (!cizgi && !toz) for (int k = 0; k < u; k++) m[yigin[k]] = false;
        }
        boolean[] o = new boolean[w * h]; int ek = 1;
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) if (m[y * W + x]) {
            int xa = Math.max(0, (int) ((x - ek) * (long) w / W)), xb = Math.min(w, (int) ((x + ek + 1) * (long) w / W) + 1), ya = Math.max(0, (int) ((y - ek) * (long) h / H)), yb = Math.min(h, (int) ((y + ek + 1) * (long) h / H) + 1);
            for (int yy = ya; yy < yb; yy++) for (int xx = xa; xx < xb; xx++) o[yy * w + xx] = true;
        }
        return o;
    }

    /** Kare pencerede en küçük ya da en büyük değer (açma/kapama için). */
    private static float[] uc(float[] s, int w, int h, int r, boolean buyuk) {
        float[] t = new float[s.length], o = new float[s.length];
        bol(h, (a, b) -> { for (int y = a; y < b; y++) for (int x = 0; x < w; x++) { float e = s[y * w + x]; for (int k = Math.max(0, x - r); k <= Math.min(w - 1, x + r); k++) { float q = s[y * w + k]; if (buyuk ? q > e : q < e) e = q; } t[y * w + x] = e; } });
        bol(h, (a, b) -> { for (int y = a; y < b; y++) for (int x = 0; x < w; x++) { float e = t[y * w + x]; for (int k = Math.max(0, y - r); k <= Math.min(h - 1, y + r); k++) { float q = t[k * w + x]; if (buyuk ? q > e : q < e) e = q; } o[y * w + x] = e; } });
        return o;
    }

    /** İnce boşlukları kenarlarından içeri doğru, komşu renklerle doldurur. */
    static int[] ince(int[] p, int w, int h, boolean[] m) {
        int[] o = p.clone(), kat = new int[p.length]; int[] sira = new int[p.length]; int u = 0, t = 0;
        for (int i = 0; i < p.length; i++) if (!m[i]) kat[i] = -1;
        for (int i = 0; i < p.length; i++) if (m[i]) { int x = i % w, y = i / w; if ((x > 0 && !m[i - 1]) || (x < w - 1 && !m[i + 1]) || (y > 0 && !m[i - w]) || (y < h - 1 && !m[i + w])) { kat[i] = 1; sira[u++] = i; } }
        while (t < u) { int i = sira[t++], x = i % w, y = i / w; int[] kom = {x > 0 ? i - 1 : -1, x < w - 1 ? i + 1 : -1, y > 0 ? i - w : -1, y < h - 1 ? i + w : -1}; for (int k : kom) if (k >= 0 && kat[k] == 0) { kat[k] = kat[i] + 1; sira[u++] = k; } }
        for (int s = 0; s < u; s++) { int i = sira[s], x = i % w, y = i / w; float r = 0, g = 0, b = 0, a = 0; int R = 4;
            for (int dy = -R; dy <= R; dy++) for (int dx = -R; dx <= R; dx++) { int xx = x + dx, yy = y + dy; if (xx < 0 || yy < 0 || xx >= w || yy >= h) continue; int k = yy * w + xx; if (kat[k] >= kat[i]) continue; float q = 1f / (dx * dx + dy * dy); int c = o[k]; r += q * ((c >> 16) & 255); g += q * ((c >> 8) & 255); b += q * (c & 255); a += q; }
            if (a > 0) o[i] = 0xFF000000 | (Math.round(r / a) << 16) | (Math.round(g / a) << 8) | Math.round(b / a); }
        return o;
    }

    /** Kumlanmayı kenarları bozmadan azaltır. */
    static int[] arindir(int[] p, int w, int h, float g) {
        int[] o = new int[p.length]; float e = .0006f + .0045f * g * g; int r = Math.max(2, Math.max(w, h) / 700);
        for (int i = 0; i < p.length; i++) o[i] = p[i] & 0xFF000000;
        for (int k = 16; k >= 0; k -= 8) {
            float[] s = new float[p.length]; for (int i = 0; i < p.length; i++) s[i] = ((p[i] >> k) & 255) / 255f;
            float[] y = kenarKoru(s, w, h, r, e); for (int i = 0; i < p.length; i++) o[i] |= Math.round(kis(s[i] + (y[i] - s[i]) * (.55f + .45f * g)) * 255) << k;
        }
        return o;
    }

    /** Sararma ve solmayı giderir: kanalları kendi aralığına açar, yerel kontrastı ve rengi yükseltir. */
    static int[] canlandir(int[] p, int w, int h, float g) {
        int[][] s = new int[3][256]; int n = 0, adim = Math.max(1, p.length / 300000); double doy = 0;
        for (int i = 0; i < p.length; i += adim) { int c = p[i], r = (c >> 16) & 255, gg = (c >> 8) & 255, b = c & 255; s[0][r]++; s[1][gg]++; s[2][b]++; doy += Math.abs(r - gg) + Math.abs(gg - b); n++; }
        float[][] lut = new float[3][256]; float[] lo = new float[3], hi = new float[3], or = new float[3];
        for (int k = 0; k < 3; k++) { lo[k] = yuzde(s[k], n, .006f); hi[k] = yuzde(s[k], n, .992f); or[k] = yuzde(s[k], n, .5f); }
        float hedef = 0; for (int k = 0; k < 3; k++) hedef += kis((or[k] - lo[k]) / Math.max(.15f, hi[k] - lo[k])) / 3;
        for (int k = 0; k < 3; k++) { float o1 = Math.max(.05f, Math.min(.95f, (or[k] - lo[k]) / Math.max(.15f, hi[k] - lo[k])));
            // Orta tonları da yaklaştırmak sarı tonu alır; tam eşitlemek sahnenin rengini bozacağından yarı yolda kalınır
            float us = (float) (1 + (Math.log(Math.max(.05f, hedef)) / Math.log(o1) - 1) * .6);
            for (int i = 0; i < 256; i++) { float v = i / 255f; lut[k][i] = v + ((float) Math.pow(kis((v - lo[k]) / Math.max(.15f, hi[k] - lo[k])), us) - v) * g; } }
        int[] o = new int[p.length];
        for (int i = 0; i < p.length; i++) { int c = p[i]; o[i] = (c & 0xFF000000) | (Math.round(lut[0][(c >> 16) & 255] * 255) << 16) | (Math.round(lut[1][(c >> 8) & 255] * 255) << 8) | Math.round(lut[2][c & 255] * 255); }
        Ayar a = new Ayar(); a.ambiyans = .25f * g; a.doku = .18f * g; a.keskin = .25f * g; a.canli = .3f * g;
        return uygula(o, w, h, a);
    }

    // ---------- Leke ve nesne silme ----------

    /** İşaretli yeri, fotoğrafın başka yerlerindeki benzer dokuyla doldurur (PatchMatch, kabadan inceye). */
    public static int[] doldur(int[] p, int w, int h, boolean[] m) {
        int x0 = w, y0 = h, x1 = -1, y1 = -1;
        for (int i = 0; i < m.length; i++) if (m[i]) { int x = i % w, y = i / w; x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y); }
        if (x1 < 0) return p;
        // Yalnızca çevresiyle ilgilenilir: hem hızlı hem de uzaktaki ilgisiz doku karışmaz
        int pay = Math.max(48, (int) (Math.max(x1 - x0, y1 - y0) * 1.1f)); x0 = Math.max(0, x0 - pay); y0 = Math.max(0, y0 - pay); x1 = Math.min(w - 1, x1 + pay); y1 = Math.min(h - 1, y1 + pay);
        int W = x1 - x0 + 1, H = y1 - y0 + 1; int[] q = new int[W * H]; boolean[] n = new boolean[W * H]; int bos = 0;
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) { q[y * W + x] = p[(y + y0) * w + x + x0]; n[y * W + x] = m[(y + y0) * w + x + x0]; if (!n[y * W + x]) bos++; }
        if (bos < 200) return ince(p, w, h, m);
        float k = Math.max(1f, Math.max(W, H) / 640f);
        int cw = Math.max(16, Math.round(W / k)), ch = Math.max(16, Math.round(H / k));
        int[] c = k > 1 ? boyutla(q, W, H, cw, ch) : q; boolean[] cn = k > 1 ? maskeKucult(n, W, H, cw, ch) : n;
        int[][] sonuc = esle(c, cw, ch, cn);
        int[] dolu = sonuc[0], f = sonuc[1];
        int[] o = p.clone();
        // Büyük fotoğrafta bulunan eşleşmeler tam çözünürlükteki piksellerden okunur, sonuç bulanık olmaz
        float[] yum = new float[W * H]; for (int i = 0; i < n.length; i++) yum[i] = n[i] ? 1 : 0; int yr = Math.max(1, Math.round(k * 1.5f)); yum = kutu(yum, W, H, yr);
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) { int i = y * W + x; if (yum[i] <= 0) continue;
            int yeni;
            if (k <= 1) yeni = dolu[i]; else {
                float fx = (x + .5f) * cw / W - .5f, fy = (y + .5f) * ch / H - .5f; int ax = Math.max(0, Math.min(cw - 1, Math.round(fx))), ay = Math.max(0, Math.min(ch - 1, Math.round(fy))), j = f[ay * cw + ax];
                int kaba = ornek(dolu, cw, ch, fx, fy);
                if (cn[ay * cw + ax]) { int sx = j % cw, sy = j / cw; int tx = Math.max(0, Math.min(W - 1, Math.round(x + (sx - ax) * (float) W / cw))), ty = Math.max(0, Math.min(H - 1, Math.round(y + (sy - ay) * (float) H / ch)));
                    if (!n[ty * W + tx]) { int ince = q[ty * W + tx], dus = ornek(c, cw, ch, (tx + .5f) * cw / W - .5f, (ty + .5f) * ch / H - .5f); yeni = topla(kaba, ince, dus); } else yeni = kaba; } else yeni = kaba; }
            float a = n[i] ? 1 : yum[i]; if (!n[i]) a = a * .8f;
            o[(y + y0) * w + x + x0] = karis(q[i], yeni, a); }
        return o;
    }
    private static int karis(int a, int b, float t) { int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t), g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t), c = Math.round((a & 255) * (1 - t) + (b & 255) * t); return 0xFF000000 | (r << 16) | (g << 8) | c; }
    private static int topla(int kaba, int ince, int dus) { int s = 0xFF000000; for (int k = 16; k >= 0; k -= 8) s |= Math.max(0, Math.min(255, ((kaba >> k) & 255) + ((ince >> k) & 255) - ((dus >> k) & 255))) << k; return s; }
    private static int ornek(int[] p, int w, int h, float x, float y) { x = Math.max(0, Math.min(w - 1.001f, x)); y = Math.max(0, Math.min(h - 1.001f, y)); int a = (int) x, b = (int) y; int i = b * w + a; return karis(karis(p[i], p[i + 1], x - a), karis(p[i + w], p[i + w + 1], x - a), y - b); }
    private static int[] boyutla(int[] p, int w, int h, int W, int H) {
        int[] o = new int[W * H];
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) { int xa = x * w / W, xb = Math.max(xa + 1, (x + 1) * w / W), ya = y * h / H, yb = Math.max(ya + 1, (y + 1) * h / H); long r = 0, g = 0, b = 0; int n = 0;
            for (int yy = ya; yy < yb; yy++) for (int xx = xa; xx < xb; xx++) { int c = p[yy * w + xx]; r += (c >> 16) & 255; g += (c >> 8) & 255; b += c & 255; n++; } o[y * W + x] = 0xFF000000 | ((int) (r / n) << 16) | ((int) (g / n) << 8) | (int) (b / n); }
        return o;
    }
    private static boolean[] maskeKucult(boolean[] m, int w, int h, int W, int H) {
        boolean[] o = new boolean[W * H];
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) { int xa = x * w / W, xb = Math.max(xa + 1, (x + 1) * w / W), ya = y * h / H, yb = Math.max(ya + 1, (y + 1) * h / H); boolean v = false; for (int yy = ya; yy < yb && !v; yy++) for (int xx = xa; xx < xb; xx++) if (m[yy * w + xx]) { v = true; break; } o[y * W + x] = v; }
        return o;
    }

    private static final int YR = 3;

    private static int[][] esle(int[] p, int w, int h, boolean[] m) {
        List<int[]> ps = new ArrayList<>(); List<boolean[]> ms = new ArrayList<>(); List<int[]> bs = new ArrayList<>();
        ps.add(p); ms.add(m); bs.add(new int[]{w, h});
        while (Math.min(w, h) > 40 && ps.size() < 6) { int W = w / 2, H = h / 2; boolean[] km = maskeKucult(m, w, h, W, H); int bos = 0; for (boolean b : km) if (!b) bos++; if (bos < 150) break;
            // Küçültürken silinen nesnenin rengi kenara bulaşmasın
            p = boyutla(ince(p, w, h, m), w, h, W, H); m = km; w = W; h = H; ps.add(p); ms.add(m); bs.add(new int[]{w, h}); }
        Random z = new Random(11); int[] f = null, o = null; int ow = 0, oh = 0;
        for (int s = ps.size() - 1; s >= 0; s--) {
            int[] src = ps.get(s); boolean[] mk = ms.get(s); int W = bs.get(s)[0], H = bs.get(s)[1];
            boolean[] uygun = new boolean[W * H]; int[] adres = new int[W * H]; int ad = 0;
            float[] mf = new float[W * H]; for (int i = 0; i < mf.length; i++) mf[i] = mk[i] ? 1 : 0; float[] yk = kutu(mf, W, H, YR);
            for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) { boolean ic = x >= YR && y >= YR && x < W - YR && y < H - YR && yk[y * W + x] < 1e-4f; uygun[y * W + x] = ic; if (ic) adres[ad++] = y * W + x; }
            if (ad == 0) { if (f == null) { int[] d = ince(src, W, H, mk); int[] g = new int[W * H]; for (int i = 0; i < g.length; i++) g[i] = i; f = g; o = d; ow = W; oh = H; } continue; }
            int[] nf = new int[W * H], im;
            if (f == null) { im = ince(src, W, H, mk); for (int i = 0; i < nf.length; i++) nf[i] = adres[z.nextInt(ad)]; }
            else { im = src.clone(); for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) { int i = y * W + x, ox = Math.min(ow - 1, x * ow / W), oy = Math.min(oh - 1, y * oh / H), j = f[oy * ow + ox]; int sx = Math.min(W - 1, (j % ow) * W / ow + (x - ox * W / ow)), sy = Math.min(H - 1, (j / ow) * H / oh + (y - oy * H / oh)); int t = sy * W + sx; nf[i] = uygun[t] ? t : adres[z.nextInt(ad)]; if (mk[i]) im[i] = uygun[t] ? src[t] : o[oy * ow + ox]; } }
            // Yalnızca boşluğa değen yamalar aranır
            int[] is = new int[W * H]; int in = 0; for (int i = 0; i < is.length; i++) if (yk[i] > 1e-4f) is[in++] = i;
            float[] uz = new float[W * H];
            int tur = s == 0 ? 3 : 6;
            for (int t = 0; t < tur; t++) {
                for (int q = 0; q < in; q++) uz[is[q]] = uzak(im, W, H, is[q], nf[is[q]], Float.MAX_VALUE);
                for (int g = 0; g < 3; g++) { boolean ileri = g % 2 == 0;
                    for (int qq = 0; qq < in; qq++) { int i = is[ileri ? qq : in - 1 - qq], x = i % W, y = i / W, d = ileri ? -1 : 1;
                        if (x + d >= 0 && x + d < W) { int j = nf[i + d] - d; if (j >= 0 && j < uygun.length && uygun[j] && j / W == nf[i + d] / W) { float u = uzak(im, W, H, i, j, uz[i]); if (u < uz[i]) { uz[i] = u; nf[i] = j; } } }
                        if (y + d >= 0 && y + d < H) { int j = nf[i + d * W] - d * W; if (j >= 0 && j < uygun.length && uygun[j]) { float u = uzak(im, W, H, i, j, uz[i]); if (u < uz[i]) { uz[i] = u; nf[i] = j; } } }
                        for (int R = Math.max(W, H); R >= 1; R /= 2) { int bx = nf[i] % W + z.nextInt(2 * R + 1) - R, by = nf[i] / W + z.nextInt(2 * R + 1) - R; if (bx < 0 || by < 0 || bx >= W || by >= H) continue; int j = by * W + bx; if (!uygun[j]) continue; float u = uzak(im, W, H, i, j, uz[i]); if (u < uz[i]) { uz[i] = u; nf[i] = j; } }
                    } }
                // Oylama: boşluktaki her piksel, üstüne düşen yamaların ağırlıklı ortalamasıdır; son turda en iyi yama kazanır
                int[] yeni = im.clone(); boolean son = s == 0 && t == tur - 1;
                for (int q = 0; q < in; q++) { int i = is[q]; if (!mk[i]) continue; int x = i % W, y = i / W; float r = 0, gg = 0, b = 0, a = 0;
                    for (int dy = -YR; dy <= YR; dy++) for (int dx = -YR; dx <= YR; dx++) { int xx = x + dx, yy = y + dy; if (xx < 0 || yy < 0 || xx >= W || yy >= H) continue; int k = yy * W + xx, j = nf[k] - dy * W - dx; float gu = (float) Math.exp(-uz[k] / (son ? 250 : 900)) * (son ? (float) Math.exp(-(dx * dx + dy * dy) / 3f) : 1) + 1e-6f; int c = src[j]; r += gu * ((c >> 16) & 255); gg += gu * ((c >> 8) & 255); b += gu * (c & 255); a += gu; }
                    yeni[i] = 0xFF000000 | (Math.round(r / a) << 16) | (Math.round(gg / a) << 8) | Math.round(b / a); }
                im = yeni;
            }
            f = nf; o = im; ow = W; oh = H;
        }
        return new int[][]{o, f};
    }

    private static float uzak(int[] a, int w, int h, int i, int j, float kes) {
        int x = i % w, y = i / w; float t = 0; int n = 0; float sinir = kes == Float.MAX_VALUE ? kes : kes * 49;
        for (int dy = -YR; dy <= YR; dy++) { int yy = y + dy; if (yy < 0 || yy >= h) continue;
            for (int dx = -YR; dx <= YR; dx++) { int xx = x + dx; if (xx < 0 || xx >= w) continue; int c = a[yy * w + xx], d = a[j + dy * w + dx]; int r = ((c >> 16) & 255) - ((d >> 16) & 255), g = ((c >> 8) & 255) - ((d >> 8) & 255), b = (c & 255) - (d & 255); t += r * r + g * g + b * b; n++; }
            if (t > sinir) return Float.MAX_VALUE; }
        return t / n;
    }
}
