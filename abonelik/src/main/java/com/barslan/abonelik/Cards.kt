package com.barslan.abonelik

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.ui.graphics.Color
import java.io.File
import java.security.KeyStore
import java.time.LocalDate
import java.time.YearMonth
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

enum class CardKind(val label: String) { KREDI("Kredi kartı"), BANKA("Banka kartı"), DIJITAL("Dijital / ön ödemeli") }

/**
 * Kayıtlı kart. Tam numara [secret] içinde, telefonun Keystore anahtarıyla şifrelidir; CVV ve şifre hiç istenmez.
 * Kredi kartının borcu ve son ödeme günü [subId] ile bağlı faturada tutulur: hatırlatma, Ödemeler, Özet ve
 * ana ekran aracı böylece kartlar için de çalışır.
 */
data class PayCardInfo(
    val id: Long,
    val issuer: String = "",
    val product: String = "",
    val kind: CardKind = CardKind.KREDI,
    val holder: String = "",
    val last4: String = "",
    val network: String = "",
    val secret: String = "",
    val expMonth: Int = 0,
    val expYear: Int = 0,           // dört haneli
    val limit: Double = 0.0,
    val minPay: Double = 0.0,
    val statementDay: Int = 0,      // hesap kesim günü
    val dueDay: Int = 0,            // son ödeme günü
    val owner: String = "Ben",
    val note: String = "",
    val subId: Long = 0L
) {
    val title: String get() = listOf(issuer, product).filter { it.isNotBlank() }.joinToString(" ")
    val billName: String get() = title + if (last4.isNotEmpty()) " ••$last4" else ""
    val expText: String get() = if (expMonth in 1..12 && expYear > 0) "%02d/%02d".format(expMonth, expYear % 100) else ""

    /** Kartın son kullanma ayının bitmesine kalan ay (tarih yoksa null; geçmişse eksi). */
    fun monthsLeft(now: YearMonth = YearMonth.now()): Int? =
        if (expText.isEmpty()) null else (expYear - now.year) * 12 + expMonth - now.monthValue
}

/** [day] gününün bugün ya da sonrasındaki ilk tarihi; ay kısaysa ayın son günü. */
fun nextMonthDay(day: Int, from: LocalDate = LocalDate.now()): LocalDate {
    fun at(ym: YearMonth) = ym.atDay(day.coerceIn(1, ym.lengthOfMonth()))
    val d = at(YearMonth.from(from))
    return if (d.isBefore(from)) at(YearMonth.from(from).plusMonths(1)) else d
}

fun networkOf(n: String): String = when {
    n.startsWith("9792") || n.startsWith("65") -> "TROY"
    n.startsWith("34") || n.startsWith("37") -> "AMEX"
    n.startsWith("4") -> "VISA"
    n.take(2).toIntOrNull() in 51..55 || n.take(4).toIntOrNull() in 2221..2720 -> "Mastercard"
    else -> ""
}

fun luhnOk(n: String): Boolean {
    var sum = 0
    n.reversed().forEachIndexed { i, ch ->
        var d = ch - '0'
        if (i % 2 == 1) { d *= 2; if (d > 9) d -= 9 }
        sum += d
    }
    return sum % 10 == 0
}

fun groupDigits(n: String) = n.chunked(4).joinToString(" ")

/** Kart numarası şifrelemesi: anahtar Android Keystore'da kalır, dosyadan ya da yedekten okunamaz. */
object CardCrypt {
    private const val ALIAS = "kartlar"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build()
        )
        return g.generateKey()
    }

    fun seal(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(c.iv + c.doFinal(plain.toByteArray()), Base64.NO_WRAP)
    }

    /** Çözülemezse null (ör. yedek başka telefona yüklendiyse numara yeniden girilir). */
    fun open(sealed: String): String? = if (sealed.isEmpty()) null else runCatching {
        val b = Base64.decode(sealed, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12)) }
        String(c.doFinal(b, 12, b.size - 12))
    }.getOrNull()
}

object CardStore {
    private fun file(c: Context) = File(c.filesDir, "cards.json")

    @Synchronized
    fun all(c: Context): List<PayCardInfo> = runCatching {
        val a = JSONArray(file(c).readText())
        (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    @Synchronized
    fun save(c: Context, list: List<PayCardInfo>) {
        val tmp = File(c.filesDir, "cards.json.tmp")
        tmp.writeText(JSONArray(list.map { toJson(it) }).toString())
        tmp.renameTo(file(c))
    }

    /** Paylaşılan metin yedeğine tam kart numarası konmaz; yalnızca son 4 hane gider. */
    fun export(c: Context) = JSONArray(all(c).map { toJson(it.copy(secret = "")) })

    fun import(c: Context, a: JSONArray) {
        val old = all(c).associateBy { it.id }
        save(c, (0 until a.length()).map { fromJson(a.getJSONObject(it)) }.map { n ->
            val o = old[n.id]
            if (n.secret.isEmpty() && o != null && o.last4 == n.last4) n.copy(secret = o.secret) else n
        })
    }

    private fun toJson(k: PayCardInfo) = JSONObject().put("id", k.id).put("issuer", k.issuer).put("product", k.product)
        .put("kind", k.kind.name).put("holder", k.holder).put("last4", k.last4).put("network", k.network).put("secret", k.secret)
        .put("expMonth", k.expMonth).put("expYear", k.expYear).put("limit", k.limit).put("minPay", k.minPay)
        .put("statementDay", k.statementDay).put("dueDay", k.dueDay).put("owner", k.owner).put("note", k.note).put("subId", k.subId)

    private fun fromJson(o: JSONObject) = PayCardInfo(
        o.getLong("id"), o.optString("issuer"), o.optString("product"),
        runCatching { CardKind.valueOf(o.optString("kind")) }.getOrDefault(CardKind.KREDI),
        o.optString("holder"), o.optString("last4"), o.optString("network"), o.optString("secret"),
        o.optInt("expMonth"), o.optInt("expYear"), o.optDouble("limit", 0.0), o.optDouble("minPay", 0.0),
        o.optInt("statementDay"), o.optInt("dueDay"), o.optString("owner", "Ben"), o.optString("note"), o.optLong("subId", 0L)
    )
}

/** Kart veren kurum: rengi kart yüzünde, [products] hızlı seçimde kullanılır. */
class Issuer(val name: String, rgb: Long, val products: List<String> = emptyList(), val site: String) {
    val color = Color(0xFF000000 or rgb)
}

val BANKS = listOf(
    Issuer("Ziraat Bankası", 0xC8102E, listOf("Bankkart", "Bankkart Başak"), "ziraatbank.com.tr"),
    Issuer("İş Bankası", 0x1F3F94, listOf("Maximum", "Maximiles", "Maximum Genç"), "isbank.com.tr"),
    Issuer("Garanti BBVA", 0x0B8A4A, listOf("Bonus", "Miles&Smiles", "Shop&Fly", "Paracard"), "garantibbva.com.tr"),
    Issuer("Akbank", 0xD0101B, listOf("Axess", "Wings", "Free"), "akbank.com"),
    Issuer("Yapı Kredi", 0x1B4C9C, listOf("World", "Worldcard Gold", "Adios", "Play", "Crystal"), "yapikredi.com.tr"),
    Issuer("Halkbank", 0x0072BC, listOf("Paraf", "Parafly", "Paraf Genç"), "halkbank.com.tr"),
    Issuer("VakıfBank", 0xE0A100, listOf("World", "Rail&Miles"), "vakifbank.com.tr"),
    Issuer("QNB", 0x7A1457, listOf("CardFinans", "Miles&Smiles", "Fix Card"), "qnb.com.tr"),
    Issuer("DenizBank", 0x0A74D1, listOf("Bonus", "Black", "Net Kart"), "denizbank.com"),
    Issuer("Enpara", 0x8E3A96, emptyList(), "enpara.com"),
    Issuer("TEB", 0x00924A, listOf("Bonus", "CEPTETEB"), "teb.com.tr"),
    Issuer("ING", 0xFF6200, listOf("Bonus", "Pegasus BolBol"), "ing.com.tr"),
    Issuer("HSBC", 0xB5121B, listOf("Advantage", "Premier"), "hsbc.com.tr"),
    Issuer("Kuveyt Türk", 0x006B52, listOf("Sağlam Kart", "Miles&Smiles"), "kuveytturk.com.tr"),
    Issuer("Türkiye Finans", 0x00837B, listOf("Happy Card"), "turkiyefinans.com.tr"),
    Issuer("Albaraka", 0xE2701E, listOf("World"), "albaraka.com.tr"),
    Issuer("Vakıf Katılım", 0x8A6D3B, emptyList(), "vakifkatilim.com.tr"),
    Issuer("Ziraat Katılım", 0xA6192E, listOf("Bankkart"), "ziraatkatilim.com.tr"),
    Issuer("Emlak Katılım", 0x0E5A8A, emptyList(), "emlakkatilim.com.tr"),
    Issuer("Dünya Katılım", 0x18507A, emptyList(), "dunyakatilim.com.tr"),
    Issuer("Şekerbank", 0x2E8B3D, listOf("Bonus"), "sekerbank.com.tr"),
    Issuer("Fibabanka", 0x0077C8, emptyList(), "fibabanka.com.tr"),
    Issuer("Odeabank", 0x3A3A3A, listOf("Bank'O Card Axess"), "odeabank.com.tr"),
    Issuer("Alternatif Bank", 0x8B1A4A, listOf("Bonus"), "alternatifbank.com.tr"),
    Issuer("Anadolubank", 0x0057A8, listOf("World"), "anadolubank.com.tr"),
    Issuer("Burgan Bank", 0x005EB8, emptyList(), "burgan.com.tr"),
    Issuer("ICBC Turkey", 0xB01116, emptyList(), "icbc.com.tr"),
    Issuer("Aktif Bank", 0x00539B, listOf("Passolig"), "aktifbank.com.tr"),
    Issuer("Getirfinans", 0x5D3EBC, emptyList(), "getirfinans.com"),
    Issuer("TOM Bank (Hadi)", 0x6C2BD9, emptyList(), "hadi.com.tr"),
    Issuer("Hayat Finans", 0x00A19A, emptyList(), "hayatfinans.com.tr"),
    Issuer("Colendi Bank", 0x2B2B40, emptyList(), "colendibank.com"),
    Issuer("Ziraat Dinamik", 0x7A1FA2, emptyList(), "ziraatdinamik"),
    Issuer("Türk Ticaret Bankası", 0xC8102E, emptyList(), "turkticaret"),
    Issuer("Misyon Bank", 0xFF5A00, emptyList(), "misyon"),
    Issuer("Citibank", 0x255BE3, emptyList(), "citi"),
    Issuer("A&T Bank", 0x00539B, emptyList(), "atbank"),
    Issuer("ON Dijital (Burgan)", 0x2B2624, emptyList(), "ondijital")
)

val DIGITALS = listOf(
    Issuer("Papara", 0x1A1A1A, listOf("Papara Card", "Metal", "Sanal kart"), "papara.com"),
    Issuer("N Kolay", 0x1C6FE8, listOf("N Kolay Kart"), "nkolay.com"),
    Issuer("Vodafone Pay", 0xD50000, listOf("Vodafone Pay Kart"), "vodafonepay.com.tr"),
    Issuer("Paycell", 0x0A4DA2, listOf("Paycell Kart"), "paycell.com.tr"),
    Issuer("Pokus", 0x00A5DF, listOf("Pokus Kart"), "pokus.com.tr"),
    Issuer("Tosla", 0x7B2FF7, listOf("Tosla Kart"), "tosla.com"),
    Issuer("ininal", 0xF39200, listOf("ininal Kart"), "ininal.com"),
    Issuer("Param", 0x5A2D91, listOf("ParamKart"), "param.com.tr"),
    Issuer("Hepsipay", 0xFF6000, listOf("Hepsipay Kart"), "hepsiburada.com"),
    Issuer("MoneyPay", 0xF58220, listOf("Money Kart"), "moneypay.com.tr"),
    Issuer("DenizPay", 0x0A74D1, emptyList(), "denizpay"),
    Issuer("Juzdan", 0x6B5CF0, emptyList(), "juzdan.com"),
    Issuer("BonusFlaş", 0x5CB531, emptyList(), "bonus.com.tr"),
    Issuer("Masterpass", 0x2A2A2A, emptyList(), "mastercard.com.tr"),
    Issuer("PttKart", 0xD9A400, emptyList(), "ptt.gov.tr"),
    Issuer("Ozan", 0x1D1D3A, listOf("Ozan Kart"), "ozan.com"),
    Issuer("Sipay", 0x0B63F6, listOf("Sipay Kart"), "sipay.com.tr"),
    Issuer("Fups", 0xE6007E, listOf("Fups Kart"), "fups.com"),
    Issuer("UPT", 0x005BAA, listOf("UPTION"), "upt.com.tr"),
    Issuer("Wise", 0x2F6B1F, emptyList(), "wise.com"),
    Issuer("Revolut", 0x1F2A44, emptyList(), "revolut.com"),
    Issuer("Payoneer", 0xE04A1B, emptyList(), "payoneer.com"),
    Issuer("Pluxee (Sodexo)", 0x221C46, emptyList(), "pluxee.com.tr"),
    Issuer("Edenred (Ticket)", 0xE3001B, emptyList(), "edenred.com.tr"),
    Issuer("Multinet", 0xE4002B, emptyList(), "multinet.com.tr"),
    Issuer("Setcard", 0x0095D9, emptyList(), "setcard.com.tr"),
    Issuer("MetropolCard", 0xC4161C, emptyList(), "metropolcard.com"),
    Issuer("Tokenflex", 0x00A88F, emptyList(), "tokenflex.com.tr"),
    Issuer("ZiraatPay", 0xE30613, emptyList(), "ziraatpay"),
    Issuer("Maximum Mobil", 0xFF0A78, emptyList(), "maximummobil"),
    Issuer("Paraf Mobil", 0x00A9CE, emptyList(), "parafmobil"),
    Issuer("Bankkart Mobil", 0xC8102E, emptyList(), "bankkartmobil"),
    Issuer("iyzico", 0x1E64FF, emptyList(), "iyzico"),
    Issuer("Trendyol", 0xF27A1A, emptyList(), "trendyol"),
    Issuer("PeP", 0x44307A, emptyList(), "pep"),
    Issuer("Parolapara", 0x5E9E1E, emptyList(), "parolapara"),
    Issuer("Vepara", 0x111827, emptyList(), "vepara"),
    Issuer("kuikpara (PayPorter)", 0xC2264B, emptyList(), "kuikpara"),
    Issuer("Midas", 0x3D4EFF, emptyList(), "midas"),
    Issuer("Trumore (Togg)", 0x2F6FD0, emptyList(), "trumore"),
    Issuer("Hopi", 0xE6007E, emptyList(), "hopi"),
    Issuer("Samsung Wallet", 0x3A3AE0, emptyList(), "samsungwallet"),
    Issuer("İstanbulkart", 0x0A8FC0, emptyList(), "istanbulkart"),
    Issuer("Başkent Kart", 0xD2232A, emptyList(), "baskentkart"),
    Issuer("İzmirim Kart", 0x1546B8, emptyList(), "izmirimkart"),
    Issuer("BursaKart", 0x2A2F55, emptyList(), "bursakart"),
    Issuer("Passo (Passolig)", 0xD0103A, emptyList(), "passo"),
    Issuer("Opet", 0xD9A400, emptyList(), "opet"),
    Issuer("Shell", 0xD9291C, emptyList(), "shell"),
    Issuer("Google Cüzdan", 0x3C78E6, emptyList(), "pay.google.com")
)

private val ISSUERS = (BANKS + DIGITALS).associateBy { it.name }
fun issuerOf(name: String): Issuer? = ISSUERS[name]
