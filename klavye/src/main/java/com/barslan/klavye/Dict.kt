package com.barslan.klavye

import android.content.Context
import org.json.JSONObject
import java.util.Locale
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sqrt

val TR: Locale = Locale("tr")

/**
 * Türkçe kelime sözlüğü (sıklık listesi) + kullanıcının öğrendiği kelimeler.
 * Öneri: önek tamamlama + yazım hatası düzeltme (yakın tuşlar daha ucuz).
 * Kaydırarak yazma: parmak izini kelimelerin ideal tuş yoluyla karşılaştırır.
 */
class Dict(private val ctx: Context) {
    @Volatile var ready = false; private set
    private var words: Array<String> = emptyArray()
    private var freq: IntArray = IntArray(0)
    /** ilk harfe göre kelime indeksleri */
    private val byFirst = HashMap<Char, IntArray>()
    private val index = HashMap<String, Int>()
    private val user = HashMap<String, Int>()

    fun load() {
        if (ready) return
        val w = ArrayList<String>(110000); val f = ArrayList<Int>(110000)
        ctx.assets.open("sozluk.txt").bufferedReader().useLines { lines ->
            lines.forEach { l ->
                val sp = l.indexOf(' ')
                if (sp > 0) { w.add(l.substring(0, sp)); f.add(l.substring(sp + 1).trim().toIntOrNull() ?: 1) }
            }
        }
        runCatching {
            val o = JSONObject(prefs().getString("user", "{}") ?: "{}")
            o.keys().forEach { user[it] = o.getInt(it) }
        }
        val have = HashSet(w)
        user.keys.filter { it !in have }.forEach { w.add(it); f.add(0) }
        words = w.toTypedArray(); freq = f.toIntArray()
        words.forEachIndexed { i, s -> index[s] = i }
        val groups = HashMap<Char, ArrayList<Int>>()
        words.forEachIndexed { i, s -> if (s.isNotEmpty()) groups.getOrPut(s[0]) { ArrayList() }.add(i) }
        groups.forEach { (k, v) -> byFirst[k] = v.toIntArray() }
        ready = true
    }

    private fun prefs() = ctx.getSharedPreferences("klavye", Context.MODE_PRIVATE)

    fun contains(w: String) = index.containsKey(w.lowercase(TR)) || user.containsKey(w.lowercase(TR))

    private fun score(i: Int): Double {
        val u = user[words[i]] ?: 0
        return ln(freq[i] + 2.0) + u * 2.5
    }

    /** Yazılan kelimeyi öğren: iki kez yazılınca öneri olur. */
    fun learn(word: String) {
        val w = word.lowercase(TR)
        if (w.length < 2 || w.any { !it.isLetter() && it != '\'' }) return
        user[w] = (user[w] ?: 0) + 1
        if (!index.containsKey(w) && (user[w] ?: 0) >= 2) {
            // yeni kelimeyi listeye ekle
            words += w; freq += 0; index[w] = words.size - 1
            byFirst[w[0]] = (byFirst[w[0]] ?: IntArray(0)) + (words.size - 1)
        }
        if (user.size > 3000) user.entries.sortedBy { it.value }.take(500).forEach { user.remove(it.key) }
        prefs().edit().putString("user", JSONObject(user as Map<*, *>).toString()).apply()
    }

    fun forget(word: String) {
        user.remove(word.lowercase(TR))
        prefs().edit().putString("user", JSONObject(user as Map<*, *>).toString()).apply()
    }

    data class Sug(val word: String, val score: Double, val exact: Boolean, val correction: Boolean)

    /**
     * typed: yazılan (küçük harf). near: tuş komşulukları (yakın tuş hatası ucuz).
     * Dönen ilk öğe varsa ve correction=true ise otomatik düzeltme adayıdır.
     */
    fun suggest(typed: String, near: Map<Char, Set<Char>>, max: Int = 3): List<Sug> {
        if (!ready || typed.isEmpty()) return emptyList()
        val t = typed.lowercase(TR)
        val out = HashMap<String, Sug>()
        val firsts = HashSet<Char>().apply { add(t[0]); near[t[0]]?.let { addAll(it) } }
        for (fc in firsts) {
            val ids = byFirst[fc] ?: continue
            for (i in ids) {
                val w = words[i]
                if (w.length < t.length - 2 || w.length > t.length + 12) continue
                val base = score(i)
                if (w == t) { out[w] = Sug(w, base + 30, true, false); continue }
                if (fc == t[0] && w.startsWith(t)) {
                    // tamamlama: kısa tamamlamalar biraz önde
                    val s = base + 6 - (w.length - t.length) * 0.35
                    if ((out[w]?.score ?: -1e9) < s) out[w] = Sug(w, s, false, false)
                    continue
                }
                if (kotlin.math.abs(w.length - t.length) > 2) continue
                val d = dist(t, w, near, 2.1)
                if (d <= 2.0) {
                    val s = base + 8 - d * 5.5
                    if ((out[w]?.score ?: -1e9) < s) out[w] = Sug(w, s, false, true)
                }
            }
        }
        return out.values.sortedByDescending { it.score }.take(max)
    }

    /** Yakın tuş farkı 0,5; diğer değişiklikler 1 (Damerau). Sınırı aşınca erken çıkar. */
    private fun dist(a: String, b: String, near: Map<Char, Set<Char>>, cap: Double): Double {
        val n = a.length; val m = b.length
        var prev2 = DoubleArray(m + 1); var prev = DoubleArray(m + 1) { it.toDouble() }; var cur = DoubleArray(m + 1)
        for (i in 1..n) {
            cur[0] = i.toDouble(); var rowMin = cur[0]
            for (j in 1..m) {
                val ca = a[i - 1]; val cb = b[j - 1]
                val sub = when { ca == cb -> 0.0; deaccent(ca) == deaccent(cb) -> 0.25; near[ca]?.contains(cb) == true -> 0.5; else -> 1.0 }
                var v = min(min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + sub)
                if (i > 1 && j > 1 && ca == b[j - 2] && a[i - 2] == cb) v = min(v, prev2[j - 2] + 0.6)
                cur[j] = v; if (v < rowMin) rowMin = v
            }
            if (rowMin > cap) return 99.0
            val t = prev2; prev2 = prev; prev = cur; cur = t
        }
        return prev[m]
    }

    private fun deaccent(c: Char) = when (c) { 'ç' -> 'c'; 'ğ' -> 'g'; 'ı' -> 'i'; 'ö' -> 'o'; 'ş' -> 's'; 'ü' -> 'u'; else -> c }

    // ---------- Kaydırarak yazma ----------

    /**
     * path: parmak noktaları; keyAt: noktadaki harf; center: harfin tuş merkezi; keyW: tuş genişliği.
     */
    fun gesture(path: List<Pair<Float, Float>>, keyAt: (Float, Float) -> Char?, center: (Char) -> Pair<Float, Float>?,
                keyW: Float, max: Int = 4): List<String> {
        if (!ready || path.size < 2) return emptyList()
        val start = keyAt(path.first().first, path.first().second) ?: return emptyList()
        val end = keyAt(path.last().first, path.last().second)
        val user = resample(path, 32)
        val starts = HashSet<Char>().apply { add(start); addAll(neighbors(path.first(), keyAt, keyW)) }
        val ends = HashSet<Char>().apply { end?.let { add(it) }; addAll(neighbors(path.last(), keyAt, keyW)) }
        // Yolun geçtiği harfler (kaba filtre)
        val passed = HashSet<Char>(); path.forEach { (x, y) -> keyAt(x, y)?.let { passed.add(it) } }
        val pathLen = length(path)
        val res = ArrayList<Pair<String, Double>>()
        for (fc in starts) {
            val ids = byFirst[fc] ?: continue
            for (i in ids) {
                val w = words[i]
                if (w.length < 2 || w.last() !in ends) continue
                // kelimenin harflerinin çoğu yol üstünde olmalı
                var miss = 0; for (ch in w) if (ch !in passed) miss++
                if (miss > 1 + w.length / 4) continue
                val pts = ArrayList<Pair<Float, Float>>(w.length)
                var ok = true
                for (ch in w) { val cpt = center(ch); if (cpt == null) { ok = false; break }; if (pts.lastOrNull() != cpt) pts.add(cpt) }
                if (!ok) continue
                if (pts.size == 1) pts.add(pts[0])
                val ideal = length(pts)
                if (ideal > pathLen * 2.2 + keyW * 2 || ideal < pathLen * 0.35 - keyW) continue
                val r = resample(pts, 32)
                var d = 0.0
                for (k in 0 until 32) { val dx = r[k].first - user[k].first; val dy = r[k].second - user[k].second; d += sqrt((dx * dx + dy * dy).toDouble()) }
                d /= 32.0 * keyW
                val s = -d * 7.0 + score(i) * 0.55 - miss * 1.5
                res.add(w to s)
            }
        }
        return res.sortedByDescending { it.second }.map { it.first }.distinct().take(max)
    }

    private fun neighbors(p: Pair<Float, Float>, keyAt: (Float, Float) -> Char?, w: Float): List<Char> {
        val r = w * 0.45f
        return listOf(-r to 0f, r to 0f, 0f to -r, 0f to r).mapNotNull { (dx, dy) -> keyAt(p.first + dx, p.second + dy) }
    }

    private fun length(p: List<Pair<Float, Float>>): Float {
        var s = 0f
        for (i in 1 until p.size) { val dx = p[i].first - p[i - 1].first; val dy = p[i].second - p[i - 1].second; s += sqrt(dx * dx + dy * dy) }
        return s
    }

    private fun resample(p: List<Pair<Float, Float>>, n: Int): List<Pair<Float, Float>> {
        val total = length(p)
        if (total == 0f) return List(n) { p[0] }
        val step = total / (n - 1)
        val out = ArrayList<Pair<Float, Float>>(n); out.add(p[0])
        var acc = 0f; var i = 1; var prev = p[0]
        while (i < p.size && out.size < n) {
            val cur = p[i]
            val dx = cur.first - prev.first; val dy = cur.second - prev.second
            val d = sqrt(dx * dx + dy * dy)
            if (acc + d >= step && d > 0) {
                val t = (step - acc) / d
                val q = (prev.first + t * dx) to (prev.second + t * dy)
                out.add(q); prev = q; acc = 0f
            } else { acc += d; prev = cur; i++ }
        }
        while (out.size < n) out.add(p.last())
        return out
    }
}
