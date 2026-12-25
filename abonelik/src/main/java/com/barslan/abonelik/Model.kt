package com.barslan.abonelik

import android.content.Context
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/** Periyot birimi: hafta, ay, yıl. */
enum class Cycle(val label: String) { HAFTA("Hafta"), AY("Ay"), YIL("Yıl") }

/** Abonelik ya da fatura. Faturalarda tutar dönemden döneme değişebilir. */
data class Sub(
    val id: Long,
    val name: String,
    val amount: Double,
    val currency: String = "TRY",
    val cycle: Cycle = Cycle.AY,
    val every: Int = 1,
    val start: Long,                 // ilk ödeme günü (epochDay)
    val category: String = "Diğer",
    val owner: String = "Ben",
    val note: String = "",
    val cancelUrl: String = "",
    val trialEnd: Long = 0L,          // ücretsiz deneme bitişi (epochDay), 0 = yok
    val endDate: Long = 0L,           // abonelik bitişi (epochDay), 0 = süresiz
    val active: Boolean = true,
    val bill: Boolean = false,        // true = fatura
    val color: Int = 0,
    val remindDays: Int = 2,
    val created: Long = LocalDate.now().toEpochDay(),
    /** Ödenen dönemler: vade günü (epochDay) -> ödenen tutar (TRY değil, aboneliğin para birimiyle). */
    val paid: Map<Long, Double> = emptyMap()
) {
    val startDate: LocalDate get() = LocalDate.ofEpochDay(start)

    /** Aralıktaki (dahil) vade günleri. */
    fun dues(from: LocalDate, to: LocalDate): List<LocalDate> {
        val out = ArrayList<LocalDate>()
        var i = 0L
        while (true) {
            val d = nth(i)
            if (d.isAfter(to)) break
            if (endDate != 0L && d.toEpochDay() > endDate) break
            if (!d.isBefore(from)) out.add(d)
            i++
            if (i > 5000) break
        }
        return out
    }

    private fun nth(i: Long): LocalDate {
        val s = startDate
        val n = i * every
        return when (cycle) {
            Cycle.HAFTA -> s.plusWeeks(n)
            Cycle.AY -> s.plusMonths(n)
            Cycle.YIL -> s.plusYears(n)
        }
    }

    fun nextDue(today: LocalDate = LocalDate.now()): LocalDate? =
        dues(today, today.plusYears(2L * every + 1)).firstOrNull()

    /** Vadesi gelmiş ama ödenmemiş dönemler (eklenmeden en çok 45 gün öncesine kadar). */
    fun overdue(today: LocalDate = LocalDate.now()): List<LocalDate> {
        if (!active) return emptyList()
        val from = LocalDate.ofEpochDay(maxOf(start, created - 45))
        return dues(from, today.minusDays(1)).filter { it.toEpochDay() !in paid }
    }

    fun isPaid(d: LocalDate) = d.toEpochDay() in paid

    /** Aylık karşılığı (aboneliğin kendi para biriminde). */
    val monthly: Double get() = when (cycle) {
        Cycle.HAFTA -> amount * 52.0 / 12.0 / every
        Cycle.AY -> amount / every
        Cycle.YIL -> amount / 12.0 / every
    }

    val cycleText: String get() = if (every == 1) when (cycle) {
        Cycle.HAFTA -> "Haftalık"; Cycle.AY -> "Aylık"; Cycle.YIL -> "Yıllık"
    } else "$every ${cycle.label.lowercase(Locale("tr"))}da bir"
}

data class Settings(
    val budget: Double = 0.0,
    val usd: Double = 42.0,
    val eur: Double = 49.0,
    val gbp: Double = 56.0,
    val hour: Int = 10,
    val members: List<String> = listOf("Ben"),
    val spendBudget: Double = 0.0
)

/** Tek seferlik harcama (market, yemek, akaryakıt…). */
data class Expense(
    val id: Long,
    val amount: Double,
    val currency: String = "TRY",
    val category: String = "Diğer",
    val note: String = "",
    val date: Long = LocalDate.now().toEpochDay(),
    val owner: String = "Ben"
) {
    val day: LocalDate get() = LocalDate.ofEpochDay(date)
}

val EXPENSE_CATS = listOf("Market", "Yemek", "Kafe", "Ulaşım", "Akaryakıt", "Giyim", "Sağlık", "Ev", "Elektronik", "Eğlence", "Hediye", "Eğitim", "Kişisel bakım", "Evcil hayvan", "Diğer")

fun expenseIcon(cat: String) = when (cat) {
    "Market" -> "🛒"; "Yemek" -> "🍽️"; "Kafe" -> "☕"; "Ulaşım" -> "🚌"; "Akaryakıt" -> "⛽"; "Giyim" -> "👕"
    "Sağlık" -> "💊"; "Ev" -> "🏠"; "Elektronik" -> "📱"; "Eğlence" -> "🎬"; "Hediye" -> "🎁"; "Eğitim" -> "📚"
    "Kişisel bakım" -> "💈"; "Evcil hayvan" -> "🐾"; else -> "💸"
}

val CATEGORIES = listOf("Video", "Müzik", "Oyun", "Yazılım", "Bulut", "Haber/Kitap", "Spor", "Alışveriş", "Telefon/İnternet", "Fatura", "Eğitim", "Diğer")
val BILL_TYPES = listOf("Elektrik", "Su", "Doğalgaz", "İnternet", "Cep telefonu", "Ev telefonu", "Aidat", "Kira", "Kredi kartı", "Kredi", "Sigorta")

/** Fatura türüne göre Türkiye'deki şirketler (Hızlı seç'te logolarıyla gösterilir). */
val BILL_COMPANIES: Map<String, List<String>> = mapOf(
    "Elektrik" to listOf("Enerjisa Başkent", "Enerjisa İstanbul Anadolu (AYEDAŞ)", "Enerjisa Toroslar", "CK Boğaziçi", "CK Akdeniz", "CK Çamlıbel",
        "Uludağ Elektrik", "Aydem Elektrik", "Gediz Elektrik", "Meram Elektrik", "Dicle Elektrik", "Vangölü Elektrik", "Fırat Elektrik",
        "Sakarya Elektrik (SEDAŞ)", "Osmangazi Elektrik (OEDAŞ)", "Trakya Elektrik", "Yeşilırmak Elektrik", "Çoruh Elektrik", "Kayseri Elektrik",
        "Akedaş", "Aras Elektrik", "Göksu Elektrik", "Limak Uludağ"),
    "Su" to listOf("İSKİ", "ASKİ", "İZSU", "BUSKİ", "ASAT", "ESKİ", "KOSKİ", "MASKİ", "MESKİ", "SASKİ", "KASKİ", "GASKİ", "DİSKİ", "TİSKİ",
        "İSU (Kocaeli)", "ASKİ Adana", "DESKİ", "HATSU", "MUSKİ", "TESKİ", "SUSKİ", "Belediye Su İşleri"),
    "Doğalgaz" to listOf("İGDAŞ", "Başkentgaz", "İzmirgaz", "Bursagaz", "Enerya", "Aksa Doğalgaz", "Kayserigaz", "Esgaz (Eskişehir)",
        "Gazdaş", "Palen", "Agdaş", "Sürmeli", "Kargaz", "Trakya Gaz", "Torosgaz", "Akmercan", "Naturelgaz"),
    "İnternet" to listOf("Türk Telekom (TTNET)", "Turkcell Superonline", "TurkNet", "Vodafone Net", "Türksat Kablonet", "Millenicom", "D-Smart Net", "Kablonet"),
    "Cep telefonu" to listOf("Turkcell", "Vodafone", "Türk Telekom", "Pttcell", "Bimcell", "Teknosacell"),
    "Ev telefonu" to listOf("Türk Telekom", "Turkcell Superonline", "Vodafone", "TurkNet"),
    "Kredi kartı" to listOf("Ziraat Bankası", "İş Bankası", "Garanti BBVA", "Akbank", "Yapı Kredi", "Halkbank", "VakıfBank", "QNB", "DenizBank",
        "Enpara", "TEB", "ING", "Kuveyt Türk", "Albaraka", "Şekerbank", "Fibabanka", "Papara"),
    "Kredi" to listOf("Ziraat Bankası", "İş Bankası", "Garanti BBVA", "Akbank", "Yapı Kredi", "Halkbank", "VakıfBank", "QNB", "DenizBank",
        "Enpara", "TEB", "ING", "Kuveyt Türk", "Albaraka", "Şekerbank"),
    "Sigorta" to listOf("Allianz", "Axa Sigorta", "Anadolu Sigorta", "Sompo Sigorta", "HDI Sigorta", "Mapfre", "Türkiye Sigorta", "Aksigorta",
        "Ray Sigorta", "Quick Sigorta", "Neova", "Groupama", "Zurich", "Doğa Sigorta", "Bupa Acıbadem")
)
val CURRENCIES = listOf("TRY", "USD", "EUR", "GBP")

/** Hızlı ekleme için hazır hizmetler (yalnızca ad ve kategori; tutarı kullanıcı girer). */
val PRESETS = listOf(
    "Netflix" to "Video", "YouTube Premium" to "Video", "Disney+" to "Video", "Amazon Prime" to "Video",
    "HBO Max" to "Video", "TOD" to "Spor", "Exxen" to "Video", "Gain" to "Video", "TV+" to "Video", "Tabii" to "Video",
    "Spotify" to "Müzik", "Apple Music" to "Müzik", "YouTube Music" to "Müzik", "Fizy" to "Müzik", "Deezer" to "Müzik",
    "Google One" to "Bulut", "iCloud+" to "Bulut", "Microsoft 365" to "Yazılım", "ChatGPT Plus" to "Yazılım", "Claude Pro" to "Yazılım",
    "Xbox Game Pass" to "Oyun", "PlayStation Plus" to "Oyun", "Storytel" to "Haber/Kitap", "Duolingo" to "Eğitim",
    "Trendyol Plus" to "Alışveriş", "Hepsiburada Premium" to "Alışveriş", "Getir/Yemeksepeti" to "Alışveriş"
)

val trFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("tr"))
val trShort: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale("tr"))

fun money(v: Double, cur: String = "TRY"): String {
    val sym = when (cur) { "TRY" -> "₺"; "USD" -> "$"; "EUR" -> "€"; "GBP" -> "£"; else -> cur }
    val s = String.format(Locale("tr"), "%,.2f", v)
    return if (cur == "TRY") "$s $sym" else "$sym$s"
}

fun Settings.toTry(v: Double, cur: String) = when (cur) {
    "USD" -> v * usd; "EUR" -> v * eur; "GBP" -> v * gbp; else -> v
}

/** Veriler uygulamanın kendi klasöründe JSON olarak saklanır; internet gerekmez. */
object Store {
    private fun f(c: Context, n: String) = File(c.filesDir, n)

    @Synchronized
    fun subs(c: Context): List<Sub> = runCatching {
        val a = JSONArray(f(c, "subs.json").readText())
        (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    @Synchronized
    fun saveSubs(c: Context, list: List<Sub>) {
        write(c, "subs.json", JSONArray(list.map { toJson(it) }).toString())
        Widget.refresh(c)
    }

    @Synchronized
    fun settings(c: Context): Settings = runCatching {
        val o = JSONObject(f(c, "settings.json").readText())
        Settings(
            o.optDouble("budget", 0.0), o.optDouble("usd", 42.0), o.optDouble("eur", 49.0), o.optDouble("gbp", 56.0),
            o.optInt("hour", 10),
            o.optJSONArray("members")?.let { m -> (0 until m.length()).map { m.getString(it) } }?.ifEmpty { null } ?: listOf("Ben"),
            o.optDouble("spendBudget", 0.0)
        )
    }.getOrDefault(Settings())

    @Synchronized
    fun saveSettings(c: Context, s: Settings) {
        write(c, "settings.json", JSONObject().put("budget", s.budget).put("usd", s.usd).put("eur", s.eur).put("gbp", s.gbp)
            .put("hour", s.hour).put("members", JSONArray(s.members)).put("spendBudget", s.spendBudget).toString())
        Widget.refresh(c)
    }

    @Synchronized
    fun expenses(c: Context): List<Expense> = runCatching {
        val a = JSONArray(f(c, "expenses.json").readText())
        (0 until a.length()).map { expFromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    @Synchronized
    fun saveExpenses(c: Context, list: List<Expense>) {
        write(c, "expenses.json", JSONArray(list.map { expToJson(it) }).toString())
    }

    private fun expToJson(e: Expense) = JSONObject().put("id", e.id).put("amount", e.amount).put("currency", e.currency)
        .put("category", e.category).put("note", e.note).put("date", e.date).put("owner", e.owner)

    private fun expFromJson(o: JSONObject) = Expense(
        o.getLong("id"), o.optDouble("amount", 0.0), o.optString("currency", "TRY"), o.optString("category", "Diğer"),
        o.optString("note"), o.optLong("date", LocalDate.now().toEpochDay()), o.optString("owner", "Ben")
    )

    fun markPaid(c: Context, id: Long, due: Long, amount: Double? = null) {
        saveSubs(c, subs(c).map { if (it.id == id) it.copy(paid = it.paid + (due to (amount ?: it.amount))) else it })
    }

    fun unmarkPaid(c: Context, id: Long, due: Long) {
        saveSubs(c, subs(c).map { if (it.id == id) it.copy(paid = it.paid - due) else it })
    }

    /** Tüm veriyi tek JSON metni olarak dışa aktarır (yedek). */
    fun exportAll(c: Context): String = JSONObject()
        .put("subs", JSONArray(subs(c).map { toJson(it) }))
        .put("expenses", JSONArray(expenses(c).map { expToJson(it) }))
        .put("cards", CardStore.export(c))
        .put("settings", runCatching { JSONObject(f(c, "settings.json").readText()) }.getOrDefault(JSONObject()))
        .toString(2)

    fun importAll(c: Context, text: String): Boolean = runCatching {
        val o = JSONObject(text)
        val a = o.getJSONArray("subs")
        val list = (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
        saveSubs(c, list)
        o.optJSONArray("expenses")?.let { e -> saveExpenses(c, (0 until e.length()).map { expFromJson(e.getJSONObject(it)) }) }
        o.optJSONArray("cards")?.let { CardStore.import(c, it) }
        o.optJSONObject("settings")?.let { write(c, "settings.json", it.toString()) }
        true
    }.getOrDefault(false)

    private fun write(c: Context, n: String, text: String) {
        val tmp = f(c, "$n.tmp")
        tmp.writeText(text)
        tmp.renameTo(f(c, n))
    }

    private fun toJson(s: Sub) = JSONObject().put("id", s.id).put("name", s.name).put("amount", s.amount)
        .put("currency", s.currency).put("cycle", s.cycle.name).put("every", s.every).put("start", s.start)
        .put("category", s.category).put("owner", s.owner).put("note", s.note).put("cancelUrl", s.cancelUrl)
        .put("trialEnd", s.trialEnd).put("endDate", s.endDate).put("active", s.active).put("bill", s.bill)
        .put("color", s.color).put("remindDays", s.remindDays).put("created", s.created)
        .put("paid", JSONObject().apply { s.paid.forEach { (k, v) -> put(k.toString(), v) } })

    private fun fromJson(o: JSONObject): Sub {
        val p = o.optJSONObject("paid")
        val paid = HashMap<Long, Double>()
        p?.keys()?.forEach { k -> k.toLongOrNull()?.let { paid[it] = p.optDouble(k, 0.0) } }
        return Sub(
            o.getLong("id"), o.optString("name"), o.optDouble("amount", 0.0), o.optString("currency", "TRY"),
            runCatching { Cycle.valueOf(o.optString("cycle", "AY")) }.getOrDefault(Cycle.AY),
            o.optInt("every", 1).coerceAtLeast(1), o.getLong("start"), o.optString("category", "Diğer"),
            o.optString("owner", "Ben"), o.optString("note"), o.optString("cancelUrl"), o.optLong("trialEnd", 0L),
            o.optLong("endDate", 0L), o.optBoolean("active", true), o.optBoolean("bill", false), o.optInt("color", 0),
            o.optInt("remindDays", 2), o.optLong("created", LocalDate.now().toEpochDay()), paid
        )
    }
}
