package com.barslan.mesajlar

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * MMS (fotoğraflı mesaj): okuma, fotoğraf gönderme ve gelen MMS'i indirme.
 * Kütüphane kullanılmadan, MMS'in ikili (WAP/WSP) biçimi burada yazılır ve okunur.
 * Not: operatöre göre (APN ayarları) çalışmayabilir; telefonda mobil veri açık olmalı.
 */
object Mms {
    private const val AUTH = "com.barslan.mesajlar.mms"

    // ---------------- Okuma (telefondaki MMS kayıtları) ----------------

    data class Part(val type: String, val text: String?, val uri: Uri?)

    private fun parts(c: Context, mmsId: Long): List<Part> {
        val out = mutableListOf<Part>()
        runCatching {
            c.contentResolver.query(Uri.parse("content://mms/$mmsId/part"), arrayOf("_id", "ct", "text"), null, null, null)?.use { cur ->
                while (cur.moveToNext()) {
                    val ct = cur.getString(1).orEmpty()
                    if (ct == "application/smil") continue
                    out += Part(ct, cur.getString(2), if (ct.startsWith("image/")) Uri.parse("content://mms/part/${cur.getLong(0)}") else null)
                }
            }
        }
        return out
    }

    /** Bir sohbetteki MMS'ler; kimlikler SMS ile çakışmasın diye eksi işaretli. */
    fun messages(c: Context, threadId: Long): List<Msg> {
        val list = mutableListOf<Msg>()
        runCatching {
            c.contentResolver.query(Telephony.Mms.CONTENT_URI, arrayOf("_id", "date", "msg_box"), "thread_id=?", arrayOf(threadId.toString()), null)?.use { cur ->
                while (cur.moveToNext()) {
                    val id = cur.getLong(0)
                    val p = parts(c, id)
                    val text = p.mapNotNull { it.text }.joinToString("\n").trim()
                    val img = p.firstOrNull { it.uri != null }?.uri
                    val box = cur.getInt(2)
                    list += Msg(-id, text, cur.getLong(1) * 1000, box != Telephony.Mms.MESSAGE_BOX_INBOX, box == Telephony.Mms.MESSAGE_BOX_FAILED, img)
                }
            }
        }
        return list
    }

    /** Sohbet listesi için: her sohbetin son MMS'i (yalnızca MMS olan sohbetler de görünsün). */
    fun latest(c: Context): Map<Long, Triple<Long, String, Boolean>> {
        val out = HashMap<Long, Triple<Long, String, Boolean>>()
        runCatching {
            c.contentResolver.query(Telephony.Mms.CONTENT_URI, arrayOf("_id", "thread_id", "date", "read", "msg_box"), null, null, "date DESC")?.use { cur ->
                while (cur.moveToNext()) {
                    val t = cur.getLong(1)
                    if (t in out) continue
                    val text = parts(c, cur.getLong(0)).let { p -> p.mapNotNull { it.text }.firstOrNull()?.takeIf { it.isNotBlank() } ?: if (p.any { it.uri != null }) "Fotoğraf" else "MMS" }
                    out[t] = Triple(cur.getLong(2) * 1000, text, cur.getInt(3) == 0 && cur.getInt(4) == Telephony.Mms.MESSAGE_BOX_INBOX)
                }
            }
        }
        return out
    }

    fun address(c: Context, threadId: Long): String? = runCatching {
        val id = c.contentResolver.query(Telephony.Mms.CONTENT_URI, arrayOf("_id"), "thread_id=?", arrayOf(threadId.toString()), "date DESC")
            ?.use { if (it.moveToFirst()) it.getLong(0) else null } ?: return null
        c.contentResolver.query(Uri.parse("content://mms/$id/addr"), arrayOf("address", "type"), null, null, null)?.use { cur ->
            var any: String? = null
            while (cur.moveToNext()) {
                val a = cur.getString(0).orEmpty()
                if (a.isBlank() || a == "insert-address-token") continue
                if (cur.getInt(1) == 137) return a // gönderen
                any = a
            }
            any
        }
    }.getOrNull()

    fun markRead(c: Context, threadId: Long) {
        runCatching { c.contentResolver.update(Telephony.Mms.CONTENT_URI, ContentValues().apply { put("read", 1) }, "thread_id=? AND read=0", arrayOf(threadId.toString())) }
    }

    // ---------------- Gönderme ----------------

    /** Fotoğrafı küçültüp (≈300 KB) JPEG yapar. */
    private fun jpeg(c: Context, uri: Uri): ByteArray? = runCatching {
        val src = c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
        var w = src.width; var h = src.height
        val max = 1280
        if (w > max || h > max) { val k = max.toFloat() / maxOf(w, h); w = (w * k).toInt(); h = (h * k).toInt() }
        val bmp = Bitmap.createScaledBitmap(src, w, h, true)
        var q = 85
        var bytes: ByteArray
        do {
            bytes = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, q, it) }.toByteArray()
            q -= 10
        } while (bytes.size > 300_000 && q > 20)
        bytes
    }.getOrNull()

    fun send(c: Context, address: String, text: String, image: Uri): Boolean {
        val img = jpeg(c, image) ?: return false
        val pdu = Pdu.sendReq(address, text, img)
        val dir = File(c.cacheDir, "mms").apply { mkdirs() }
        val f = File(dir, "send_${System.currentTimeMillis()}.pdu").apply { writeBytes(pdu) }
        val uri = FileProvider.getUriForFile(c, AUTH, f)
        val row = persist(c, address, text, img, Telephony.Mms.MESSAGE_BOX_OUTBOX)
        val sent = PendingIntent.getBroadcast(c, (System.nanoTime() % Int.MAX_VALUE).toInt(),
            Intent(c, MmsSentReceiver::class.java).setData(row ?: Uri.EMPTY).putExtra("file", f.path), PendingIntent.FLAG_MUTABLE)
        runCatching { c.grantUriPermission("com.android.phone", uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        return runCatching { smsManager(c).sendMultimediaMessage(c, uri, null, null, sent); changes.intValue++ }.isSuccess
    }

    private fun smsManager(c: Context): SmsManager =
        if (android.os.Build.VERSION.SDK_INT >= 31) c.getSystemService(SmsManager::class.java) else @Suppress("DEPRECATION") SmsManager.getDefault()

    /** Varsayılan SMS uygulaması MMS'i telefonun kayıtlarına kendisi yazar. */
    fun persist(c: Context, address: String, text: String, img: ByteArray?, box: Int, read: Boolean = true): Uri? = runCatching {
        val thread = threadFor(c, address)
        val row = c.contentResolver.insert(Telephony.Mms.CONTENT_URI, ContentValues().apply {
            put("thread_id", thread); put("date", System.currentTimeMillis() / 1000); put("msg_box", box)
            put("read", if (read) 1 else 0); put("seen", 1); put("m_type", if (box == Telephony.Mms.MESSAGE_BOX_INBOX) 132 else 128)
            put("ct_t", "application/vnd.wap.multipart.related"); put("v", 18)
        }) ?: return null
        val id = row.lastPathSegment!!
        if (text.isNotBlank()) c.contentResolver.insert(Uri.parse("content://mms/$id/part"), ContentValues().apply {
            put("mid", id); put("ct", "text/plain"); put("chset", 106); put("text", text); put("cid", "<text>"); put("cl", "text.txt")
        })
        if (img != null) c.contentResolver.insert(Uri.parse("content://mms/$id/part"), ContentValues().apply {
            put("mid", id); put("ct", "image/jpeg"); put("cid", "<image>"); put("cl", "image.jpg")
        })?.let { part -> c.contentResolver.openOutputStream(part)?.use { it.write(img) } }
        c.contentResolver.insert(Uri.parse("content://mms/$id/addr"), ContentValues().apply {
            put("msg_id", id); put("address", address); put("type", if (box == Telephony.Mms.MESSAGE_BOX_INBOX) 137 else 151); put("charset", 106)
        })
        row
    }.getOrNull()

    // ---------------- Alma ----------------

    fun download(c: Context, notification: ByteArray) {
        val n = Pdu.parseNotification(notification) ?: return
        val dir = File(c.cacheDir, "mms").apply { mkdirs() }
        val f = File(dir, "recv_${System.currentTimeMillis()}.pdu").apply { createNewFile() }
        val uri = FileProvider.getUriForFile(c, AUTH, f)
        runCatching { c.grantUriPermission("com.android.phone", uri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        val done = PendingIntent.getBroadcast(c, (System.nanoTime() % Int.MAX_VALUE).toInt(),
            Intent(c, MmsDownloadedReceiver::class.java).putExtra("file", f.path).putExtra("from", n.from), PendingIntent.FLAG_MUTABLE)
        runCatching { smsManager(c).downloadMultimediaMessage(c, n.location, uri, null, done) }
    }

    fun onDownloaded(c: Context, file: File, fromHint: String) {
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return
        file.delete()
        val r = Pdu.parseRetrieve(bytes) ?: return
        val from = r.from.ifBlank { fromHint }
        val text = r.parts.filter { it.first.startsWith("text/plain") }.joinToString("\n") { String(it.second, Charsets.UTF_8) }.trim()
        val img = r.parts.firstOrNull { it.first.startsWith("image/") }?.second
        persist(c, from, text, img, Telephony.Mms.MESSAGE_BOX_INBOX, read = false)
        changes.intValue++
        runCatching { refreshSmsWidgets(c) }
        notifyIncoming(c, from, text.ifBlank { "Fotoğraf" })
    }
}

class MmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        intent.getStringExtra("file")?.let { File(it).delete() }
        val row = intent.data?.takeIf { it != Uri.EMPTY } ?: return
        val box = if (resultCode == android.app.Activity.RESULT_OK) Telephony.Mms.MESSAGE_BOX_SENT else Telephony.Mms.MESSAGE_BOX_FAILED
        runCatching { c.contentResolver.update(row, ContentValues().apply { put("msg_box", box) }, null, null) }
        changes.intValue++
    }
}

class MmsDownloadedReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val path = intent.getStringExtra("file") ?: return
        val pending = goAsync()
        Thread { try { Mms.onDownloaded(c, File(path), intent.getStringExtra("from").orEmpty()) } finally { pending.finish() } }.start()
    }
}

/** MMS'in ikili biçimi (OMA MMS Encapsulation + WAP WSP). Yalnızca gereken alanlar. */
object Pdu {
    // ---- yazma ----
    private class W { val o = ByteArrayOutputStream()
        fun b(v: Int) = o.write(v)
        fun text(s: String) { o.write(s.toByteArray(Charsets.UTF_8)); o.write(0) }
        fun uintvar(v0: Long) { var v = v0; val st = ArrayList<Int>(); st.add((v and 0x7F).toInt()); v = v shr 7
            while (v > 0) { st.add(((v and 0x7F) or 0x80).toInt()); v = v shr 7 }; st.reversed().forEach { o.write(it) } }
        fun bytes(a: ByteArray) = o.write(a)
        fun valueLength(n: Int) { if (n < 31) o.write(n) else { o.write(31); uintvar(n.toLong()) } }
    }

    fun sendReq(to: String, text: String, jpeg: ByteArray): ByteArray {
        val w = W()
        w.b(0x8C); w.b(0x80)                                  // Message-Type: m-send-req
        w.b(0x98); w.text("T" + System.currentTimeMillis())   // Transaction-Id
        w.b(0x8D); w.b(0x92)                                  // MMS-Version 1.2
        w.b(0x89); w.b(1); w.b(0x81)                          // From: insert-address-token
        w.b(0x97); w.text(to.filter { it.isDigit() || it == '+' } + "/TYPE=PLMN") // To
        // Content-Type: application/vnd.wap.multipart.mixed (0xA3) — SMIL gerekmez
        w.b(0x84); w.b(0xA3)
        // Gövde: çok parçalı
        val parts = mutableListOf<Pair<ByteArray, ByteArray>>()
        fun header(ct: String, name: String, extra: Int? = null): ByteArray {
            val h = W()
            val ctW = W(); ctW.text(ct); if (extra != null) { ctW.b(0x81); ctW.b(extra) } // charset utf-8
            val ctb = ctW.o.toByteArray()
            h.valueLength(ctb.size); h.bytes(ctb)
            h.b(0x8E); h.text(name)                            // Content-Location
            h.b(0xC0); h.text("<$name>")                       // Content-ID (well-known 0x40)
            return h.o.toByteArray()
        }
        if (text.isNotBlank()) parts += header("text/plain", "text.txt", 0xEA) to text.toByteArray(Charsets.UTF_8)
        parts += header("image/jpeg", "image.jpg") to jpeg
        w.uintvar(parts.size.toLong())
        parts.forEach { (h, d) -> w.uintvar(h.size.toLong()); w.uintvar(d.size.toLong()); w.bytes(h); w.bytes(d) }
        return w.o.toByteArray()
    }

    // ---- okuma ----
    private class R(val a: ByteArray, var i: Int = 0) {
        fun more() = i < a.size
        fun u8() = a[i++].toInt() and 0xFF
        fun peek() = a[i].toInt() and 0xFF
        fun uintvar(): Long { var v = 0L; while (true) { val b = u8(); v = (v shl 7) or (b and 0x7F).toLong(); if (b and 0x80 == 0) return v } }
        fun text(): String { val s = i; while (i < a.size && a[i].toInt() != 0) i++; val t = String(a, s, i - s, Charsets.UTF_8); if (i < a.size) i++; return t.removePrefix("\"") }
        fun valueLength(): Int { val b = u8(); return if (b < 31) b else if (b == 31) uintvar().toInt() else { i--; -1 } }
        /** Bir başlık değerini atlar ya da metin olarak döndürür. */
        fun value(): String {
            val b = peek()
            return when {
                b >= 0x80 -> { u8(); (b and 0x7F).toString() }        // kısa tamsayı
                b <= 30 -> { val n = u8(); val s = i; i += n; String(a, s, n, Charsets.ISO_8859_1) } // uzunluklu
                b == 31 -> { u8(); val n = uintvar().toInt(); val s = i; i += n; String(a, s, n, Charsets.ISO_8859_1) }
                else -> text()
            }
        }
        /** Kodlanmış metin (From/To): uzunluk + charset + metin olabilir. */
        fun encodedString(): String {
            val b = peek()
            return if (b <= 31) { val n = valueLength(); val end = i + n
                if (peek() >= 0x80) u8() // charset
                val s = text(); i = end; s } else text()
        }
    }

    data class Notification(val location: String, val from: String)
    data class Retrieve(val from: String, val parts: List<Pair<String, ByteArray>>)

    private fun cleanAddr(s: String) = s.substringBefore("/TYPE").trim()

    fun parseNotification(a: ByteArray): Notification? = runCatching {
        val r = R(a); var loc = ""; var from = ""
        while (r.more()) {
            when (r.u8()) {
                0x83 -> loc = r.text()
                0x89 -> { val n = r.valueLength(); val end = r.i + n
                    if (r.peek() == 0x80) { r.u8(); from = cleanAddr(r.encodedString()) }; r.i = end }
                else -> r.value()
            }
        }
        if (loc.isBlank()) null else Notification(loc, from)
    }.getOrNull()

    fun parseRetrieve(a: ByteArray): Retrieve? = runCatching {
        val r = R(a); var from = ""
        // Başlıklar: Content-Type (0x84) gelene kadar
        while (r.more()) {
            val h = r.u8()
            when (h) {
                0x89 -> { val n = r.valueLength(); val end = r.i + n
                    if (r.peek() == 0x80) { r.u8(); from = cleanAddr(r.encodedString()) }; r.i = end }
                0x84 -> { // içerik türü: değeri atla, sonra gövde başlar
                    val b = r.peek()
                    if (b <= 31) { val n = r.valueLength(); r.i += n } else if (b >= 0x80) r.u8() else r.text()
                    break
                }
                else -> r.value()
            }
        }
        val parts = mutableListOf<Pair<String, ByteArray>>()
        val count = r.uintvar().toInt()
        repeat(count) {
            val hl = r.uintvar().toInt(); val dl = r.uintvar().toInt()
            val hs = r.i
            // İçerik türü: kısa tamsayı, metin ya da uzunluklu
            val ct = run {
                val b = r.peek()
                when {
                    b >= 0x80 -> when (r.u8() and 0x7F) { 0x03 -> "text/plain"; 0x1D -> "image/gif"; 0x1E -> "image/jpeg"; 0x20 -> "image/png"; else -> "application/octet-stream" }
                    b <= 31 -> { val n = r.valueLength(); val end = r.i + n
                        val t = if (r.peek() >= 0x80) when (r.u8() and 0x7F) { 0x03 -> "text/plain"; 0x1D -> "image/gif"; 0x1E -> "image/jpeg"; 0x20 -> "image/png"; else -> "application/octet-stream" } else r.text()
                        r.i = end; t }
                    else -> r.text()
                }
            }
            r.i = hs + hl
            parts += ct.lowercase() to a.copyOfRange(r.i, r.i + dl)
            r.i += dl
        }
        Retrieve(from, parts)
    }.getOrNull()
}
