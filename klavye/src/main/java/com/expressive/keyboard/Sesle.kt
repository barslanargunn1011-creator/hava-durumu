package com.expressive.keyboard

import android.content.Context
import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** Sesle yazma: basılı tut-konuş, metni temizleme, sesli komutlar, istatistik. Ses kaydı saklanmaz. */
object Sesle {
    data class Ayar(
        val gorunum: String = "INCI",
        /** Mikrofona dokununca susunca durmaz; ✓ ile biter. */
        val surekli: Boolean = true,
        val temizle: Boolean = true,
        val noktalama: Boolean = true,
        val gonder: Boolean = false,
        val ifadeler: String = "mesajı gönder, hemen gönder",
        val islemler: Boolean = true,
        val hedef: String = "en",
        /** Boş değilse her dikte bu dile çevrilir. */
        val cevir: String = "",
        val gecmis: Boolean = true,
        val duzeltmeler: Map<String, String> = emptyMap(),
        val istemler: List<Pair<String, String>> = emptyList(),
        val stil: String = "",
        val stilMesaj: String = "",
        val stilEposta: String = ""
    )

    private const val AYAR = "sesle"
    private var _ayar by mutableStateOf<Ayar?>(null)

    fun ayar(context: Context): Ayar = _ayar ?: oku(context).also { _ayar = it }

    /** Yedek geri yüklenince yeniden okunsun. */
    fun yenile() { _ayar = null }

    private fun oku(context: Context): Ayar = runCatching {
        val o = JSONObject(KeyboardPrefs.prefs(context).getString(AYAR, null) ?: return Ayar())
        val v = Ayar()
        val d = LinkedHashMap<String, String>()
        o.optJSONObject("duzeltmeler")?.let { j -> for (k in j.keys()) d[k] = j.getString(k) }
        val i = o.optJSONArray("istemler")?.let { a -> List(a.length()) { n -> a.getJSONArray(n).let { it.getString(0) to it.getString(1) } } }.orEmpty()
        Ayar(
            o.optString("gorunum", v.gorunum), o.optBoolean("surekli", v.surekli), o.optBoolean("temizle", v.temizle),
            o.optBoolean("noktalama", v.noktalama), o.optBoolean("gonder", v.gonder), o.optString("ifadeler", v.ifadeler),
            o.optBoolean("islemler", v.islemler), o.optString("hedef", v.hedef), o.optString("cevir", v.cevir),
            o.optBoolean("gecmis", v.gecmis), d, i, o.optString("stil"), o.optString("stilMesaj"), o.optString("stilEposta")
        )
    }.getOrDefault(Ayar())

    fun yaz(context: Context, a: Ayar) {
        _ayar = a
        val o = JSONObject().put("gorunum", a.gorunum).put("surekli", a.surekli).put("temizle", a.temizle)
            .put("noktalama", a.noktalama).put("gonder", a.gonder).put("ifadeler", a.ifadeler).put("islemler", a.islemler)
            .put("hedef", a.hedef).put("cevir", a.cevir).put("gecmis", a.gecmis)
            .put("duzeltmeler", JSONObject().apply { a.duzeltmeler.forEach { (k, v) -> put(k, v) } })
            .put("istemler", JSONArray().apply { a.istemler.forEach { put(JSONArray().put(it.first).put(it.second)) } })
            .put("stil", a.stil).put("stilMesaj", a.stilMesaj).put("stilEposta", a.stilEposta)
        KeyboardPrefs.edit(context) { putString(AYAR, o.toString()) }
    }

    // ---- klavyedeki anlık durum

    /** Boşluk basılı tutuluyor. */
    var tutuyor by mutableStateOf(false)
    /** Parmağın geldiği yer: "", IPTAL, DURAKLAT. */
    var bolge by mutableStateOf("")
    /** Konuşurken tuşlar gizli. */
    var kucuk by mutableStateOf(false)

    /** Son dikte ve üstünde yapılan işlem; ilk tuşta kapanır. */
    data class Sonuc(val ham: String, val simdiki: String, val secili: String = "ORIJINAL", val mesgul: Boolean = false)
    var sonuc by mutableStateOf<Sonuc?>(null)

    // ---- metin

    class Hazir(val metin: String, val gonder: Boolean)

    private const val SOL = "(?<![\\p{L}\\p{N}])"
    private const val SAG = "(?![\\p{L}\\p{N}])"
    private val DOLGU = Regex("$SOL(?:ı{2,}|e{2,}|a{3,}|m{3,}|h[ıi]?m+|ı+h+|e+h+)$SAG\\s*,?", RegexOption.IGNORE_CASE)
    private val SORU = Regex("$SOL" + "m[ıiuü](?:y[ıiuü]m|s[ıiuü]n(?:[ıiuü]z)?|y[ıiuü]z|d[ıiuü]r|yd[ıiuü]\\p{L}*|ym[ıiuü]ş\\p{L}*)?$")
    private val ISARET = listOf(
        "soru işareti" to "?", "ünlem işareti" to "!", "üç nokta" to "…", "iki nokta üst üste" to ":", "noktalı virgül" to ";", "virgül" to ","
    ).map { (k, v) -> Regex("\\s*$SOL$k$SAG", RegexOption.IGNORE_CASE) to v }
    private val SON_NOKTA = Regex("\\s+nokta$", RegexOption.IGNORE_CASE)
    private val YENI_PARAGRAF = Regex("\\s*$SOL(?:yeni|new) (?:paragraf|paragraph)$SAG\\s*", RegexOption.IGNORE_CASE)
    private val YENI_SATIR = Regex("\\s*$SOL(?:yeni satır|alt satır|new line)$SAG\\s*", RegexOption.IGNORE_CASE)

    private fun ifadeRegex(s: String) = s.trim().split(Regex("\\s+")).joinToString("\\s+") { Regex.escape(it) }

    /** Tanınan sözü yazıya hazırlar: gönder komutu, kısayol, düzeltme, dolgu sesleri, sesli noktalama. */
    fun hazirla(ham: String, a: Ayar, kisayollar: Map<String, String>, turkce: Boolean): Hazir {
        var t = ham.trim()
        var gonder = false
        if (a.gonder) for (i in a.ifadeler.split(',').map { it.trim() }.filter { it.isNotEmpty() }.sortedByDescending { it.length }) {
            val m = Regex("(?:^|[\\s,.])\\s*${ifadeRegex(i)}[.!]?$", RegexOption.IGNORE_CASE).find(t) ?: continue
            t = t.substring(0, m.range.first).trimEnd(' ', ',')
            gonder = true
            break
        }
        // "ev adresim" sözü "evadresim" kısayolunu açar
        val anahtar = t.trimEnd('.', '!', '?').replace('I', 'ı').replace('İ', 'i').lowercase().filterNot { it.isWhitespace() }
        kisayollar[anahtar]?.takeIf { '{' !in it }?.let { return Hazir(it, gonder) }
        if (a.temizle) {
            if (turkce) t = DOLGU.replace(t, " ")
            t = t.replace(Regex("[ \\t]+"), " ").replace(Regex(" ([,.!?;:])"), "$1").trim().trimStart(',', ' ')
        }
        for ((k, v) in a.duzeltmeler) if (k.isNotBlank())
            t = Regex("$SOL${ifadeRegex(k)}$SAG", RegexOption.IGNORE_CASE).replace(t) { v }
        if (a.noktalama) {
            t = YENI_PARAGRAF.replace(t, "\n\n")
            t = YENI_SATIR.replace(t, "\n")
            for ((r, v) in ISARET) t = r.replace(t) { v }
            t = SON_NOKTA.replace(t, ".")
        }
        if (a.temizle && turkce && SORU.containsMatchIn(t.lowercase())) t += "?"
        // cümle başları büyük
        if (a.temizle || a.noktalama) {
            val b = StringBuilder(t)
            var bas = false
            for (n in b.indices) {
                val c = b[n]
                if (c.isLetterOrDigit()) { if (bas) b.setCharAt(n, if (turkce && c == 'i') 'İ' else c.uppercaseChar()); bas = false }
                else if (c == '\n' || (c in ".!?…" && (n + 1 >= b.length || b[n + 1].isWhitespace()))) bas = true
            }
            t = b.toString()
        }
        return Hazir(t.trim(' '), gonder)
    }

    private val MESAJ = listOf("whatsapp", "telegram", "messag", "mesaj", "sms", "orca", "signal", "discord", "viber", "bip", "instagram", "snapchat", "slack")
    private val EPOSTA = listOf("mail", "android.gm", "outlook", "email")

    /** Bu uygulamada yapay zekâya verilecek yazım tarzı. */
    fun stil(a: Ayar, info: EditorInfo?): String {
        val p = info?.packageName.orEmpty().lowercase()
        val tur = (info?.inputType ?: 0) and InputType.TYPE_MASK_VARIATION
        val ozel = when {
            EPOSTA.any { it in p } || tur == InputType.TYPE_TEXT_VARIATION_EMAIL_SUBJECT -> a.stilEposta
            MESAJ.any { it in p } || tur == InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE -> a.stilMesaj
            else -> ""
        }
        return ozel.ifBlank { a.stil }
    }

    // ---- istatistik ve geçmiş: yalnızca telefonda, yedeğe girmez

    class Sayac(val kelime: Int, val oturum: Int, val saniye: Int) {
        val hiz get() = if (saniye < 5) 0 else (kelime * 60f / saniye).toInt()
        /** Dakikada 40 kelime yazmaya göre kazanılan dakika. */
        val kazanc get() = (kelime / 40f - saniye / 60f).coerceAtLeast(0f)
    }

    private fun p(context: Context) = context.getSharedPreferences("sesle_kayit", Context.MODE_PRIVATE)

    fun sayac(context: Context) = p(context).let { Sayac(it.getInt("kelime", 0), it.getInt("oturum", 0), it.getInt("saniye", 0)) }

    fun gecmis(context: Context): List<String> = runCatching {
        JSONArray(p(context).getString("gecmis", "[]")).let { a -> List(a.length()) { a.getString(it) } }
    }.getOrDefault(emptyList())

    fun kaydet(context: Context, metin: String, saniye: Int, gizli: Boolean) {
        val s = sayac(context)
        val e = p(context).edit()
            .putInt("kelime", s.kelime + metin.split(Regex("\\s+")).count { it.isNotBlank() })
            .putInt("oturum", s.oturum + 1).putInt("saniye", s.saniye + saniye.coerceIn(0, 3600))
        if (!gizli && ayar(context).gecmis) e.putString("gecmis", JSONArray((listOf(metin.trim()) + gecmis(context)).distinct().take(50)).toString())
        e.apply()
    }

    fun sil(context: Context) = p(context).edit().clear().apply()
}
