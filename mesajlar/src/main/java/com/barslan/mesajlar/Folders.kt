package com.barslan.mesajlar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.Telephony
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Arşiv ve silinenler uygulamanın kendi kaydında tutulur.
 * Silinen sohbet ve mesajlar 15 gün "Silinenler"de bekler, sonra kalıcı silinir.
 */
object Folders {
    const val KEEP_DAYS = 15
    private fun prefs(c: Context) = c.getSharedPreferences("folders", Context.MODE_PRIVATE)
    private fun map(c: Context, key: String): MutableMap<String, Long> = runCatching {
        val o = JSONObject(prefs(c).getString(key, "{}")!!)
        o.keys().asSequence().associateWith { o.getLong(it) }.toMutableMap()
    }.getOrDefault(mutableMapOf())
    private fun save(c: Context, key: String, m: Map<String, Long>) {
        val o = JSONObject(); m.forEach { (k, v) -> o.put(k, v) }
        prefs(c).edit().putString(key, o.toString()).apply()
        changes.intValue++
    }

    // Sohbet düzeyinde: threadId -> silinme/arşivlenme zamanı
    fun trashedThreads(c: Context) = map(c, "trash_threads")
    fun archived(c: Context) = map(c, "archive")
    fun trashedMessages(c: Context) = map(c, "trash_msgs")

    fun trashThreads(c: Context, ids: Collection<Long>) {
        val now = System.currentTimeMillis()
        save(c, "trash_threads", trashedThreads(c).apply { ids.forEach { put(it.toString(), now) } })
        save(c, "archive", archived(c).apply { ids.forEach { remove(it.toString()) } })
    }
    fun restoreThread(c: Context, id: Long) = save(c, "trash_threads", trashedThreads(c).apply { remove(id.toString()) })
    fun archive(c: Context, ids: Collection<Long>, on: Boolean) =
        save(c, "archive", archived(c).apply { ids.forEach { if (on) put(it.toString(), System.currentTimeMillis()) else remove(it.toString()) } })
    fun trashMessages(c: Context, ids: Collection<Long>) {
        val now = System.currentTimeMillis()
        save(c, "trash_msgs", trashedMessages(c).apply { ids.forEach { put(it.toString(), now) } })
    }
    fun restoreMessages(c: Context, ids: Collection<Long>) = save(c, "trash_msgs", trashedMessages(c).apply { ids.forEach { remove(it.toString()) } })

    /** 15 günü dolanları kalıcı siler (yalnızca varsayılan SMS uygulamasıyken mümkün). */
    fun purge(c: Context) {
        if (!isDefault(c)) return
        val limit = System.currentTimeMillis() - KEEP_DAYS * 86_400_000L
        val threads = trashedThreads(c)
        threads.filter { it.value < limit }.forEach { (id, at) ->
            runCatching {
                c.contentResolver.delete(Telephony.Sms.CONTENT_URI, "${Telephony.Sms.THREAD_ID}=? AND ${Telephony.Sms.DATE}<=?", arrayOf(id, at.toString()))
            }
            threads.remove(id)
        }
        save(c, "trash_threads", threads)
        val msgs = trashedMessages(c)
        msgs.filter { it.value < limit }.forEach { (id, _) ->
            runCatching { c.contentResolver.delete(Telephony.Sms.CONTENT_URI, "${Telephony.Sms._ID}=?", arrayOf(id)) }
            msgs.remove(id)
        }
        save(c, "trash_msgs", msgs)
    }

    fun daysLeft(at: Long) = (KEEP_DAYS - ((System.currentTimeMillis() - at) / 86_400_000L)).coerceAtLeast(0)
}

fun markAllRead(c: Context) {
    if (!isDefault(c)) return
    runCatching {
        c.contentResolver.update(Telephony.Sms.CONTENT_URI, android.content.ContentValues().apply { put(Telephony.Sms.READ, 1) },
            "${Telephony.Sms.READ}=0", null)
    }
    changes.intValue++
}

/** Kurum adıyla gelen mesajların (VODAFONE, Trendyol…) site adresleri; logo buradan çekilir. */
private val SENDERS = mapOf(
    "vodafone" to "vodafone.com.tr", "turkcell" to "turkcell.com.tr", "turktelekom" to "turktelekom.com.tr", "ttmobil" to "turktelekom.com.tr",
    "hepsiburada" to "hepsiburada.com", "trendyol" to "trendyol.com", "n11" to "n11.com", "amazon" to "amazon.com.tr", "ciceksepeti" to "ciceksepeti.com",
    "getir" to "getir.com", "yemeksepeti" to "yemeksepeti.com", "migros" to "migros.com.tr", "a101" to "a101.com.tr", "bim" to "bim.com.tr", "sok" to "sokmarket.com.tr",
    "garanti" to "garantibbva.com.tr", "garantibbva" to "garantibbva.com.tr", "bonus" to "garantibbva.com.tr", "enpara" to "enpara.com",
    "akbank" to "akbank.com", "axess" to "akbank.com", "yapikredi" to "yapikredi.com.tr", "world" to "yapikredi.com.tr", "ziraat" to "ziraatbank.com.tr",
    "isbank" to "isbank.com.tr", "maximum" to "isbank.com.tr", "qnb" to "qnb.com.tr", "finansbank" to "qnb.com.tr", "denizbank" to "denizbank.com",
    "halkbank" to "halkbank.com.tr", "vakifbank" to "vakifbank.com.tr", "teb" to "teb.com.tr", "ing" to "ing.com.tr", "kuveytturk" to "kuveytturk.com.tr",
    "papara" to "papara.com", "ininal" to "ininal.com", "hangikredi" to "hangikredi.com", "fibabanka" to "fibabanka.com.tr", "odeabank" to "odeabank.com.tr",
    "sekerbank" to "sekerbank.com.tr", "albaraka" to "albaraka.com.tr", "ptt" to "ptt.gov.tr", "edevlet" to "turkiye.gov.tr", "turkiyegov" to "turkiye.gov.tr",
    "mhrs" to "mhrs.gov.tr", "iskur" to "iskur.gov.tr", "sgk" to "sgk.gov.tr", "gib" to "gib.gov.tr", "enerjisa" to "enerjisa.com.tr", "ck" to "ckenerji.com.tr",
    "igdas" to "igdas.istanbul", "baskentgaz" to "baskentgaz.com.tr", "aski" to "aski.gov.tr", "iett" to "iett.istanbul", "arask" to "araskargo.com.tr",
    "araskargo" to "araskargo.com.tr", "yurtici" to "yurticikargo.com", "yurticikargo" to "yurticikargo.com", "mngkargo" to "mngkargo.com.tr", "ptt kargo" to "ptt.gov.tr",
    "thy" to "turkishairlines.com", "turkishair" to "turkishairlines.com", "pegasus" to "flypgs.com", "ajet" to "ajet.com", "obilet" to "obilet.com",
    "google" to "google.com", "whatsapp" to "whatsapp.com", "instagram" to "instagram.com", "facebook" to "facebook.com", "microsoft" to "microsoft.com",
    "apple" to "apple.com", "netflix" to "netflix.com", "spotify" to "spotify.com", "uber" to "uber.com", "bolt" to "bolt.eu", "marti" to "marti.tech",
    "tod" to "tod.tv", "dsmart" to "dsmart.com.tr", "digiturk" to "digiturk.com.tr", "binance" to "binance.com", "btcturk" to "btcturk.com",
    "paraf" to "halkbank.com.tr", "cardfinans" to "qnb.com.tr", "teknosa" to "teknosa.com", "mediamarkt" to "mediamarkt.com.tr", "vatan" to "vatanbilgisayar.com",
    "lcwaikiki" to "lcw.com", "lcw" to "lcw.com", "defacto" to "defacto.com.tr", "koton" to "koton.com", "boyner" to "boyner.com.tr", "gratis" to "gratis.com",
    "watsons" to "watsons.com.tr", "dominos" to "dominos.com.tr", "burgerking" to "burgerking.com.tr", "starbucks" to "starbucks.com.tr", "pttavm" to "pttavm.com",
    "sahibinden" to "sahibinden.com", "letgo" to "letgo.com", "dolap" to "dolap.com", "modanisa" to "modanisa.com", "beymen" to "beymen.com", "zara" to "zara.com",
    "vodafonepay" to "vodafone.com.tr", "turkcellpaycell" to "paycell.com.tr", "paycell" to "paycell.com.tr", "bip" to "bip.com", "superonline" to "superonline.net",
    "turknet" to "turk.net", "millenicom" to "millenicom.com.tr", "hepsipay" to "hepsipay.com", "trendyolgo" to "trendyol.com", "istanbulkart" to "istanbulkart.istanbul"
)

private fun normalize(s: String) = s.lowercase(Locale("tr", "TR"))
    .replace('ı', 'i').replace('ğ', 'g').replace('ü', 'u').replace('ş', 's').replace('ö', 'o').replace('ç', 'c')
    .filter { it.isLetterOrDigit() }

/** Kurum gönderenleri için site adresi; telefon numaralarında null. */
fun domainFor(address: String): String? {
    if (address.any { it.isLetter() }.not()) return null
    val n = normalize(address)
    return SENDERS[n] ?: SENDERS.entries.firstOrNull { n.startsWith(it.key) && it.key.length >= 3 }?.value
}

private val logoCache = HashMap<String, Bitmap?>()

/** Gönderenin güncel logosu; internetten çekilip diskte 7 gün saklanır. */
suspend fun senderLogo(c: Context, address: String): Bitmap? = withContext(Dispatchers.IO) {
    val domain = domainFor(address) ?: return@withContext null
    logoCache[domain]?.let { return@withContext it }
    val dir = File(c.cacheDir, "logos").apply { mkdirs() }
    val file = File(dir, "$domain.png")
    val bmp = runCatching {
        if (!file.exists() || System.currentTimeMillis() - file.lastModified() > 7 * 86_400_000L) {
            val conn = URL("https://www.google.com/s2/favicons?domain=$domain&sz=128").openConnection() as HttpURLConnection
            conn.connectTimeout = 8000; conn.readTimeout = 8000
            conn.inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }
            conn.disconnect()
        }
        BitmapFactory.decodeFile(file.path)?.takeIf { it.width >= 32 }
    }.getOrNull()
    logoCache[domain] = bmp
    bmp
}
