package com.barslan.eposta

import android.content.Context
import android.util.Base64
import com.sun.mail.imap.IMAPFolder
import com.sun.mail.imap.IMAPStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Date
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import javax.activation.CommandMap
import javax.activation.DataHandler
import javax.activation.FileDataSource
import javax.activation.MailcapCommandMap
import javax.mail.AuthenticationFailedException
import javax.mail.FetchProfile
import javax.mail.Flags
import javax.mail.Folder
import javax.mail.Message
import javax.mail.MessagingException
import javax.mail.Multipart
import javax.mail.Part
import javax.mail.Session
import javax.mail.UIDFolder
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart
import javax.mail.internet.MimeUtility
import javax.mail.search.BodyTerm
import javax.mail.search.FlagTerm
import javax.mail.search.FromStringTerm
import javax.mail.search.OrTerm
import javax.mail.search.SearchTerm
import javax.mail.search.SubjectTerm
import org.json.JSONArray
import org.json.JSONObject

enum class Kutu(val ad: String, val ozellik: String, val adlar: List<String>) {
    GELEN("Gelen kutusu", "", listOf("INBOX")),
    YILDIZLI("Yıldızlı", "\\Flagged", emptyList()),
    GONDERILEN("Gönderilenler", "\\Sent", listOf("Sent", "Sent Messages", "Sent Items", "INBOX.Sent", "Gönderilmiş Öğeler")),
    TASLAK("Taslaklar", "\\Drafts", listOf("Drafts", "Draft", "Taslaklar", "INBOX.Drafts")),
    ARSIV("Arşiv", "\\Archive", listOf("Archive", "INBOX.Archive", "Arşiv")),
    SPAM("Spam", "\\Junk", listOf("Spam", "Junk", "Bulk Mail", "Junk Email", "INBOX.Junk", "INBOX.spam")),
    COP("Çöp kutusu", "\\Trash", listOf("Trash", "Deleted Messages", "Deleted Items", "INBOX.Trash", "Çöp Kutusu"))
}

/** Gmail'in gelen kutusu sekmeleri. */
enum class Kategori(val ad: String, val soz: String) {
    BIRINCIL("Birincil", "primary"), TANITIM("Tanıtımlar", "promotions"), SOSYAL("Sosyal", "social"), GUNCEL("Güncellemeler", "updates"), FORUM("Forumlar", "forums")
}

data class Ileti(
    val hesap: String, val klasor: String, val uid: Long, val kimden: String, val kimdenAdres: String, val kime: String,
    val konu: String, val tarih: Long, val okundu: Boolean, val yildiz: Boolean, val ek: Boolean
) { val anahtar get() = "$hesap|$klasor|$uid" }

/** E-postanın kendi abonelikten çıkma bilgisi (List-Unsubscribe). [tekTik]: site açmadan, tek istekle çıkılabilir. */
data class Cikis(val adres: String?, val posta: String?, val tekTik: Boolean)

/** Gelen kutusunda aynı adresten gelenler. */
data class Gonderen(val hesap: String, val ad: String, val adres: String, val sayi: Int, val son: Long, val cikis: Cikis?)

/** Gelen kutusunda tek satırda toplanan kategori. */
data class Grup(val kategori: Kategori, val yeni: Int, val son: Long, val kimden: List<String>)

data class Ek(val ad: String, val tur: String, val boyut: Long, val yol: String)
class Govde(val html: String?, val duz: String, val ekler: List<Ek>, val kime: List<String>, val bilgi: List<String>, val yanit: List<String>,
    val mesajId: String, val referans: String, val gizli: List<String> = emptyList(), val yanitId: String = "", val cikis: Cikis? = null)
class Gonderi(val kime: String, val bilgi: String, val gizli: String, val konu: String, val metin: String, val ekler: List<File>,
    val yanitId: String = "", val referans: String = "")

/** Bütün IMAP ve SMTP işleri. Hepsi arka plan iş parçacığında çağrılmalı. */
object Posta {
    private val baglantilar = ConcurrentHashMap<String, IMAPStore>()
    private val kilitler = ConcurrentHashMap<String, Any>()
    private val klasorler = ConcurrentHashMap<String, String>()

    init {
        // Android'de ekli iletiyi yazabilmek için içerik işleyicileri elle tanıtılır
        val m = MailcapCommandMap()
        m.addMailcap("text/html;; x-java-content-handler=com.sun.mail.handlers.text_html")
        m.addMailcap("text/xml;; x-java-content-handler=com.sun.mail.handlers.text_xml")
        m.addMailcap("text/plain;; x-java-content-handler=com.sun.mail.handlers.text_plain")
        m.addMailcap("multipart/*;; x-java-content-handler=com.sun.mail.handlers.multipart_mixed")
        m.addMailcap("message/rfc822;; x-java-content-handler=com.sun.mail.handlers.message_rfc822")
        CommandMap.setDefaultCommandMap(m)
    }

    fun hata(e: Throwable): String = when {
        e is SifreYok -> "Bu hesabın şifresini yeniden gir (Ayarlar)."
        e is javax.mail.internet.AddressException -> "Alıcı adresi hatalı."
        e is AuthenticationFailedException -> "Şifre kabul edilmedi. Uygulama şifresini kontrol et."
        e is MessagingException && (e.cause is java.net.UnknownHostException || e.cause is java.net.ConnectException || e.cause is java.net.SocketTimeoutException) -> "Sunucuya ulaşılamadı. İnternetini kontrol et."
        else -> "İşlem olmadı: ${e.message.orEmpty().take(120)}"
    }

    class SifreYok : Exception()

    private fun sifre(h: Hesap) = Kilit.ac(h.sifre) ?: throw SifreYok()

    private fun baglan(h: Hesap): IMAPStore {
        baglantilar[h.id]?.let { if (it.isConnected) return it }
        return baglantiAc(h, 30_000).also { baglantilar[h.id] = it }
    }

    /** Yalnızca yeni postayı beklemek için ayrı bağlantı; 12 dakika hiç ses gelmezse ölü sayılır. */
    fun dinlemeBaglantisi(h: Hesap) = baglantiAc(h, 12 * 60_000)

    private fun baglantiAc(h: Hesap, bekle: Int): IMAPStore {
        val p = Properties()
        p["mail.imaps.connectiontimeout"] = "15000"; p["mail.imaps.timeout"] = "$bekle"; p["mail.imaps.writetimeout"] = "30000"
        p["mail.imaps.ssl.checkserveridentity"] = "true"; p["mail.imaps.fetchsize"] = "262144"
        val s = Session.getInstance(p).getStore("imaps") as IMAPStore
        s.connect(h.imap, h.imapPort, h.adres, sifre(h))
        return s
    }

    fun kopar(id: String) {
        baglantilar.remove(id)?.let { runCatching { it.close() } }
        klasorler.keys.filter { it.startsWith("$id|") }.forEach { klasorler.remove(it) }
    }

    /** Hesap başına tek iş; bağlantı düşmüşse bir kez yeniden bağlanır. */
    private fun <T> calis(h: Hesap, is_: (IMAPStore) -> T): T = synchronized(kilitler.getOrPut(h.id) { Any() }) {
        try { is_(baglan(h)) } catch (e: Exception) {
            if (e is AuthenticationFailedException || e is SifreYok) throw e
            runCatching { baglantilar.remove(h.id)?.close() }
            is_(baglan(h))
        }
    }

    /** Hesap eklerken gelen ve giden sunucuyu dener. */
    fun dene(h: Hesap) {
        try { calis(h) { it.getFolder("INBOX").exists() } } finally { kopar(h.id) }
        val (oturum, tur) = smtp(h)
        val t = oturum.getTransport(tur)
        try { t.connect(h.smtp, h.smtpPort, h.adres, sifre(h)) } finally { runCatching { t.close() } }
    }

    private fun smtp(h: Hesap): Pair<Session, String> {
        val tur = if (h.smtpPort == 465) "smtps" else "smtp"
        val p = Properties()
        p["mail.$tur.auth"] = "true"; p["mail.$tur.connectiontimeout"] = "15000"; p["mail.$tur.timeout"] = "60000"; p["mail.$tur.writetimeout"] = "120000"
        p["mail.$tur.ssl.checkserveridentity"] = "true"
        if (tur == "smtp") { p["mail.smtp.starttls.enable"] = "true"; p["mail.smtp.starttls.required"] = "true" }
        return Session.getInstance(p) to tur
    }

    private fun bul(s: IMAPStore, h: Hesap, k: Kutu): String? {
        if (k == Kutu.GELEN) return "INBOX"
        klasorler["${h.id}|$k"]?.let { return it.ifEmpty { null } }
        val hepsi = s.defaultFolder.list("*").mapNotNull { it as? IMAPFolder }
        val ozellikler = hepsi.associateWith { f -> runCatching { f.attributes.toList() }.getOrDefault(emptyList()) }
        fun ozellikle(o: String) = hepsi.firstOrNull { f -> ozellikler[f].orEmpty().any { it.equals(o, true) } }?.fullName
        val ad = ozellikle(k.ozellik)
            ?: (if (k == Kutu.ARSIV) ozellikle("\\All") else null)   // Gmail: Tüm Postalar
            ?: k.adlar.firstNotNullOfOrNull { n -> hepsi.firstOrNull { it.fullName.equals(n, true) }?.fullName }
        klasorler["${h.id}|$k"] = ad.orEmpty()
        return ad
    }

    private fun <T> ac(s: IMAPStore, ad: String, yaz: Boolean, is_: (IMAPFolder) -> T): T {
        val f = s.getFolder(ad) as IMAPFolder
        f.open(if (yaz) Folder.READ_WRITE else Folder.READ_ONLY)
        try { return is_(f) } finally { runCatching { f.close(false) } }
    }

    private fun adres(a: InternetAddress) = a.personal?.takeIf { it.isNotBlank() } ?: a.address.orEmpty()
    private fun adresler(m: Message, t: Message.RecipientType) =
        runCatching { m.getRecipients(t)?.mapNotNull { (it as? InternetAddress)?.address } }.getOrNull().orEmpty()

    private fun cevir(h: Hesap, f: IMAPFolder, ms: Array<Message>): List<Ileti> {
        f.fetch(ms, FetchProfile().apply { add(FetchProfile.Item.ENVELOPE); add(FetchProfile.Item.FLAGS); add(FetchProfile.Item.CONTENT_INFO); add(UIDFolder.FetchProfileItem.UID) })
        return ms.mapNotNull { m ->
            runCatching {
                val k = runCatching { m.from?.firstOrNull() as? InternetAddress }.getOrNull()
                val kime = runCatching { m.getRecipients(Message.RecipientType.TO)?.mapNotNull { (it as? InternetAddress)?.let(::adres) } }.getOrNull().orEmpty()
                Ileti(h.id, f.fullName, f.getUID(m), k?.let(::adres) ?: "(bilinmiyor)", k?.address.orEmpty(), kime.joinToString(", "),
                    m.subject?.takeIf { it.isNotBlank() } ?: "(konu yok)", (m.receivedDate ?: m.sentDate ?: Date(0)).time,
                    m.isSet(Flags.Flag.SEEN), m.isSet(Flags.Flag.FLAGGED), runCatching { m.isMimeType("multipart/mixed") }.getOrDefault(false))
            }.getOrNull()
        }.sortedByDescending { it.tarih }
    }

    fun liste(h: Hesap, k: Kutu, adet: Int): List<Ileti> = calis(h) { s ->
        val ad = bul(s, h, k)
        when {
            ad != null -> ac(s, ad, false) { f ->
                val n = f.messageCount
                if (n <= 0) emptyList() else cevir(h, f, f.getMessages(maxOf(1, n - adet + 1), n))
            }
            k == Kutu.YILDIZLI -> ac(s, "INBOX", false) { f ->
                cevir(h, f, f.search(FlagTerm(Flags(Flags.Flag.FLAGGED), true)).toList().takeLast(adet).toTypedArray())
            }
            else -> emptyList()
        }
    }

    /** Kişinin kendi etiketleri (Gmail) ya da klasörleri: tam ad ve görünen ad. */
    fun etiketler(h: Hesap): List<Pair<String, String>> = calis(h) { s ->
        val ozel = Kutu.entries.mapNotNull { bul(s, h, it) }.toSet()
        s.defaultFolder.list("*").mapNotNull { it as? IMAPFolder }.filter { f ->
            f.fullName !in ozel && !f.fullName.equals("INBOX", true) && (f.type and Folder.HOLDS_MESSAGES) != 0 &&
                runCatching { f.attributes }.getOrDefault(emptyArray()).none { a -> listOf("\\All", "\\Important", "\\Noselect", "\\Flagged").any { it.equals(a, true) } }
        }.map { f -> f.fullName to f.fullName.replace(f.separator, '/').removePrefix("INBOX/") }.sortedBy { it.second.lowercase() }
    }

    fun klasorListesi(h: Hesap, ad: String, adet: Int): List<Ileti> = calis(h) { s ->
        ac(s, ad, false) { f -> val n = f.messageCount; if (n <= 0) emptyList() else cevir(h, f, f.getMessages(maxOf(1, n - adet + 1), n)) }
    }

    /** Gmail'in kendi arama diliyle arar (kategori sekmeleri ve arama kutusu). */
    private fun gmailAra(h: Hesap, f: IMAPFolder, soz: String, adet: Int): List<Ileti> {
        val ms = f.getMessagesByUID(gmailUid(f, soz).sorted().takeLast(adet).toLongArray()).filterNotNull()
        return if (ms.isEmpty()) emptyList() else cevir(h, f, ms.toTypedArray())
    }

    private fun gmailUid(f: IMAPFolder, soz: String): List<Long> {
        @Suppress("UNCHECKED_CAST")
        return f.doCommand { p ->
            val arg = com.sun.mail.iap.Argument().apply { writeAtom("X-GM-RAW"); writeString(soz, "UTF-8") }
            val r = p.command("UID SEARCH CHARSET UTF-8", arg)
            val l = ArrayList<Long>()
            if (r.last().isOK) r.forEach { x -> if (x is com.sun.mail.imap.protocol.IMAPResponse && x.keyEquals("SEARCH")) while (true) { val n = x.readLong(); if (n == -1L) break; l += n } }
            p.notifyResponseHandlers(r); p.handleResult(r.last()); l
        } as List<Long>
    }

    /** Gmail gelen kutusu: tanıtım ve sosyal dışındakiler. */
    fun birincil(h: Hesap, adet: Int): List<Ileti> = calis(h) { s -> ac(s, "INBOX", false) { f -> gmailAra(h, f, "-category:promotions -category:social", adet) } }

    /** Tanıtım ve sosyal e-postaların özeti; liste göründükten sonra istenir. */
    fun gruplar(h: Hesap): List<Grup> = calis(h) { s -> ac(s, "INBOX", false) { f ->
        listOf(Kategori.TANITIM, Kategori.SOSYAL).mapNotNull { k ->
            val son = gmailAra(h, f, "category:${k.soz}", 5)
            if (son.isEmpty()) null else Grup(k, gmailUid(f, "category:${k.soz} is:unread").size, son.first().tarih, son.map { it.kimden }.distinct())
        }
    } }

    /** Yan menüdeki sayılar: gelen kutusunda okunmamış, taslaklarda duran. */
    fun sayilar(h: Hesap): Map<Kutu, Int> = calis(h) { s -> buildMap {
        put(Kutu.GELEN, s.getFolder("INBOX").unreadMessageCount.coerceAtLeast(0))
        bul(s, h, Kutu.TASLAK)?.let { put(Kutu.TASLAK, s.getFolder(it).messageCount.coerceAtLeast(0)) }
    } }

    fun kategori(h: Hesap, k: Kategori, adet: Int): List<Ileti> = calis(h) { s -> ac(s, "INBOX", false) { f -> gmailAra(h, f, "category:${k.soz}", adet) } }

    fun ara(h: Hesap, k: Kutu, soz: String): List<Ileti> = calis(h) { s ->
        // Gelen kutusundan aranırken arşivdekiler de bulunsun (Gmail'de Tüm Postalar)
        val ad = (if (k == Kutu.GELEN && h.gmail) bul(s, h, Kutu.ARSIV) else bul(s, h, k)) ?: "INBOX"
        ac(s, ad, false) { f ->
            if (h.gmail) return@ac gmailAra(h, f, soz, 60)
            val t: SearchTerm = OrTerm(arrayOf(SubjectTerm(soz), FromStringTerm(soz), BodyTerm(soz)))
            cevir(h, f, f.search(t).toList().takeLast(60).toTypedArray())
        }
    }

    /** Bildirim için: [sonUid] değerinden yeni, okunmamış iletiler ve klasördeki en büyük numara. */
    fun yeniler(h: Hesap, sonUid: Long): Pair<Long, List<Ileti>> = calis(h) { s ->
        ac(s, "INBOX", false) { f ->
            val n = f.messageCount
            if (n <= 0) sonUid to emptyList() else {
                val l = cevir(h, f, f.getMessages(maxOf(1, n - 24), n))
                (l.maxOfOrNull { it.uid } ?: sonUid) to l.filter { it.uid > sonUid && !it.okundu }
            }
        }
    }

    fun oku(h: Hesap, i: Ileti): Govde = calis(h) { s ->
        ac(s, i.klasor, true) { f ->
            val m = f.getMessageByUID(i.uid) as? MimeMessage ?: throw MessagingException("ileti artık bu klasörde değil")
            var html: String? = null
            val duz = StringBuilder()
            val ekler = ArrayList<Ek>()
            val resimler = HashMap<String, String>()
            fun gez(p: Part, yol: String) {
                val ek = Part.ATTACHMENT.equals(runCatching { p.disposition }.getOrNull(), true)
                val dosya = runCatching { p.fileName?.let { MimeUtility.decodeText(it) } }.getOrNull()
                when {
                    p.isMimeType("multipart/*") -> { val c = p.content as Multipart; for (n in 0 until c.count) gez(c.getBodyPart(n), if (yol.isEmpty()) "$n" else "$yol.$n") }
                    !ek && dosya == null && p.isMimeType("text/html") -> html = (html ?: "") + metin(p)
                    !ek && dosya == null && p.isMimeType("text/plain") -> duz.append(metin(p)).append('\n')
                    else -> {
                        val tur = p.contentType.substringBefore(';').trim().lowercase()
                        val cid = (p as? MimeBodyPart)?.contentID?.trim('<', '>')
                        if (cid != null && !ek && tur.startsWith("image/") && p.size < 4_000_000) runCatching {
                            resimler[cid] = "data:$tur;base64," + Base64.encodeToString(p.inputStream.use { it.readBytes() }, Base64.NO_WRAP)
                        } else {
                            // Kodlanmış boyut gerçek boyuttan yaklaşık üçte bir büyüktür
                            ekler += Ek(dosya ?: "ek-${ekler.size + 1}" + if (tur == "message/rfc822") ".eml" else "", tur, p.size.toLong() * 3 / 4, yol)
                        }
                    }
                }
            }
            gez(m, "")
            m.setFlag(Flags.Flag.SEEN, true)
            resimler.forEach { (cid, veri) -> html = html?.replace("cid:$cid", veri) }
            Govde(html, duz.toString().trim(), ekler, adresler(m, Message.RecipientType.TO), adresler(m, Message.RecipientType.CC),
                runCatching { m.replyTo?.mapNotNull { (it as? InternetAddress)?.address } }.getOrNull().orEmpty().ifEmpty { listOf(i.kimdenAdres) },
                m.messageID.orEmpty(), m.getHeader("References")?.firstOrNull().orEmpty().replace(Regex("\\s+"), " "),
                adresler(m, Message.RecipientType.BCC), m.getHeader("In-Reply-To")?.firstOrNull().orEmpty().trim(), cikisOku(m))
        }
    }

    private fun metin(p: Part): String = try { p.content as? String ?: p.inputStream.use { String(it.readBytes()) } }
        catch (e: java.io.IOException) { p.inputStream.use { String(it.readBytes()) } }  // tanınmayan karakter kümesi

    fun ekIndir(h: Hesap, i: Ileti, e: Ek, hedef: File): File = calis(h) { s ->
        ac(s, i.klasor, false) { f ->
            var p: Part = f.getMessageByUID(i.uid) ?: throw MessagingException("ileti artık bu klasörde değil")
            if (e.yol.isNotEmpty()) e.yol.split('.').forEach { p = (p.content as Multipart).getBodyPart(it.toInt()) }
            hedef.parentFile?.mkdirs()
            hedef.outputStream().use { o -> p.inputStream.use { it.copyTo(o) } }
            hedef
        }
    }

    fun isaretle(h: Hesap, i: Ileti, bayrak: Flags.Flag, acik: Boolean) = calis(h) { s ->
        ac(s, i.klasor, true) { f -> f.getMessageByUID(i.uid)?.setFlag(bayrak, acik); Unit }
    }

    /** İletiyi başka kutuya taşır. Çöp kutusundakini silmek kalıcıdır ([kalici]). */
    fun tasi(h: Hesap, i: Ileti, hedef: Kutu) = calis(h) { s ->
        var ad = bul(s, h, hedef)
        if (ad == null) {
            val yeni = s.getFolder(hedef.adlar.first())
            if (!yeni.exists() && !yeni.create(Folder.HOLDS_MESSAGES)) throw MessagingException("${hedef.ad} klasörü açılamadı")
            ad = yeni.fullName; klasorler["${h.id}|$hedef"] = ad!!
        }
        if (ad == i.klasor) return@calis
        ac(s, i.klasor, true) { f ->
            val m = f.getMessageByUID(i.uid) ?: return@ac
            val d = s.getFolder(ad)
            if (s.hasCapability("MOVE")) f.moveMessages(arrayOf(m), d)
            else { f.copyMessages(arrayOf(m), d); m.setFlag(Flags.Flag.DELETED, true); f.expunge(arrayOf(m)) }
        }
    }

    private fun bulunanlar(f: IMAPFolder, u: List<Long>) = f.getMessagesByUID(u.toLongArray()).filterNotNull()
    fun topluBayrak(h: Hesap, klasor: String, u: List<Long>, b: Flags.Flag, acik: Boolean) = calis(h) { s -> ac(s, klasor, true) { f -> f.setFlags(bulunanlar(f, u).toTypedArray(), Flags(b), acik) } }
    fun topluKaliciSil(h: Hesap, klasor: String, u: List<Long>) = calis(h) { s -> ac(s, klasor, true) { f ->
        bulunanlar(f, u).chunked(200).reversed().forEach { l -> val a = l.toTypedArray(); f.setFlags(a, Flags(Flags.Flag.DELETED), true); f.expunge(a) } } }
    fun topluTasi(h: Hesap, klasor: String, u: List<Long>, hedef: Kutu) = calis(h) { s ->
        var ad = bul(s, h, hedef)
        if (ad == null) { val yeni = s.getFolder(hedef.adlar.first()); if (!yeni.exists() && !yeni.create(Folder.HOLDS_MESSAGES)) throw MessagingException("${hedef.ad} klasörü açılamadı"); ad = yeni.fullName; klasorler["${h.id}|$hedef"] = ad!! }
        if (ad != klasor) ac(s, klasor, true) { f -> val d = s.getFolder(ad)
            bulunanlar(f, u).chunked(200).reversed().forEach { l -> val a = l.toTypedArray()
                if (s.hasCapability("MOVE")) f.moveMessages(a, d) else { f.copyMessages(a, d); f.setFlags(a, Flags(Flags.Flag.DELETED), true); f.expunge(a) } } }
    }

    fun kaliciSil(h: Hesap, i: Ileti) = calis(h) { s ->
        ac(s, i.klasor, true) { f ->
            val m = f.getMessageByUID(i.uid) ?: return@ac
            m.setFlag(Flags.Flag.DELETED, true); f.expunge(arrayOf(m)); Unit
        }
    }

    private fun kalicilar(f: IMAPFolder, ms: List<Message>) = ms.chunked(200).reversed().forEach { l ->
        val a = l.toTypedArray(); f.setFlags(a, Flags(Flags.Flag.DELETED), true); runCatching { f.expunge(a) }.getOrElse { f.expunge() }
    }

    fun copSay(h: Hesap): Int = calis(h) { s -> bul(s, h, Kutu.COP)?.takeIf { !it.equals("INBOX", true) }?.let { ac(s, it, false) { f -> f.messageCount.coerceAtLeast(0) } } ?: 0 }

    /** Çöp kutusundakilerin hepsini kalıcı siler; silinen sayıyı döndürür. */
    fun copBosalt(h: Hesap): Int = calis(h) { s ->
        val ad = bul(s, h, Kutu.COP)?.takeIf { !it.equals("INBOX", true) } ?: return@calis 0
        ac(s, ad, true) { f -> val ms = f.messages.toList(); kalicilar(f, ms); ms.size }
    }

    /**
     * Çöpte 30 günü dolanları siler. Sunucu iletinin çöpe ne zaman atıldığını söylemez; bu yüzden her iletinin
     * çöpte ilk görüldüğü gün [gorulen]'de tutulur ve süre oradan sayılır, eski tarihli bir posta hemen silinmez.
     */
    fun copEskiler(h: Hesap, gorulen: Map<Long, Long>, gecerlilik: Long, simdi: Long): Pair<Long, Map<Long, Long>> = calis(h) { s ->
        val ad = bul(s, h, Kutu.COP)?.takeIf { !it.equals("INBOX", true) } ?: return@calis gecerlilik to gorulen
        ac(s, ad, true) { f ->
            val onceki = if (f.uidValidity == gecerlilik) gorulen else emptyMap()
            val ms = f.messages; f.fetch(ms, FetchProfile().apply { add(UIDFolder.FetchProfileItem.UID) })
            val ilk = ms.associateWith { m -> onceki[f.getUID(m)] ?: simdi }
            val eski = ilk.filter { simdi - it.value >= 30L * 86_400_000 }.keys
            val kalan = ilk.filter { it.key !in eski }.entries.associate { f.getUID(it.key) to it.value }
            val v = f.uidValidity
            if (eski.isNotEmpty()) kalicilar(f, eski.toList())
            v to kalan
        }
    }

    private fun cikisOku(m: Message): Cikis? = runCatching {
        val b = m.getHeader("List-Unsubscribe")?.joinToString(",")?.let { MimeUtility.unfold(it) } ?: return null
        val l = Regex("<([^>]+)>").findAll(b).map { it.groupValues[1].trim() }.toList()
        val web = l.firstOrNull { it.startsWith("https://", true) } ?: l.firstOrNull { it.startsWith("http://", true) }
        val posta = l.firstOrNull { it.startsWith("mailto:", true) }
        if (web == null && posta == null) null
        else Cikis(web, posta, web?.startsWith("https://", true) == true && m.getHeader("List-Unsubscribe-Post")?.any { it.contains("One-Click", true) } == true)
    }.getOrNull()

    /** Son [enCok] iletiyi gönderene göre sayar; en çok gönderen en üstte. */
    fun gonderenler(h: Hesap, enCok: Int = 3000): List<Gonderen> = calis(h) { s ->
        ac(s, "INBOX", false) { f ->
            val n = f.messageCount
            if (n <= 0) return@ac emptyList()
            val ms = f.getMessages(maxOf(1, n - enCok + 1), n)
            f.fetch(ms, FetchProfile().apply { add(FetchProfile.Item.ENVELOPE) })
            val grup = ms.mapNotNull { m -> runCatching { m.from?.firstOrNull() as? InternetAddress }.getOrNull()?.takeIf { it.address != null }?.let { it to m } }
                .groupBy { it.first.address.lowercase() }.values.filter { it.size >= 2 }.sortedByDescending { it.size }.take(150)
            val sonlar = grup.map { it.last().second }.toTypedArray()
            if (sonlar.isNotEmpty()) f.fetch(sonlar, FetchProfile().apply { add("List-Unsubscribe"); add("List-Unsubscribe-Post") })
            grup.map { g -> val (a, m) = g.last(); Gonderen(h.id, adres(a), a.address, g.size, (m.receivedDate ?: m.sentDate ?: Date(0)).time, cikisOku(m)) }
        }
    }

    /** Gelen kutusunda tam bu adresten gelen iletiler. Sunucu araması benzer adresleri de bulduğundan adres ayrıca denetlenir. */
    private fun adrestenGelenler(f: IMAPFolder, adres: String): Array<Message> {
        val ms = f.search(FromStringTerm(adres))
        f.fetch(ms, FetchProfile().apply { add(FetchProfile.Item.ENVELOPE) })
        return ms.filter { m -> runCatching { (m.from?.firstOrNull() as? InternetAddress)?.address }.getOrNull().equals(adres, true) }.toTypedArray()
    }

    fun gonderenSay(h: Hesap, adres: String): Int = calis(h) { s -> ac(s, "INBOX", false) { f -> adrestenGelenler(f, adres).size } }

    /** Bu adresten gelenlerin hepsini çöp kutusuna taşır; kalıcı silmez. Taşınan sayıyı döndürür. */
    fun gonderenTemizle(h: Hesap, adres: String): Int = calis(h) { s ->
        val cop = bul(s, h, Kutu.COP) ?: throw MessagingException("Çöp kutusu bulunamadı")
        ac(s, "INBOX", true) { f ->
            val ms = adrestenGelenler(f, adres); val d = s.getFolder(cop)
            // Büyük yığın tek komutta sunucuyu zorlamasın; sondan başa gidilir ki sıra numaraları kaymasın
            ms.toList().chunked(200).reversed().forEach { l -> val a = l.toTypedArray()
                if (s.hasCapability("MOVE")) f.moveMessages(a, d) else { f.copyMessages(a, d); a.forEach { it.setFlag(Flags.Flag.DELETED, true) }; f.expunge(a) } }
            ms.size
        }
    }

    /** Tek istekle ya da e-postayla abonelikten çıkar. Yalnızca site üzerinden çıkılabiliyorsa false döner. */
    fun abonelikBitir(h: Hesap, c: Cikis): Boolean {
        if (c.tekTik) {
            val b = java.net.URL(c.adres).openConnection() as java.net.HttpURLConnection
            try {
                b.requestMethod = "POST"; b.connectTimeout = 15_000; b.readTimeout = 20_000; b.instanceFollowRedirects = false; b.doOutput = true
                b.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                b.outputStream.use { it.write("List-Unsubscribe=One-Click".toByteArray()) }
                if (b.responseCode in 200..399) return true
            } finally { b.disconnect() }
        }
        val p = c.posta?.let { android.net.MailTo.parse(it) } ?: return false
        if (p.to.isNullOrBlank()) return false
        gonder(h, Gonderi(p.to!!, "", "", p.subject ?: "unsubscribe", p.body ?: "unsubscribe", emptyList()))
        return true
    }

    /** Gmail'de etiket ekler; ötekilerde iletiyi klasöre taşır. */
    fun etiketle(h: Hesap, i: Ileti, klasor: String) = calis(h) { s ->
        ac(s, i.klasor, true) { f ->
            val m = f.getMessageByUID(i.uid) ?: return@ac
            val d = s.getFolder(klasor)
            if (h.gmail) f.copyMessages(arrayOf(m), d) else if (s.hasCapability("MOVE")) f.moveMessages(arrayOf(m), d)
            else { f.copyMessages(arrayOf(m), d); m.setFlag(Flags.Flag.DELETED, true); f.expunge(arrayOf(m)); Unit }
        }
    }

    /** Taslağı sunucudaki Taslaklar'a yazar; önceki hâli varsa yenisi yazıldıktan sonra silinir. */
    fun taslakKaydet(h: Hesap, g: Gonderi, eskiKlasor: String, eskiUid: Long) {
        val m = yap(Session.getInstance(Properties()), h, g)
        m.setFlag(Flags.Flag.DRAFT, true); m.setFlag(Flags.Flag.SEEN, true)
        calis(h) { s ->
            var ad = bul(s, h, Kutu.TASLAK)
            if (ad == null) {
                val yeni = s.getFolder("Drafts")
                if (!yeni.exists() && !yeni.create(Folder.HOLDS_MESSAGES)) throw MessagingException("Taslaklar klasörü açılamadı")
                ad = yeni.fullName; klasorler["${h.id}|${Kutu.TASLAK}"] = ad!!
            }
            s.getFolder(ad).appendMessages(arrayOf<Message>(m))
        }
        if (eskiUid > 0) runCatching { taslakSil(h, eskiKlasor, eskiUid) }
    }

    fun taslakSil(h: Hesap, klasor: String, uid: Long) = calis(h) { s ->
        ac(s, klasor, true) { f ->
            val m = f.getMessageByUID(uid) ?: return@ac
            m.setFlag(Flags.Flag.DELETED, true); f.expunge(arrayOf(m)); Unit
        }
    }

    private fun yap(oturum: Session, h: Hesap, g: Gonderi): MimeMessage {
        val m = MimeMessage(oturum)
        m.setFrom(InternetAddress(h.adres, h.ad, "UTF-8"))
        fun coz(s: String) = InternetAddress.parse(s.replace(';', ',').trim().trim(','), false)
        if (g.kime.isNotBlank()) m.setRecipients(Message.RecipientType.TO, coz(g.kime))
        if (g.bilgi.isNotBlank()) m.setRecipients(Message.RecipientType.CC, coz(g.bilgi))
        if (g.gizli.isNotBlank()) m.setRecipients(Message.RecipientType.BCC, coz(g.gizli))
        m.setSubject(g.konu, "UTF-8")
        m.sentDate = Date()
        if (g.yanitId.isNotEmpty()) {
            m.setHeader("In-Reply-To", g.yanitId)
            m.setHeader("References", MimeUtility.fold(12, "${g.referans} ${g.yanitId}".trim()))
        }
        if (g.ekler.isEmpty()) m.setText(g.metin, "UTF-8") else {
            val c = MimeMultipart()
            c.addBodyPart(MimeBodyPart().apply { setText(g.metin, "UTF-8") })
            g.ekler.forEach { f ->
                c.addBodyPart(MimeBodyPart().apply {
                    dataHandler = DataHandler(object : FileDataSource(f) { override fun getContentType() = turBul(f.name) })
                    fileName = MimeUtility.encodeText(f.name, "UTF-8", null); disposition = Part.ATTACHMENT
                })
            }
            m.setContent(c)
        }
        m.saveChanges()
        return m
    }

    fun gonder(h: Hesap, g: Gonderi) {
        val (oturum, tur) = smtp(h)
        val m = yap(oturum, h, g)
        if (m.allRecipients.isNullOrEmpty()) throw javax.mail.internet.AddressException("alıcı yok")
        val t = oturum.getTransport(tur)
        try { t.connect(h.smtp, h.smtpPort, h.adres, sifre(h)); t.sendMessage(m, m.allRecipients) } finally { runCatching { t.close() } }
        // Gmail gönderileni kendisi saklar; ötekilerde Gönderilenler'e biz koyarız. Posta gitti: burada hata olsa da tekrar gönderilmez.
        if (!h.gmail) runCatching {
            calis(h) { s -> bul(s, h, Kutu.GONDERILEN)?.let { ad -> m.setFlag(Flags.Flag.SEEN, true); s.getFolder(ad).appendMessages(arrayOf(m)) } }
        }
    }

    fun turBul(ad: String) = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ad.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"
}

/** Son açılan listeler: internet yokken de son hâli görünsün. Yedeğe girmez. */
object Onbellek {
    private fun dosya(c: Context, h: String, k: Kutu) = File(c.cacheDir, "liste-$h-$k.json")
    fun yaz(c: Context, h: String, k: Kutu, l: List<Ileti>) { runCatching {
        val a = JSONArray()
        l.take(50).forEach { i -> a.put(JSONObject().put("f", i.klasor).put("u", i.uid).put("k", i.kimden).put("a", i.kimdenAdres).put("t", i.kime)
            .put("s", i.konu).put("d", i.tarih).put("o", i.okundu).put("y", i.yildiz).put("e", i.ek)) }
        dosya(c, h, k).writeText(a.toString())
    } }
    fun oku(c: Context, h: String, k: Kutu): List<Ileti> = runCatching {
        val a = JSONArray(dosya(c, h, k).readText())
        (0 until a.length()).map { a.getJSONObject(it) }.map { o -> Ileti(h, o.getString("f"), o.getLong("u"), o.getString("k"), o.getString("a"), o.getString("t"),
            o.getString("s"), o.getLong("d"), o.getBoolean("o"), o.getBoolean("y"), o.getBoolean("e")) }
    }.getOrDefault(emptyList())
    fun sil(c: Context, h: String) = Kutu.entries.forEach { dosya(c, h, it).delete() }
}
