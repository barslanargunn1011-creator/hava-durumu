package com.barslan.kumanda

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager

/*
 * Android TV Remote v2: Google TV uygulamasının da kullandığı, TV'lerde hazır gelen kumanda servisi.
 * TV'ye uygulama kurmak gerekmez. 6467 eşleştirme, 6466 kumanda; ikisi de istemci sertifikalı TLS.
 * İleti numaraları için kaynak: https://github.com/tronikos/androidtvremote2 (Apache 2.0)
 */

// ---------- Protobuf (yalnızca gereken kadarı) ----------
class Pb {
    private val o = ByteArrayOutputStream()
    private fun varint(v: Long) { var x = v; while (x and 0x7FL.inv() != 0L) { o.write(((x and 0x7F) or 0x80).toInt()); x = x ushr 7 }; o.write(x.toInt()) }
    fun int(f: Int, v: Int) = apply { varint((f shl 3).toLong()); varint(v.toLong()) }
    fun bytes(f: Int, b: ByteArray) = apply { varint((f shl 3 or 2).toLong()); varint(b.size.toLong()); o.write(b) }
    fun str(f: Int, s: String) = bytes(f, s.toByteArray())
    fun msg(f: Int, b: Pb.() -> Unit) = bytes(f, Pb().apply(b).done())
    fun done(): ByteArray = o.toByteArray()
    /** Başında uzunluğuyla. */
    fun framed(): ByteArray { val b = done(); return Pb().apply { varint(b.size.toLong()); o.write(b) }.done() }
}

class Msg(b: ByteArray) {
    private val ints = HashMap<Int, Long>()
    private val blobs = HashMap<Int, ByteArray>()
    init {
        var i = 0
        fun varint(): Long { var r = 0L; var s = 0; while (true) { val x = b[i++].toInt(); r = r or ((x and 0x7F).toLong() shl s); if (x and 0x80 == 0) return r; s += 7; if (s > 63) throw IOException("varint") } }
        try {
            while (i < b.size) {
                val tag = varint().toInt(); val f = tag ushr 3
                when (tag and 7) {
                    0 -> ints[f] = varint()
                    1 -> i += 8
                    2 -> { val n = varint().toInt(); if (n < 0 || n > b.size - i) throw IOException("uzunluk"); blobs[f] = b.copyOfRange(i, i + n); i += n }
                    5 -> i += 4
                    else -> throw IOException("tür")
                }
            }
        } catch (e: IndexOutOfBoundsException) { throw IOException("eksik ileti") }
    }
    fun has(f: Int) = f in ints || f in blobs
    fun int(f: Int) = ints[f]?.toInt() ?: 0
    fun str(f: Int) = blobs[f]?.toString(Charsets.UTF_8).orEmpty()
    fun msg(f: Int) = blobs[f]?.let { Msg(it) }

    companion object {
        fun read(s: InputStream): Msg {
            var n = 0; var sh = 0
            while (true) { val x = s.read(); if (x < 0) throw IOException("Bağlantı kapandı"); n = n or ((x and 0x7F) shl sh); if (x and 0x80 == 0) break; sh += 7; if (sh > 28) throw IOException("uzunluk") }
            if (n < 0 || n > 4_000_000) throw IOException("uzunluk")
            val b = ByteArray(n); var got = 0
            while (got < n) { val r = s.read(b, got, n - got); if (r < 0) throw IOException("Bağlantı kapandı"); got += r }
            return Msg(b)
        }
    }
}

// ---------- Bu telefonun kimliği (kendinden imzalı sertifika) ----------
class Identity(val key: PrivateKey, val cert: X509Certificate) {
    companion object {
        fun load(dir: File): Identity {
            val kf = File(dir, "kimlik.key"); val cf = File(dir, "kimlik.crt")
            if (kf.exists() && cf.exists()) runCatching {
                return Identity(KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(kf.readBytes())), parse(cf.readBytes()))
            }
            val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            val der = selfSigned(kp.public, kp.private)
            val cert = parse(der)
            kf.writeBytes(kp.private.encoded); cf.writeBytes(der)
            return Identity(kp.private, cert)
        }

        private fun parse(b: ByteArray) = CertificateFactory.getInstance("X.509").generateCertificate(b.inputStream()) as X509Certificate

        private fun tlv(tag: Int, vararg parts: ByteArray): ByteArray {
            val body = parts.fold(ByteArray(0)) { a, x -> a + x }
            val n = body.size
            val len = when { n < 128 -> byteArrayOf(n.toByte()); n < 256 -> byteArrayOf(0x81.toByte(), n.toByte()); else -> byteArrayOf(0x82.toByte(), (n shr 8).toByte(), n.toByte()) }
            return byteArrayOf(tag.toByte()) + len + body
        }

        private fun selfSigned(pub: PublicKey, priv: PrivateKey): ByteArray {
            val alg = tlv(0x30, tlv(0x06, byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 1, 1, 11)), tlv(0x05))
            val name = tlv(0x30, tlv(0x31, tlv(0x30, tlv(0x06, byteArrayOf(0x55, 4, 3)), tlv(0x0C, "TV Kumandasi".toByteArray()))))
            fun time(t: Long) = tlv(0x17, SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(t)).toByteArray())
            val now = System.currentTimeMillis(); val day = 86_400_000L
            val serial = BigInteger(63, SecureRandom()).add(BigInteger.ONE)
            val tbs = tlv(0x30, tlv(0xA0, tlv(0x02, byteArrayOf(2))), tlv(0x02, serial.toByteArray()), alg, name, tlv(0x30, time(now - 30 * day), time(now + 20 * 365 * day)), name, pub.encoded)
            val sig = Signature.getInstance("SHA256withRSA").apply { initSign(priv); update(tbs) }.sign()
            return tlv(0x30, tbs, alg, tlv(0x03, byteArrayOf(0), sig))
        }
    }

    fun connect(host: String, port: Int, timeout: Int = 6000): SSLSocket {
        val km = object : X509ExtendedKeyManager() {
            override fun chooseClientAlias(t: Array<out String>?, i: Array<out Principal>?, s: Socket?) = "tv"
            override fun chooseEngineClientAlias(t: Array<out String>?, i: Array<out Principal>?, e: SSLEngine?) = "tv"
            override fun getClientAliases(t: String?, i: Array<out Principal>?) = arrayOf("tv")
            override fun getServerAliases(t: String?, i: Array<out Principal>?): Array<String>? = null
            override fun chooseServerAlias(t: String?, i: Array<out Principal>?, s: Socket?): String? = null
            override fun getCertificateChain(a: String?) = arrayOf(cert)
            override fun getPrivateKey(a: String?) = key
        }
        // TV'ler kendinden imzalı sertifika kullanır. Kimlik doğrulaması eşleştirme koduyla ve kaydedilen parmak iziyle yapılır.
        val tm = object : X509TrustManager {
            override fun checkClientTrusted(c: Array<out X509Certificate>?, a: String?) {}
            override fun checkServerTrusted(c: Array<out X509Certificate>?, a: String?) {}
            override fun getAcceptedIssuers() = arrayOf<X509Certificate>()
        }
        val raw = Socket()
        try {
            raw.connect(InetSocketAddress(host, port), timeout)
            raw.soTimeout = 15_000; raw.tcpNoDelay = true
            val s = SSLContext.getInstance("TLS").apply { init(arrayOf(km), arrayOf(tm), null) }.socketFactory.createSocket(raw, host, port, true) as SSLSocket
            s.startHandshake()
            return s
        } catch (e: Exception) { runCatching { raw.close() }; throw e }
    }
}

fun peerCert(s: SSLSocket) = s.session.peerCertificates[0] as X509Certificate
fun fingerprint(c: X509Certificate) = MessageDigest.getInstance("SHA-256").digest(c.encoded).joinToString("") { "%02x".format(it) }

// ---------- Eşleştirme ----------
class WrongCode : IOException("Kod yanlış")

class Pairing(private val id: Identity, host: String, private val client: String, port: Int = 6467) {
    private val s = id.connect(host, port)
    /** Eşleşilen TV'nin sertifikası. */
    val tv = peerCert(s)

    private fun send(f: Int, b: Pb.() -> Unit) { s.outputStream.write(Pb().int(1, 2).int(2, 200).msg(f, b).framed()); s.outputStream.flush() }
    private fun expect(f: Int): Msg {
        val m = Msg.read(s.inputStream)
        if (m.int(2) == 402) throw WrongCode()
        if (m.int(2) != 200 || !m.has(f)) throw IOException("TV eşleştirmeyi kabul etmedi (${m.int(2)})")
        return m
    }

    /** Dönünce TV ekranında 6 haneli kod görünür. */
    fun start() {
        send(10) { str(1, "atvremote"); str(2, client) }; expect(11)
        send(20) { msg(1) { int(1, 3); int(2, 6) }; int(3, 1) }; expect(20)
        send(30) { msg(1) { int(1, 3); int(2, 6) }; int(2, 1) }; expect(31)
    }

    fun finish(code: String) {
        val c = code.trim().uppercase(Locale.ROOT)
        if (!Regex("[0-9A-F]{6}").matches(c)) throw WrongCode()
        val b = ByteArray(3) { c.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        val h = secret(id.cert.publicKey as RSAPublicKey, tv.publicKey as RSAPublicKey, b[1], b[2])
        if (h[0] != b[0]) throw WrongCode()
        send(40) { bytes(1, h) }; expect(41)
    }

    fun close() { runCatching { s.close() } }

    companion object {
        private fun raw(i: BigInteger) = i.toByteArray().let { if (it.size > 1 && it[0] == 0.toByte()) it.copyOfRange(1, it.size) else it }
        fun secret(c: RSAPublicKey, t: RSAPublicKey, b1: Byte, b2: Byte): ByteArray = MessageDigest.getInstance("SHA-256").run {
            update(raw(c.modulus)); update(raw(c.publicExponent)); update(raw(t.modulus)); update(raw(t.publicExponent)); update(b1); update(b2); digest()
        }
    }
}

// ---------- Kumanda bağlantısı ----------
interface RemoteListener {
    fun ready(on: Boolean)
    fun app(pkg: String)
    fun volume(level: Int, max: Int, muted: Boolean)
}

class RemoteLink(id: Identity, host: String, private val l: RemoteListener, port: Int = 6466, timeout: Int = 6000) {
    private val s = id.connect(host, port, timeout)
    val fingerprint = fingerprint(peerCert(s))
    private var ime = 0
    private var field = 0
    private var fromInject = false
    private var features = FEATURES

    private fun send(p: Pb) = synchronized(this) { s.outputStream.write(p.framed()); s.outputStream.flush() }

    /** Bağlantı kopana kadar dinler; kopunca IOException. TV birkaç saniyede bir yoklar, 20 sn ses çıkmazsa kopmuş sayılır. */
    fun listen() {
        s.soTimeout = 20_000
        while (true) {
            val m = Msg.read(s.inputStream)
            m.msg(1)?.let { c ->
                if (c.int(1) != 0) features = FEATURES and c.int(1)
                send(Pb().msg(1) { int(1, features); msg(2) { int(3, 1); str(4, "1"); str(5, "atvremote"); str(6, "1.0.0") } })
            }
            if (m.has(2)) send(Pb().msg(2) { int(1, features) })
            m.msg(8)?.let { p -> send(Pb().msg(9) { int(1, p.int(1)) }) }
            m.msg(20)?.let { k ->
                k.msg(1)?.let { a -> if (a.str(12).isNotEmpty()) l.app(a.str(12)); if (a.int(1) != 0) { ime = a.int(1); fromInject = true } }
                k.msg(2)?.let { t -> if (t.int(1) != 0) field = t.int(1) }
            }
            m.msg(21)?.let { b -> if (!fromInject) { ime = b.int(1); field = b.int(2) } }
            m.msg(22)?.msg(2)?.let { t -> if (t.int(1) != 0) field = t.int(1) }
            m.msg(40)?.let { l.ready(it.int(1) != 0) }
            m.msg(50)?.let { l.volume(it.int(7), it.int(6), it.int(8) != 0) }
        }
    }

    fun key(code: Int, dir: Int = SHORT) = send(Pb().msg(10) { int(1, code); int(2, dir) })
    fun text(t: String) = send(Pb().msg(21) { int(1, ime); int(2, field); msg(3) { int(1, 1); msg(2) { int(1, t.length); int(2, t.length); str(3, t) } } })
    fun open(link: String) = send(Pb().msg(90) { str(1, link) })
    fun close() { runCatching { s.close() } }

    companion object {
        const val START_LONG = 1
        const val END_LONG = 2
        const val SHORT = 3
        /** Yoklama, tuş, yazı, güç, ses, uygulama açma. */
        const val FEATURES = 1 or 2 or 4 or 32 or 64 or 512
    }
}
