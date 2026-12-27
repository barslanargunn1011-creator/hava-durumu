package com.barslan.iptv

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File
import org.json.JSONObject

fun Oge.json(): JSONObject = JSONObject().put("a", anahtar).put("k", kaynak).put("t", tur).put("ad", ad).put("l", logo).put("g", grup).put("u", url).put("e", epg).put("n", no)
    .put("us", ust).put("s", sezon).put("b", bolum).put("ar", arsiv).put("at", arsivTur).put("ak", arsivKalip).put("x", xid).put("uz", uzanti).put("p", puan).put("y", yil).put("ua", ua).put("r", referer)
fun ogeden(j: JSONObject) = Oge(j.optString("a"), j.optString("k"), j.optInt("t"), j.optString("ad"), j.optString("l"), j.optString("g"), j.optString("u"), j.optString("e"), j.optInt("n"),
    j.optString("us"), j.optInt("s"), j.optInt("b"), j.optInt("ar"), j.optString("at"), j.optString("ak"), j.optString("x"), j.optString("uz"), j.optString("p"), j.optString("y"), j.optString("ua"), j.optString("r"))

/** Kanallar, filmler ve yayın akışı. Yeniden indirilebildiği için yedeğe girmeyen ayrı klasörde durur. */
class Katalog(c: Context) : SQLiteOpenHelper(c, File(c.getDir("katalog", Context.MODE_PRIVATE), "katalog.db").path, null, 1) {
    init { setWriteAheadLoggingEnabled(true) }
    override fun onCreate(d: SQLiteDatabase) {
        d.execSQL("CREATE TABLE oge(anahtar TEXT PRIMARY KEY, kaynak TEXT, tur INTEGER, ad TEXT, ara TEXT, logo TEXT, grup TEXT, url TEXT, epg TEXT, no INTEGER, ust TEXT, sezon INTEGER, bolum INTEGER, arsiv INTEGER, arsivTur TEXT, arsivKalip TEXT, xid TEXT, uzanti TEXT, puan TEXT, yil TEXT, ua TEXT, referer TEXT, eklendi INTEGER, yetiskin INTEGER, sira INTEGER)")
        d.execSQL("CREATE INDEX i1 ON oge(tur, grup, sira)"); d.execSQL("CREATE INDEX i2 ON oge(ust, sezon, bolum)"); d.execSQL("CREATE INDEX i3 ON oge(tur, sira)"); d.execSQL("CREATE INDEX i4 ON oge(kaynak, tur)")
        d.execSQL("CREATE TABLE prog(kaynak TEXT, kanal TEXT, bas INTEGER, bit INTEGER, ad TEXT, acik TEXT, ara TEXT)"); d.execSQL("CREATE INDEX p1 ON prog(kanal, bas)"); d.execSQL("CREATE INDEX p2 ON prog(kaynak)")
    }
    override fun onUpgrade(d: SQLiteDatabase, a: Int, b: Int) {}

    /** Bir kaynağın bütün içeriğini tek işlemde yeniler; hata olursa eskisi kalır. */
    fun yenile(kaynak: String, doldur: ((Oge) -> Unit) -> Unit): Int {
        val d = writableDatabase; var n = 0
        d.beginTransactionNonExclusive()
        try {
            d.delete("oge", "kaynak=?", arrayOf(kaynak))
            val st = d.compileStatement("INSERT OR REPLACE INTO oge VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)")
            val yet = HashMap<String, Boolean>()
            doldur { o ->
                n++
                val s = arrayOf(o.anahtar, o.kaynak, null, o.ad, Metin.ara(o.ad), o.logo, o.grup, o.url, o.epg)
                s.forEachIndexed { i, v -> if (v != null) st.bindString(i + 1, v) }
                st.bindLong(3, o.tur.toLong()); st.bindLong(10, o.no.toLong()); st.bindString(11, o.ust); st.bindLong(12, o.sezon.toLong()); st.bindLong(13, o.bolum.toLong()); st.bindLong(14, o.arsiv.toLong())
                st.bindString(15, o.arsivTur); st.bindString(16, o.arsivKalip); st.bindString(17, o.xid); st.bindString(18, o.uzanti); st.bindString(19, o.puan); st.bindString(20, o.yil); st.bindString(21, o.ua); st.bindString(22, o.referer)
                st.bindLong(23, o.eklendi); st.bindLong(24, if (yet.getOrPut(o.grup) { Metin.yetiskin(o.grup) }) 1 else 0); st.bindLong(25, n.toLong())
                st.executeInsert()
            }
            if (n == 0) throw IllegalStateException("Listede kanal bulunamadı")
            d.setTransactionSuccessful()
        } finally { d.endTransaction() }
        return n
    }
    fun bolumEkle(l: List<Oge>) { val d = writableDatabase; d.beginTransactionNonExclusive(); try { l.forEachIndexed { i, o -> d.insertWithOnConflict("oge", null, degerler(o, i), SQLiteDatabase.CONFLICT_REPLACE) }; d.setTransactionSuccessful() } finally { d.endTransaction() } }
    private fun degerler(o: Oge, i: Int) = ContentValues().apply {
        put("anahtar", o.anahtar); put("kaynak", o.kaynak); put("tur", o.tur); put("ad", o.ad); put("ara", Metin.ara(o.ad)); put("logo", o.logo); put("grup", o.grup); put("url", o.url); put("epg", o.epg); put("no", o.no); put("ust", o.ust)
        put("sezon", o.sezon); put("bolum", o.bolum); put("arsiv", o.arsiv); put("arsivTur", o.arsivTur); put("arsivKalip", o.arsivKalip); put("xid", o.xid); put("uzanti", o.uzanti); put("puan", o.puan); put("yil", o.yil); put("ua", o.ua); put("referer", o.referer)
        put("eklendi", o.eklendi); put("yetiskin", 0); put("sira", i)
    }
    fun sil(kaynak: String) { writableDatabase.delete("oge", "kaynak=?", arrayOf(kaynak)); writableDatabase.delete("prog", "kaynak=?", arrayOf(kaynak)) }

    private fun Cursor.oge() = Oge(getString(0), getString(1), getInt(2), getString(3), getString(5), getString(6), getString(7), getString(8), getInt(9), getString(10), getInt(11), getInt(12), getInt(13), getString(14), getString(15),
        getString(16), getString(17), getString(18), getString(19), getString(20), getString(21), getLong(22))
    private fun liste(sql: String, a: Array<String> = emptyArray()): List<Oge> = readableDatabase.rawQuery(sql, a).use { c -> ArrayList<Oge>(c.count).apply { while (c.moveToNext()) add(c.oge()) } }

    /** Açık kaynaklar, gizli/kilitli gruplar ve yetişkin süzgeci. */
    private fun suzgec(): String {
        val m = Merkez
        val k = m.kaynaklar.filter { it.acik }.joinToString(",") { DatabaseUtils.sqlEscapeString(it.id) }
        val b = StringBuilder("kaynak IN ($k)")
        if (m.yetiskinGizle && !m.kilitAcik) b.append(" AND yetiskin=0")
        if (m.cocuk) b.append(" AND (" + listOf("çocuk", "cocuk", "Çocuk", "ÇOCUK", "COCUK", "kids", "çizgi", "Çizgi", "ÇİZGİ", "cizgi", "animasyon", "cartoon", "bebek").joinToString(" OR ") { "grup LIKE '%$it%'" } + ")")
        if (m.olu.isNotEmpty()) b.append(" AND anahtar NOT IN (" + m.olu.joinToString(",") { DatabaseUtils.sqlEscapeString(it) } + ")")
        val g = m.gizliGruplar(); if (g.isNotEmpty()) b.append(" AND (tur||'|'||grup) NOT IN (" + g.joinToString(",") { DatabaseUtils.sqlEscapeString(it) } + ")")
        return b.toString()
    }
    /** Grup adı ve içindeki sayı, listedeki sırayla. */
    fun gruplar(tur: Int): List<Pair<String, Int>> = readableDatabase.rawQuery("SELECT grup, COUNT(*), MIN(sira) s FROM oge WHERE tur=$tur AND ${suzgec()} GROUP BY grup ORDER BY s", null).use { c -> ArrayList<Pair<String, Int>>().apply { while (c.moveToNext()) add(c.getString(0) to c.getInt(1)) } }
    fun tumGruplar(tur: Int): List<String> = readableDatabase.rawQuery("SELECT grup, MIN(sira) s FROM oge WHERE tur=$tur GROUP BY grup ORDER BY s", null).use { c -> ArrayList<String>().apply { while (c.moveToNext()) add(c.getString(0)) } }
    fun getir(tur: Int, grup: String?, sirala: Int = 0, bas: Int = 0, adet: Int = 400): List<Oge> {
        val s = when (sirala) { 1 -> "ara"; 2 -> "eklendi DESC, sira"; 3 -> "CAST(puan AS REAL) DESC, sira"; else -> "sira" }
        return if (grup == null) liste("SELECT * FROM oge WHERE tur=$tur AND ${suzgec()} ORDER BY $s LIMIT $adet OFFSET $bas") else liste("SELECT * FROM oge WHERE tur=$tur AND grup=? AND ${suzgec()} ORDER BY $s LIMIT $adet OFFSET $bas", arrayOf(grup))
    }
    fun bul(anahtar: String) = liste("SELECT * FROM oge WHERE anahtar=?", arrayOf(anahtar)).firstOrNull()
    fun bolumler(dizi: String) = liste("SELECT * FROM oge WHERE ust=? ORDER BY sezon, bolum, sira", arrayOf(dizi))
    fun ara(q: String, tur: Int, adet: Int = 60): List<Oge> {
        val p = Metin.ara(q).split(' ').filter { it.isNotEmpty() }; if (p.isEmpty()) return emptyList()
        return liste("SELECT * FROM oge WHERE tur=$tur AND ${suzgec()} AND " + p.joinToString(" AND ") { "ara LIKE ?" } + " ORDER BY (CASE WHEN ara LIKE ? THEN 0 ELSE 1 END), length(ara) LIMIT $adet", (p.map { "%$it%" } + "${p[0]}%").toTypedArray())
    }
    fun tamAd(ad: String, tur: Int): Oge? { val a = Metin.ara(ad); return if (a.length < 2) null else liste("SELECT * FROM oge WHERE tur=$tur AND ara LIKE ? AND ${suzgec()} LIMIT 30", arrayOf("%$a%")).firstOrNull { Metin.ara(Metin.temizAd(it.ad).replace(Regex("[(\\[].*?[)\\]]"), "")) == a } }
    fun benzer(o: Oge): List<Oge> = liste("SELECT * FROM oge WHERE tur=${o.tur} AND grup=? AND anahtar<>? AND ${suzgec()} ORDER BY random() LIMIT 20", arrayOf(o.grup, o.anahtar))
    fun numara(no: Int) = liste("SELECT * FROM oge WHERE tur=$CANLI AND no=$no AND ${suzgec()} LIMIT 1").firstOrNull()
    fun sayi(kaynak: String): IntArray = IntArray(4).also { a -> readableDatabase.rawQuery("SELECT tur, COUNT(*) FROM oge WHERE kaynak=? GROUP BY tur", arrayOf(kaynak)).use { c -> while (c.moveToNext()) a[c.getInt(0)] = c.getInt(1) } }

    // ---- yayın akışı ----
    /** Yayın akışındaki kanal kimliklerini listemizdeki kanallarla eşler; kimliği olmayanları adından bulur. */
    fun epgYaz(kaynak: String, oku: (kanal: (String, List<String>) -> Unit, prog: (Program) -> Unit) -> Unit): Int {
        val d = writableDatabase; var n = 0
        val kimlik = HashSet<String>(); val izden = HashMap<String, ArrayList<String>>()
        d.rawQuery("SELECT anahtar, epg, ad FROM oge WHERE tur=$CANLI", null).use { c -> while (c.moveToNext()) { val e = c.getString(1); if (e.isNotEmpty()) kimlik.add(e); izden.getOrPut(Metin.kanalIzi(c.getString(2))) { ArrayList() }.add(c.getString(0)) } }
        val ek = HashMap<String, List<String>>(); val simdi = System.currentTimeMillis(); val alt = simdi - 7 * 86_400_000L; val ust = simdi + 7 * 86_400_000L
        d.beginTransactionNonExclusive()
        try {
            d.delete("prog", "kaynak=?", arrayOf(kaynak))
            val st = d.compileStatement("INSERT INTO prog VALUES(?,?,?,?,?,?,?)")
            oku({ id, adlar -> if (id !in kimlik) { val e = adlar.flatMap { izden[Metin.kanalIzi(it)].orEmpty() }.distinct(); if (e.isNotEmpty()) { ek[id] = e; kimlik.add(id) } } }) { p ->
                if (p.kanal in kimlik && p.bit > alt && p.bas < ust) {
                    st.bindString(1, kaynak); st.bindString(2, p.kanal); st.bindLong(3, p.bas); st.bindLong(4, p.bit); st.bindString(5, p.ad); st.bindString(6, p.acik.take(600)); st.bindString(7, Metin.ara(p.ad)); st.executeInsert(); n++
                }
            }
            // Kimliği akışta hiç geçmeyen kanala, adı tutan kimlik verilir
            for ((id, l) in ek) for (a in l) d.execSQL("UPDATE oge SET epg=? WHERE anahtar=? AND epg NOT IN (SELECT DISTINCT kanal FROM prog)", arrayOf(id, a))
            d.setTransactionSuccessful()
        } finally { d.endTransaction() }
        return n
    }
    fun progEkle(kaynak: String, kanal: String, l: List<Program>) { if (l.isEmpty()) return; val d = writableDatabase; d.beginTransactionNonExclusive(); try {
        d.delete("prog", "kanal=? AND bas>=? AND bas<=?", arrayOf(kanal, "${l.minOf { it.bas }}", "${l.maxOf { it.bas }}"))
        l.forEach { p -> d.insert("prog", null, ContentValues().apply { put("kaynak", kaynak); put("kanal", kanal); put("bas", p.bas); put("bit", p.bit); put("ad", p.ad); put("acik", p.acik); put("ara", Metin.ara(p.ad)) }) }
        d.setTransactionSuccessful() } finally { d.endTransaction() } }
    private fun progListe(sql: String, a: Array<String>) = readableDatabase.rawQuery(sql, a).use { c -> ArrayList<Program>().apply { while (c.moveToNext()) add(Program(c.getString(0), c.getLong(1), c.getLong(2), c.getString(3), c.getString(4))) } }
    fun akis(kanal: String, bas: Long, bit: Long): List<Program> = if (kanal.isEmpty()) emptyList() else progListe("SELECT kanal,bas,bit,ad,acik FROM prog WHERE kanal=? AND bit>? AND bas<? ORDER BY bas", arrayOf(kanal, "$bas", "$bit")).distinctBy { it.bas }
    fun akislar(k: Collection<String>, bas: Long, bit: Long): Map<String, List<Program>> {
        val l = k.filter { it.isNotEmpty() }.distinct(); if (l.isEmpty()) return emptyMap()
        return l.chunked(300).flatMap { p -> progListe("SELECT kanal,bas,bit,ad,acik FROM prog WHERE kanal IN (" + p.joinToString(",") { DatabaseUtils.sqlEscapeString(it) } + ") AND bit>? AND bas<? ORDER BY bas", arrayOf("$bas", "$bit")) }.distinctBy { it.kanal to it.bas }.groupBy { it.kanal }
    }
    /** Yayın akışında arama: bugünden sonraki programlar ve kanalları. */
    fun progAra(q: String): List<Pair<Program, Oge>> {
        val t = Metin.ara(q); if (t.length < 2) return emptyList()
        return progListe("SELECT kanal,bas,bit,ad,acik FROM prog WHERE ara LIKE ? AND bit>? ORDER BY bas LIMIT 40", arrayOf("%$t%", "${System.currentTimeMillis()}")).distinctBy { it.kanal to it.bas }
            .mapNotNull { p -> liste("SELECT * FROM oge WHERE tur=$CANLI AND epg=? AND ${suzgec()} LIMIT 1", arrayOf(p.kanal)).firstOrNull()?.let { p to it } }
    }
    fun eskiAkisiSil() { writableDatabase.delete("prog", "bit<?", arrayOf("${System.currentTimeMillis() - 7 * 86_400_000L}")) }
}

/** Kaynaklar, favoriler, izleme geçmişi, hatırlatmalar ve ortak ayarlar: hepsi aynı biçimde, eşitlenebilir. */
class Kayitlar(c: Context) : SQLiteOpenHelper(c, "kayit.db", null, 1) {
    private val bellek = HashMap<String, Kayit>()
    override fun onCreate(d: SQLiteDatabase) { d.execSQL("CREATE TABLE kayit(k TEXT PRIMARY KEY, v TEXT, t INTEGER, s INTEGER)") }
    override fun onUpgrade(d: SQLiteDatabase, a: Int, b: Int) {}
    init { readableDatabase.rawQuery("SELECT k,v,t,s FROM kayit", null).use { c -> while (c.moveToNext()) bellek[c.getString(0)] = Kayit(c.getString(0), c.getString(1), c.getLong(2), c.getInt(3) == 1) } }

    @Synchronized fun oku(k: String): String? = bellek[k]?.takeIf { !it.s }?.v
    @Synchronized fun hepsi(on: String): List<Kayit> = bellek.values.filter { !it.s && it.k.startsWith(on) }
    /** Silinmiş olsa bile bu kayıt hiç oldu mu? */
    @Synchronized fun gorulduMu(k: String) = bellek.containsKey(k)
    @Synchronized fun yaz(k: String, v: String?) { val e = bellek[k]; if (v == null && (e == null || e.s)) return; if (e != null && !e.s && e.v == v) return; koy(Kayit(k, v.orEmpty(), maxOf(System.currentTimeMillis(), (e?.t ?: 0) + 1), v == null)) }
    private fun koy(x: Kayit) { bellek[x.k] = x; writableDatabase.insertWithOnConflict("kayit", null, ContentValues().apply { put("k", x.k); put("v", x.v); put("t", x.t); put("s", if (x.s) 1 else 0) }, SQLiteDatabase.CONFLICT_REPLACE) }
    /** Öteki cihazın kayıtlarını katar; değişen anahtarları döndürür. */
    @Synchronized fun birlestir(l: List<Kayit>): List<String> { val d = writableDatabase; val n = ArrayList<String>(); d.beginTransaction(); try { l.forEach { if (Birlestir.yeni(bellek[it.k], it)) { koy(it); n.add(it.k) } }; d.setTransactionSuccessful() } finally { d.endTransaction() }; return n }
    @Synchronized fun disari(): List<Kayit> = bellek.values.toList()
    /** Çok eski silinmişleri ve 200'den eski izleme kayıtlarını temizler. */
    @Synchronized fun budama() {
        bellek.values.filter { !it.s && "son:" in it.k.take(20) }.groupBy { it.k.substringBefore("son:") }.values.forEach { l -> l.sortedByDescending { it.t }.drop(200).forEach { yaz(it.k, null) } }
        val e = System.currentTimeMillis() - 90 * 86_400_000L; bellek.values.filter { it.s && it.t < e }.map { it.k }.forEach { bellek.remove(it); writableDatabase.delete("kayit", "k=?", arrayOf(it)) }
    }
}
