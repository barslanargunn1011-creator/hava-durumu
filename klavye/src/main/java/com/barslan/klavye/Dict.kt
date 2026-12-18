package com.barslan.klavye

import android.content.Context
import androidx.compose.ui.geometry.Offset
import java.io.File
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.hypot
import kotlin.math.log10

/**
 * Türkçe sözlük: kelime önerileri, otomatik düzeltme ve kaydırarak yazma (glide) çözümü.
 * Kelimeler sıklık sırasıyla gelir; kullanıcının yazdığı yeni kelimeler de öğrenilir.
 */
object Dict {
    val tr = Locale("tr", "TR")
    @Volatile var ready = false
        private set

    private var words: Array<String> = emptyArray()
    private var score: FloatArray = FloatArray(0)
    private val index = HashMap<String, Int>(160_000)
    private val foldBest = HashMap<String, Int>(160_000)
    private var folded: Array<String> = emptyArray()
    private var foldedIdx: IntArray = IntArray(0)
    @Volatile private var pairs: HashMap<String, IntArray>? = null
    private val user = HashMap<String, Int>()
    private var userFile: File? = null

    fun fold(s: String): String {
        val b = StringBuilder(s.length)
        for (c in s.lowercase(tr)) b.append(
            when (c) { 'ç' -> 'c'; 'ğ' -> 'g'; 'ı' -> 'i'; 'ö' -> 'o'; 'ş' -> 's'; 'ü' -> 'u'; 'â' -> 'a'; 'î' -> 'i'; 'û' -> 'u'; else -> c }
        )
        return b.toString()
    }

    fun load(c: Context) {
        if (ready) return
        val app = c.applicationContext
        thread(name = "sozluk") {
            runCatching {
                val w = ArrayList<String>(115_000)
                val sc = ArrayList<Float>(115_000)
                app.assets.open("sozluk.txt").bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        val sp = line.indexOf(' ')
                        if (sp > 0) { w.add(line.substring(0, sp)); sc.add(log10(line.substring(sp + 1).toDouble() + 1).toFloat()) }
                    }
                }
                words = w.toTypedArray()
                score = sc.toFloatArray()
                for (i in words.indices) {
                    index[words[i]] = i
                    val f = fold(words[i])
                    if (!foldBest.containsKey(f)) foldBest[f] = i
                }
                val order = words.indices.sortedBy { fold(words[it]) }
                foldedIdx = order.toIntArray()
                folded = Array(order.size) { fold(words[order[it]]) }
                userFile = File(app.filesDir, "ogrenilen.txt")
                userFile?.takeIf { it.exists() }?.readLines()?.forEach { l ->
                    val p = l.split(' '); if (p.size == 2) p[1].toIntOrNull()?.let { user[p[0]] = it }
                }
                ready = true
            }
        }
    }

    fun isWord(w: String): Boolean { val l = w.lowercase(tr); return index.containsKey(l) || (user[l] ?: 0) >= 2 }

    /** Kullanıcının yazdığı, sözlükte olmayan kelimeleri öğrenir (iki kez yazılınca öneride çıkar). */
    fun learn(w: String) {
        if (!ready || w.length < 2 || w.any { !it.isLetter() }) return
        val l = w.lowercase(tr)
        if (index.containsKey(l)) return
        user[l] = (user[l] ?: 0) + 1
        val f = userFile ?: return
        thread { runCatching { f.writeText(user.entries.sortedByDescending { it.value }.take(3000).joinToString("\n") { "${it.key} ${it.value}" }) } }
    }

    private fun lowerBound(key: String): Int {
        var lo = 0; var hi = folded.size
        while (lo < hi) { val m = (lo + hi) ushr 1; if (folded[m] < key) lo = m + 1 else hi = m }
        return lo
    }

    /** Yazılan parçayla başlayan en olası kelimeler (Türkçe harfsiz yazımı da tanır). */
    fun complete(typed: String, limit: Int = 4): List<String> {
        if (!ready || typed.isEmpty()) return emptyList()
        val low = typed.lowercase(tr)
        val f = fold(low)
        val found = ArrayList<Pair<String, Float>>()
        var at = lowerBound(f)
        var n = 0
        while (at < folded.size && folded[at].startsWith(f) && n < 5000) {
            val i = foldedIdx[at]
            val w = words[i]
            var s = score[i]
            if (w.startsWith(low)) s += 1.2f
            if (w.length == low.length) s += 0.8f
            found.add(w to s)
            at++; n++
        }
        for ((w, u) in user) if (u >= 2 && fold(w).startsWith(f)) found.add(w to (3.5f + u * 0.3f + if (w.startsWith(low)) 1.2f else 0f))
        return found.sortedByDescending { it.second }.map { it.first }.distinct().take(limit)
    }

    private const val ALPHABET = "abcçdefgğhıijklmnoöprsştuüvyz"

    private fun edits1(w: String): Sequence<String> = sequence {
        for (i in 0..w.length) {
            if (i < w.length) yield(w.removeRange(i, i + 1))
            if (i < w.length - 1) yield(w.substring(0, i) + w[i + 1] + w[i] + w.substring(i + 2))
            for (c in ALPHABET) {
                if (i < w.length) yield(w.substring(0, i) + c + w.substring(i + 1))
                yield(w.substring(0, i) + c + w.substring(i))
            }
        }
    }

    /** Otomatik düzeltme önerisi: Türkçe karakter eksikliği ya da tek harf hatası. Emin değilse null. */
    fun correction(typed: String): String? {
        if (!ready || typed.length < 2 || typed.any { !it.isLetter() }) return null
        val low = typed.lowercase(tr)
        if (index.containsKey(low) || (user[low] ?: 0) >= 1) return null
        foldBest[fold(low)]?.let { return words[it] }
        if (low.length < 3) return null
        var best = -1; var bestScore = 0f
        for (cand in edits1(low)) {
            val i = index[cand] ?: continue
            if (score[i] > bestScore) { bestScore = score[i]; best = i }
        }
        return if (best >= 0 && bestScore >= 2.6f) words[best] else null
    }

    private fun pairIndex(): HashMap<String, IntArray> = pairs ?: synchronized(this) {
        pairs ?: run {
            val m = HashMap<String, ArrayList<Int>>()
            for (i in words.indices) {
                val w = words[i]
                if (w.length < 2) continue
                val l = m.getOrPut("${w.first()}${w.last()}") { ArrayList() }
                if (l.size < 2500) l.add(i)
            }
            HashMap(m.mapValues { it.value.toIntArray() }).also { pairs = it }
        }
    }

    private fun length(p: List<Offset>): Float { var s = 0f; for (i in 1 until p.size) s += (p[i] - p[i - 1]).getDistance(); return s }

    private fun resample(p: List<Offset>, n: Int): List<Offset> {
        val total = length(p)
        if (p.size < 2 || total <= 0.0001f) return List(n) { p.first() }
        val step = total / (n - 1)
        val out = ArrayList<Offset>(n)
        out.add(p.first())
        var acc = 0f
        var prev = p.first()
        var i = 1
        while (i < p.size && out.size < n) {
            val cur = p[i]
            val d = (cur - prev).getDistance()
            if (acc + d >= step && d > 0f) {
                val t = (step - acc) / d
                val q = prev + (cur - prev) * t
                out.add(q)
                prev = q
                acc = 0f
            } else { acc += d; prev = cur; i++ }
        }
        while (out.size < n) out.add(p.last())
        return out
    }

    /**
     * Kaydırarak yazma: parmağın çizdiği yolu, her kelimenin tuşlar üzerindeki ideal yoluyla karşılaştırır.
     * [centers] harf → tuş merkezi, [unit] tuş genişliği (piksel).
     */
    fun glide(path: List<Offset>, centers: Map<Char, Offset>, unit: Float): List<String> {
        if (!ready || path.size < 2 || unit <= 0f) return emptyList()
        val n = 40
        val g = resample(path.map { it / unit }, n)
        val c = centers.mapValues { it.value / unit }
        fun near(p: Offset) = c.entries.map { it.key to (it.value - p).getDistance() }.sortedBy { it.second }.filter { it.second < 1.05f }.take(3).map { it.first }
        val starts = near(g.first()).ifEmpty { listOf(c.minByOrNull { (it.value - g.first()).getDistance() }!!.key) }
        val ends = near(g.last()).ifEmpty { listOf(c.minByOrNull { (it.value - g.last()).getDistance() }!!.key) }
        val gLen = length(g)
        val idx = pairIndex()
        val results = ArrayList<Pair<Int, Float>>()
        for (s in starts) for (e in ends) {
            val list = idx["$s$e"] ?: continue
            for (wi in list) {
                val w = words[wi]
                val pts = ArrayList<Offset>(w.length)
                var ok = true
                var last = ' '
                for (ch in w) {
                    if (ch == last) continue
                    val p = c[ch] ?: run { ok = false; null } ?: break
                    pts.add(p); last = ch
                }
                if (!ok || pts.isEmpty()) continue
                val ideal = if (pts.size == 1) listOf(pts[0], pts[0]) else pts
                val iLen = length(ideal)
                if (iLen > 0.5f && (gLen / iLen > 2.2f || gLen / iLen < 0.4f)) continue
                if (iLen <= 0.5f && gLen > 2.5f) continue
                val r = resample(ideal, n)
                var d = 0f
                for (k in 0 until n) d += (g[k] - r[k]).getDistance()
                d /= n
                if (d > 1.5f) continue
                // Her harf, sırasıyla yola yakın olmalı
                var miss = 0
                var from = 0
                for (p in ideal) {
                    var best = Float.MAX_VALUE; var at = from
                    for (k in from until n) { val dd = (g[k] - p).getDistance(); if (dd < best) { best = dd; at = k } }
                    if (best > 0.85f) miss++
                    from = at
                }
                results.add(wi to (d + 0.7f * miss - 0.11f * score[wi]))
            }
        }
        return results.sortedBy { it.second }.map { words[it.first] }.distinct().take(4)
    }

    @Suppress("unused")
    private fun dist(a: Offset, b: Offset) = hypot(a.x - b.x, a.y - b.y)
}
