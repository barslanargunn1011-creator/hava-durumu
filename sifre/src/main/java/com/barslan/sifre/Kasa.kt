package com.barslan.sifre

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Şifre kasası. Dosyada: ana şifreden türetilen anahtarla kilitlenmiş kasa anahtarı + kasa anahtarıyla kilitlenmiş hesaplar.
 * Parmak izi, kasa anahtarının Android Keystore'da (parmak izi şartlı) kilitlenmiş ikinci bir kopyasını açar.
 */
object Kasa {
    lateinit var ctx: Context; private set
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var key: ByteArray? = null
    var entries by mutableStateOf<List<Entry>>(emptyList()); private set
    var open by mutableStateOf(false); private set
    private var last = 0L
    /** Ön planda ekran varken kilitlenmez. */
    @Volatile var visible = 0

    fun init(c: Context) { if (!::ctx.isInitialized) { ctx = c.applicationContext; cihazAc() } }
    private val file get() = AtomicFile(File(ctx.filesDir, "kasa.json"))
    fun exists() = File(ctx.filesDir, "kasa.json").exists() || File(ctx.filesDir, "kasa.json.bak").exists()
    fun prefs() = ctx.getSharedPreferences("ayar", Context.MODE_PRIVATE)
    /** Dakika; 0 = hemen, -1 = uygulama kapanana kadar açık kalsın. */
    var timeout: Int get() = prefs().getInt("sure", -1); set(v) { prefs().edit().putInt("sure", v).apply() }
    fun newId() = UUID.randomUUID().toString()

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun un(s: String) = Base64.decode(s, Base64.NO_WRAP)

    // ---- Dosya ----
    private fun json(l: List<Entry>) = JSONArray(l.map { e -> JSONObject().put("i", e.id).put("t", e.title).put("u", e.user).put("p", e.pass).put("w", e.url).put("n", e.note).put("a", JSONArray(e.apps)).put("o", JSONArray(e.old)).put("z", e.time) }).toString()
    private fun list(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { a.getString(it) }
    private fun parse(s: String) = JSONArray(s).let { a -> List(a.length()) { i -> a.getJSONObject(i).let { Entry(it.getString("i"), it.getString("t"), it.getString("u"), it.getString("p"), it.optString("w"), it.optString("n"), list(it.optJSONArray("a")), list(it.optJSONArray("o")), it.optLong("z")) } } }

    private fun write(b: ByteArray) { val f = file; val o = f.startWrite(); try { o.write(b); f.finishWrite(o) } catch (e: Exception) { f.failWrite(o); throw e } }
    private fun pack(dek: ByteArray, pass: CharArray, l: List<Entry>): JSONObject {
        val salt = Kripto.random(16); val kek = Kripto.derive(pass, salt, Kripto.ITER)
        return JSONObject().put("v", 1).put("salt", b64(salt)).put("iter", Kripto.ITER).put("wrap", b64(Kripto.seal(kek, dek, "anahtar"))).put("data", b64(Kripto.seal(dek, json(l).toByteArray(), "kasa")))
    }
    private fun unwrap(o: JSONObject, pass: CharArray) = runCatching { Kripto.open(Kripto.derive(pass, un(o.getString("salt")), o.getInt("iter").coerceIn(10_000, 5_000_000)), un(o.getString("wrap")), "anahtar") }.getOrNull()

    /** Yeni kasa. Yavaş, arka planda çağır. */
    fun create(pass: CharArray) { val dek = Kripto.random(32); write(pack(dek, pass, emptyList()).toString().toByteArray()); ready(dek, emptyList()) }
    fun unlock(pass: CharArray): Boolean { val o = JSONObject(String(file.readFully())); val dek = unwrap(o, pass) ?: return false; load(o, dek); cihazStore(); return true }
    private fun load(o: JSONObject, dek: ByteArray) = ready(dek, parse(String(Kripto.open(dek, un(o.getString("data")), "kasa"))))
    private fun ready(dek: ByteArray, l: List<Entry>) { key = dek; entries = l; open = true; touch(); runCatching { addWaiting() } }

    @Synchronized fun save(l: List<Entry>) {
        val k = key ?: throw IllegalStateException("Kasa kilitli")
        val o = JSONObject(String(file.readFully())).put("data", b64(Kripto.seal(k, json(l).toByteArray(), "kasa")))
        write(o.toString().toByteArray()); entries = l; touch()
    }
    fun put(e: Entry) = save(if (entries.any { it.id == e.id }) entries.map { if (it.id == e.id) e else it } else entries + e)
    /** Girişte "Kaydet" denen hesap: yeniyse ekler, varsa şifresini günceller (eskisi geçmişte kalır). */
    fun keep(n: Entry) {
        val same = entries.firstOrNull { it.user == n.user && (Site.same(it.host, n.host) || n.apps.any { a -> a in it.apps }) }
        if (same == null) put(n) else if (same.pass != n.pass) put(same.copy(pass = n.pass, old = (listOf(same.pass) + same.old).take(5), time = n.time))
    }

    // Kasa kilitliyken kaydedilenler: telefonun güvenli anahtarıyla şifreli bekler, kasa ilk açıldığında eklenir
    private val waitFile get() = File(ctx.filesDir, "bekleyen")
    private fun waitKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey("bekleyen", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("bekleyen", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }
    private fun waiting(): List<Entry> = runCatching {
        val b = waitFile.readBytes(); val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, waitKey(), GCMParameterSpec(128, b, 0, 12)) }
        parse(String(c.doFinal(b, 12, b.size - 12)))
    }.getOrDefault(emptyList())
    @Synchronized fun wait(n: Entry) {
        val l = waiting() + n; val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, waitKey()) }
        val t = File(ctx.filesDir, "bekleyen.yeni"); t.writeBytes(c.iv + c.doFinal(json(l).toByteArray())); t.renameTo(waitFile)
    }
    @Synchronized private fun addWaiting() { if (!waitFile.exists()) return; waiting().forEach { keep(it) }; waitFile.delete() }
    fun remove(id: String) = save(entries.filter { it.id != id })
    fun changePass(old: CharArray, new: CharArray): Boolean {
        val dek = unwrap(JSONObject(String(file.readFully())), old) ?: return false
        write(pack(dek, new, entries).toString().toByteArray()); return true
    }

    fun lock() { key?.fill(0); key = null; entries = emptyList(); open = false }
    fun touch() { last = SystemClock.elapsedRealtime(); main.removeCallbacks(auto); if (timeout >= 0) main.postDelayed(auto, timeout * 60_000L + 500) }
    private val auto = Runnable { check() }
    /** Süre dolduysa kilitler. */
    fun check(): Boolean {
        if (key == null) { cihazAc(); if (key == null) return false }
        if (SystemClock.elapsedRealtime() < holdUntil) { main.removeCallbacks(auto); main.postDelayed(auto, holdUntil - SystemClock.elapsedRealtime() + 500); return true }
        if (timeout >= 0 && visible == 0 && SystemClock.elapsedRealtime() - last > timeout * 60_000L) { lock(); return false }
        return true
    }
    fun left() { if (timeout == 0 && SystemClock.elapsedRealtime() >= holdUntil) lock() else touch() }
    private var holdUntil = 0L
    /** Dosya seçici gibi kendi açtığımız ekrana gidip dönerken en çok 2 dakika kilitlenmesin. */
    fun hold() { holdUntil = SystemClock.elapsedRealtime() + 120_000 }
    fun back() { holdUntil = 0L }

    // ---- Yedek ----
    /** Yedek dosyası kasanın kendisidir: ana şifre olmadan açılmaz. */
    fun backup(): ByteArray = file.readFully()
    fun restore(b: ByteArray, pass: CharArray): Triple<List<Entry>, Int, Int>? {
        val o = JSONObject(String(b)); val dek = unwrap(o, pass) ?: return null
        return Csv.merge(entries, parse(String(Kripto.open(dek, un(o.getString("data")), "kasa"))))
    }

    // ---- Parmak izi ----
    private const val ALIAS = "kasa-parmak"
    val bio get() = prefs().contains("bio")
    fun bioOff() { prefs().edit().remove("bio").apply(); runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS) } }
    fun bioEnroll(): Cipher {
        bioOff()
        val k = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(true).build())
        }.generateKey()
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k) }
    }
    fun bioStore(c: Cipher) { val k = key ?: return; val ct = c.doFinal(k); prefs().edit().putString("bio", b64(c.iv) + ":" + b64(ct)).apply() }
    /** Anahtar geçersizse (yeni parmak izi eklendi, yedekten dönüldü) null. */
    fun bioCipher(): Cipher? = runCatching {
        val k = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(ALIAS, null) as SecretKey
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, un(prefs().getString("bio", null)!!.substringBefore(':')))) }
    }.getOrElse { bioOff(); null }
    fun bioUnlock(c: Cipher) { val dek = c.doFinal(un(prefs().getString("bio", null)!!.substringAfter(':'))); load(JSONObject(String(file.readFully())), dek); cihazStore() }

    // ---- Telefon kilidine bağlı açılış: telefon kilidi açıkken kasa ana şifre ya da parmak izi istemeden açılır ----
    private const val CIHAZ_ALIAS = "kasa-cihaz"

    /** Son cihaz kilidi denemesinin sonucu; kilitli önerisinde tanı için gösterilir. */
    fun durum(): String = (prefs().getString("cihazDurum", null) ?: "henüz denenmedi").take(140)
    private fun durumYaz(m: String) { prefs().edit().putString("cihazDurum", m).apply() }

    private fun say(m: String) {
        durumYaz(m)
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            android.widget.Toast.makeText(ctx, m, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    /** Kasa anahtarını, yalnızca telefon kilidi açıkken kullanılabilen bir Keystore anahtarıyla saklar. */
    fun cihazStore() {
        val dek = key ?: return
        runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            ks.deleteEntry(CIHAZ_ALIAS)
            val k = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
                init(KeyGenParameterSpec.Builder(CIHAZ_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).setUnlockedDeviceRequired(true).build())
            }.generateKey()
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k) }
            prefs().edit().putString("cihaz", b64(c.iv) + ":" + b64(c.doFinal(dek))).apply()
        }.onSuccess { say("Cihaz kilidi kaydedildi") }
            .onFailure { say("Cihaz kilidi kaydedilemedi: ${it.javaClass.simpleName} ${it.message}") }
    }

    /** Kasa kapalıysa, telefon kilidi açıksa ana şifre ya da parmak izi istemeden açar. Kilit kapalıysa sessizce vazgeçer; anahtarı silmez. */
    private fun cihazAc() {
        if (key != null || !::ctx.isInitialized) return
        val p = prefs().getString("cihaz", null) ?: return durumYaz("kayıt yok")
        runCatching {
            val k = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(CIHAZ_ALIAS, null) as SecretKey
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, un(p.substringBefore(':')))) }
            load(JSONObject(String(file.readFully())), c.doFinal(un(p.substringAfter(':'))))
            durumYaz("açıldı")
        }.onFailure { say("Cihaz kilidiyle açılamadı: ${it.javaClass.simpleName} ${it.message}") }
    }

    // ---- Uygulama kimliği ----
    /** "paket|imza"; Google'ın dışa aktardığı biçimle aynı. */
    fun appId(pkg: String): String? = runCatching {
        val s = ctx.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!
        val cert = (if (s.hasMultipleSigners()) s.apkContentsSigners else s.signingCertificateHistory).first().toByteArray()
        pkg + "|" + Base64.encodeToString(Kripto.hash(cert), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }.getOrNull()
    fun appName(pkg: String) = runCatching { ctx.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrDefault(pkg)
}
