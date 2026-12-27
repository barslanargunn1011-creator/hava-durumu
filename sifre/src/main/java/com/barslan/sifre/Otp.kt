package com.barslan.sifre

import java.io.ByteArrayOutputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** İki adımlı giriş kodu (TOTP, RFC 6238). Hesapta [uri] biçiminde, kasayla birlikte şifreli saklanır. */
class Otp(val secret: ByteArray, val algo: String = "SHA1", val digits: Int = 6, val period: Int = 30, val issuer: String = "", val name: String = "") {
    fun code(now: Long = System.currentTimeMillis()): String {
        val t = now / 1000 / period
        val h = Mac.getInstance("Hmac$algo").run { init(SecretKeySpec(secret, "RAW")); doFinal(ByteArray(8) { (t shr (56 - 8 * it)).toByte() }) }
        val o = h.last().toInt() and 15
        val n = ((h[o].toInt() and 127) shl 24) or ((h[o + 1].toInt() and 255) shl 16) or ((h[o + 2].toInt() and 255) shl 8) or (h[o + 3].toInt() and 255)
        var m = 1; repeat(digits) { m *= 10 }
        return (n % m).toString().padStart(digits, '0')
    }
    /** Kodun değişmesine kalan süre (ms). */
    fun left(now: Long = System.currentTimeMillis()) = period * 1000L - now % (period * 1000L)

    fun uri(): String {
        fun q(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        return "otpauth://totp/" + q(if (issuer.isEmpty()) name else "$issuer:$name") + "?secret=" + b32(secret) + "&algorithm=$algo&digits=$digits&period=$period" + if (issuer.isEmpty()) "" else "&issuer=" + q(issuer)
    }

    class Bad(m: String) : Exception(m)
    /** Bir kareden okunanlar. [atlanan]: sayaçlı (HOTP) kodlar; [parca]/[toplam]: Google Authenticator birden çok kareye böldüyse. */
    class Okunan(val kodlar: List<Otp>, val atlanan: Int = 0, val parca: Int = 1, val toplam: Int = 1)

    companion object {
        private const val ABC = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        fun b32(b: ByteArray): String { val s = StringBuilder(); var v = 0; var n = 0; for (x in b) { v = (v shl 8) or (x.toInt() and 255); n += 8; while (n >= 5) { s.append(ABC[(v shr (n - 5)) and 31]); n -= 5 }; v = v and ((1 shl n) - 1) }; if (n > 0) s.append(ABC[(v shl (5 - n)) and 31]); return s.toString() }
        fun un32(t: String): ByteArray {
            val s = t.uppercase(java.util.Locale.ROOT).filter { !it.isWhitespace() && it != '-' }.trimEnd('=')
            if (s.isEmpty()) throw Bad("Anahtar boş")
            val o = ByteArrayOutputStream(); var v = 0; var n = 0
            for (c in s) { val i = ABC.indexOf(c); if (i < 0) throw Bad("Anahtarda geçersiz karakter var: $c"); v = (v shl 5) or i; n += 5; if (n >= 8) { o.write((v shr (n - 8)) and 255); n -= 8 }; v = v and ((1 shl n) - 1) }
            return o.toByteArray().also { if (it.size < 5) throw Bad("Anahtar çok kısa") }
        }
        private fun dec(s: String) = runCatching { URLDecoder.decode(s.replace("+", "%2B"), "UTF-8") }.getOrDefault(s)

        /** Kasadaki kayıttan; bozuksa null. */
        fun of(uri: String): Otp? = if (uri.isEmpty()) null else runCatching { oku(uri).kodlar.first() }.getOrNull()

        /** Karekod içeriği, bağlantı ya da elle yazılan anahtar. */
        fun oku(t0: String): Okunan {
            val t = t0.trim()
            if (t.startsWith("otpauth-migration://", true)) return aktarim(t)
            if (!t.startsWith("otpauth://", true)) { if ("://" in t) throw Bad("Bu karekod iki adımlı giriş kodu değil"); return Okunan(listOf(Otp(un32(t)))) }
            val r = t.substring(10); val tur = r.substringBefore('/').lowercase(java.util.Locale.ROOT)
            if (tur == "hotp") throw Bad("Sayaçlı (HOTP) kodlar desteklenmiyor")
            if (tur != "totp") throw Bad("Bu karekod iki adımlı giriş kodu değil")
            val p = r.substringAfter('?', "").split('&').filter { '=' in it }.associate { it.substringBefore('=').lowercase(java.util.Locale.ROOT) to dec(it.substringAfter('=')) }
            val ad = dec(r.substringAfter('/', "").substringBefore('?')); val iki = ':' in ad
            val alg = p["algorithm"].orEmpty().uppercase(java.util.Locale.ROOT).replace("-", "").removePrefix("HMAC").ifEmpty { "SHA1" }
            if (alg !in setOf("SHA1", "SHA256", "SHA512")) throw Bad("Bilinmeyen kod türü: $alg")
            val d = p["digits"]?.toIntOrNull() ?: 6; val s = p["period"]?.toIntOrNull() ?: 30
            if (d !in 6..8 || s !in 5..300) throw Bad("Karekoddaki ayarlar geçersiz")
            return Okunan(listOf(Otp(un32(p["secret"] ?: throw Bad("Karekodda anahtar yok")), alg, d, s, p["issuer"]?.trim().orEmpty().ifEmpty { if (iki) ad.substringBefore(':').trim() else "" }, (if (iki) ad.substringAfter(':') else ad).trim())))
        }

        // ---- Google Authenticator'ın "Hesapları aktar" karesi (protobuf) ----
        private class Pb(val b: ByteArray) {
            var i = 0
            fun sayi(): Long { var r = 0L; var s = 0; while (true) { val x = b[i++].toInt(); r = r or ((x and 127).toLong() shl s); if (x and 128 == 0) return r; s += 7; if (s > 63) throw Bad("Karekod okunamadı") } }
            fun parca(): ByteArray { val n = sayi().toInt(); if (n < 0 || n > b.size - i) throw Bad("Karekod okunamadı"); return b.copyOfRange(i, i + n).also { i += n } }
            fun gez(f: (Int, Long, ByteArray?) -> Unit) { while (i < b.size) { val k = sayi().toInt(); when (k and 7) { 0 -> f(k shr 3, sayi(), null); 2 -> f(k shr 3, 0, parca()); 1 -> i += 8; 5 -> i += 4; else -> throw Bad("Karekod okunamadı") } } }
        }
        private fun aktarim(t: String): Okunan {
            val d = t.substringAfter('?', "").split('&').firstOrNull { it.startsWith("data=") } ?: throw Bad("Karekod okunamadı")
            val l = ArrayList<Otp>(); var atla = 0; var top = 1; var no = 0
            try {
                Pb(Base64.getDecoder().decode(dec(d.substring(5)).replace('-', '+').replace('_', '/').trimEnd('='))).gez { a, v, b ->
                    when (a) {
                        1 -> if (b != null) {
                            var s = ByteArray(0); var ad = ""; var kim = ""; var al = 1; var h = 1; var tur = 0
                            Pb(b).gez { x, y, z -> when (x) { 1 -> s = z ?: s; 2 -> ad = String(z ?: s0); 3 -> kim = String(z ?: s0); 4 -> al = y.toInt(); 5 -> h = y.toInt(); 6 -> tur = y.toInt() } }
                            if (tur == 1 || al > 3 || s.isEmpty()) atla++ else {
                                if (kim.isEmpty() && ':' in ad) kim = ad.substringBefore(':')
                                l += Otp(s, when (al) { 2 -> "SHA256"; 3 -> "SHA512"; else -> "SHA1" }, if (h == 2) 8 else 6, 30, kim.trim(), ad.removePrefix("$kim:").trim())
                            }
                        }
                        3 -> top = v.toInt().coerceIn(1, 100)
                        4 -> no = v.toInt()
                    }
                }
            } catch (e: Bad) { throw e } catch (e: Exception) { throw Bad("Karekod okunamadı") }
            if (l.isEmpty()) throw Bad(if (atla > 0) "Karedeki kodlar sayaçlı (HOTP), desteklenmiyor" else "Karede kod yok")
            return Okunan(l, atla, no + 1, top)
        }
        private val s0 = ByteArray(0)

        /**
         * Kodları hesaplara yerleştirir: aynı kullanıcı adı ve aynı site/ad varsa o hesaba, yoksa yeni kayda.
         * Başka bir kodu olan hesabın üstüne yazmaz. Dönen: liste, hesaba eklenen, yeni kayıt olan, zaten var olan.
         */
        fun yerlestir(have: List<Entry>, kodlar: List<Otp>, newId: () -> String, now: Long): Yer {
            val l = have.toMutableList(); val eski = ArrayList<String>(); val yeni = ArrayList<String>(); var var_ = 0
            fun sade(s: String) = s.lowercase(java.util.Locale.ROOT).filter { it.isLetterOrDigit() }
            for (k in kodlar) {
                if (l.any { of(it.otp)?.secret?.contentEquals(k.secret) == true }) { var_++; continue }
                val kim = sade(k.issuer)
                val i = if (kim.isEmpty() || k.name.isEmpty()) -1 else l.indices.filter { l[it].otp.isEmpty() && l[it].user.equals(k.name, true) && (sade(l[it].title) == kim || sade(Site.base(l[it].host).substringBefore('.')) == kim || sade(l[it].host) == kim) }.singleOrNull() ?: -1
                if (i >= 0) { l[i] = l[i].copy(otp = k.uri(), time = now); eski += l[i].title }
                else { val ad = k.issuer.ifEmpty { k.name.ifEmpty { "Adsız kod" } }; l += Entry(newId(), ad, k.name, "", time = now, otp = k.uri()); yeni += ad }
            }
            return Yer(l, eski, yeni, var_)
        }
    }
    class Yer(val liste: List<Entry>, val eklenen: List<String>, val yeni: List<String>, val zaten: Int)
}
