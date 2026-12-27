package com.barslan.sifre

import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Kayıtlı bir hesap. [apps]: bu hesabın bağlı olduğu uygulamalar, "paket|imza" (imza: sertifikanın SHA-512'si, base64url). */
data class Entry(
    val id: String, val title: String, val user: String, val pass: String, val url: String = "", val note: String = "",
    val apps: List<String> = emptyList(), val old: List<String> = emptyList(), val time: Long = 0,
    /** İki adımlı giriş kodu, otpauth:// biçiminde; yoksa boş. */
    val otp: String = "",
) {
    val host get() = Site.host(url)
}

object Site {
    fun host(url: String): String {
        val u = url.trim(); if (u.isEmpty() || u.startsWith("android://")) return ""
        return runCatching { URI(if ("://" in u) u.replace(" ", "%20") else "https://$u").host }.getOrNull().orEmpty().lowercase().trimEnd('.')
    }

    /** Herkesin alt alan açabildiği adresler: a.github.io ile b.github.io ayrı sitelerdir. */
    private val SHARED = setOf("github.io", "gitlab.io", "blogspot.com", "vercel.app", "netlify.app", "pages.dev", "workers.dev", "web.app", "firebaseapp.com", "herokuapp.com",
        "wordpress.com", "myshopify.com", "wixsite.com", "weebly.com", "glitch.me", "repl.co", "replit.app", "onrender.com", "fly.dev", "azurewebsites.net", "cloudfront.net", "amazonaws.com",
        "appspot.com", "run.app", "tumblr.com", "wixstudio.com", "webflow.io", "surge.sh", "ngrok.io", "ngrok-free.app", "trycloudflare.com", "carrd.co", "square.site", "sharepoint.com")
    private val SECOND = setOf("com", "gov", "edu", "org", "net", "bel", "k12", "gen", "web", "info", "biz", "name", "tel", "bbs", "mil", "kep", "pol", "gob", "gouv", "asso", "ltd", "plc", "sch", "nhs", "police")

    /** Kayıt edilebilir alan adı: giris.turkiye.gov.tr -> turkiye.gov.tr. Emin olunamayınca daha dar olanı seçer. */
    fun base(host: String): String {
        val h = host.lowercase().trimEnd('.')
        if (h.isEmpty() || ':' in h || h.all { it.isDigit() || it == '.' }) return h
        val p = h.split('.'); if (p.size <= 2) return h
        val two = p.takeLast(2).joinToString(".")
        SHARED.firstOrNull { h.endsWith(".$it") }?.let { s -> return p.takeLast(s.count { it == '.' } + 2).joinToString(".") }
        val s = p[p.size - 2]
        return if (p.last().length == 2 && (s in SECOND || s.length <= 3)) p.takeLast(3).joinToString(".") else two
    }

    fun same(a: String, b: String) = a.isNotEmpty() && b.isNotEmpty() && (a == b || base(a) == base(b))

    /** Google'ın uygulama kayıtları: android://imza@paket/ */
    fun app(url: String): String? = Regex("^android://([^@]+)@([^/]+)/?").find(url.trim())?.let { "${it.groupValues[2]}|${it.groupValues[1].trimEnd('=')}" }
}

/** Google, Chrome, Firefox, Bitwarden ve benzerlerinin CSV dosyaları. */
object Csv {
    fun rows(t: String): List<List<String>> {
        val out = ArrayList<List<String>>(); var row = ArrayList<String>(); val f = StringBuilder(); var q = false; var i = 0
        val s = t.removePrefix("\uFEFF")
        fun cell() { row.add(f.toString()); f.setLength(0) }
        while (i < s.length) {
            val c = s[i]
            if (q) { if (c == '"') { if (i + 1 < s.length && s[i + 1] == '"') { f.append('"'); i++ } else q = false } else f.append(c) }
            else when (c) {
                '"' -> q = true
                ',' -> cell()
                '\r' -> {}
                '\n' -> { cell(); if (row.size > 1 || row[0].isNotEmpty()) out.add(row); row = ArrayList() }
                else -> f.append(c)
            }
            i++
        }
        if (f.isNotEmpty() || row.isNotEmpty()) { cell(); out.add(row) }
        return out
    }

    class Bad : Exception("Bu dosya şifre dosyası gibi görünmüyor")

    fun entries(t: String, newId: () -> String, now: Long): List<Entry> {
        val r = rows(t); if (r.isEmpty()) throw Bad()
        val h = r[0].map { it.trim().lowercase() }
        fun col(vararg n: String) = n.firstNotNullOfOrNull { x -> h.indexOf(x).takeIf { it >= 0 } } ?: -1
        val u = col("url", "login_uri", "website", "web site", "login uri"); val us = col("username", "login_username", "user name", "kullanıcı adı", "login"); val p = col("password", "login_password", "şifre"); val n = col("name", "title", "ad"); val no = col("note", "notes", "comments"); val k = col("totp", "login_totp", "otpauth", "otp")
        if (p < 0 || (u < 0 && us < 0)) throw Bad()
        return r.drop(1).mapNotNull { x ->
            fun g(i: Int) = x.getOrNull(i).orEmpty()
            val pass = g(p); val otp = g(k).takeIf { it.isNotBlank() }?.let { x -> runCatching { Otp.oku(x).kodlar.first().uri() }.getOrNull() }.orEmpty(); if (pass.isEmpty() && otp.isEmpty()) return@mapNotNull null
            val url = g(u).trim(); val app = Site.app(url)
            val title = g(n).trim().takeIf { it.isNotEmpty() && !it.startsWith("android://") } ?: app?.substringBefore('|') ?: Site.host(url).removePrefix("www.").ifEmpty { url }
            Entry(newId(), title.ifEmpty { "Adsız" }, g(us).trim(), pass, if (app != null) "" else url, g(no), listOfNotNull(app), time = now, otp = otp)
        }
    }

    private fun q(s: String) = if (s.any { it in "\",\n\r" }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    fun write(l: List<Entry>) = "name,url,username,password,note,totp\n" + l.joinToString("") { e ->
        val url = e.url.ifEmpty { e.apps.firstOrNull()?.let { "android://${it.substringAfter('|')}@${it.substringBefore('|')}/" }.orEmpty() }
        listOf(e.title, url, e.user, e.pass, e.note, e.otp).joinToString(",") { q(it) } + "\n"
    }

    /** Aynı hesap iki kez eklenmez; şifresi değişmişse yenisi yazılır, eskisi hesabın geçmişinde kalır. Dönen: liste, eklenen, güncellenen. */
    fun merge(have: List<Entry>, new: List<Entry>): Triple<List<Entry>, Int, Int> {
        val l = have.toMutableList(); var add = 0; var upd = 0
        for (e in new) {
            val i = l.indexOfFirst { o -> o.user == e.user && ((e.host.isNotEmpty() && o.host == e.host) || (e.apps.isNotEmpty() && e.apps.any { it in o.apps }) || (e.host.isEmpty() && e.apps.isEmpty() && o.title == e.title)) }
            if (i < 0) { l += e; add++; continue }
            var y = l[i]
            if (e.pass.isNotEmpty() && y.pass != e.pass) y = y.copy(pass = e.pass, old = (listOf(y.pass) + y.old).filter { it.isNotEmpty() }.take(5), time = e.time)
            // Var olan iki adımlı kodun üstüne yazılmaz
            if (y.otp.isEmpty() && e.otp.isNotEmpty()) y = y.copy(otp = e.otp)
            if (y != l[i]) { l[i] = y; upd++ }
        }
        return Triple(l, add, upd)
    }
}

/** AES-256-GCM; anahtar ana şifreden PBKDF2-HMAC-SHA256 ile türetilir. */
object Kripto {
    const val ITER = 600_000
    private val rnd = SecureRandom()
    fun random(n: Int) = ByteArray(n).also { rnd.nextBytes(it) }
    fun derive(pass: CharArray, salt: ByteArray, iter: Int): ByteArray {
        val s = PBEKeySpec(pass, salt, iter, 256)
        try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(s).encoded } finally { s.clearPassword() }
    }
    fun seal(key: ByteArray, plain: ByteArray, use: String): ByteArray {
        val iv = random(12); val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv)); c.updateAAD(use.toByteArray())
        return iv + c.doFinal(plain)
    }
    fun open(key: ByteArray, box: ByteArray, use: String): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, box, 0, 12)); c.updateAAD(use.toByteArray())
        return c.doFinal(box, 12, box.size - 12)
    }
    fun password(len: Int, symbols: Boolean): String {
        val sets = listOf("abcdefghijkmnopqrstuvwxyz", "ABCDEFGHJKLMNPQRSTUVWXYZ", "23456789") + (if (symbols) listOf("!@#$%&*-_=+?") else emptyList())
        val all = sets.joinToString("")
        val l = sets.map { it[rnd.nextInt(it.length)] } + List(len - sets.size) { all[rnd.nextInt(all.length)] }
        return l.shuffled(rnd).joinToString("")
    }
    fun hash(b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-512").digest(b)
}
