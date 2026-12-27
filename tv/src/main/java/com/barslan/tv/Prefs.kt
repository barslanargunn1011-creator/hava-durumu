package com.barslan.tv

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom
import org.json.JSONArray
import org.json.JSONObject

/** Ana ekranın kalıcı ayarları (yalnızca bu TV'de). */
class Prefs(ctx: Context) {
    private val p = ctx.getSharedPreferences("tv", Context.MODE_PRIVATE)

    var name: String
        get() = p.getString("name", "Burak") ?: "Burak"
        set(v) = p.edit().putString("name", v.trim()).apply()

    /** Büyük kartlı ana sıra (en çok 12). null = ilk açılış. */
    var mainApps: List<String>?
        get() = p.getString("main", null)?.split('\n')?.filter { it.isNotEmpty() }
        set(v) = p.edit().putString("main", v.orEmpty().take(MAX).joinToString("\n")).apply()

    /** Küçük ikonlu "Diğer uygulamalar" sırası (en çok 12). */
    var otherApps: List<String>
        get() = p.getString("other", "")!!.split('\n').filter { it.isNotEmpty() }
        set(v) = p.edit().putString("other", v.take(MAX).joinToString("\n")).apply()

    /** Ana ekrandaki kısayol satırının sırası (anahtarlar: SHORTCUT_LABELS). */
    var shortcutOrder: List<String>
        get() = p.getString("scOrder", "")!!.split('\n').filter { it.isNotEmpty() }
        set(v) = p.edit().putString("scOrder", v.joinToString("\n")).apply()

    /** Arka planda 10 dakika kalan uygulamalar otomatik kapatılsın mı (medya oynatanlar hariç). */
    var autoClose: Boolean
        get() = p.getBoolean("autoClose", true)
        set(v) = p.edit().putBoolean("autoClose", v).apply()

    /** Ebeveyn kontrolü PIN'i; boşsa kilit kapalı. */
    var pin: String
        get() = p.getString("pin", "") ?: ""
        set(v) = p.edit().putString("pin", v).apply()

    var locked: Set<String>
        get() = p.getStringSet("locked", emptySet())!!.toSet()
        set(v) = p.edit().putStringSet("locked", v).apply()

    /** Kullanıcının ana ekranda ve tüm uygulamalarda görmek istemediği uygulamalar. */
    var hidden: Set<String>
        get() = p.getStringSet("hidden", emptySet())!!.toSet()
        set(v) = p.edit().putStringSet("hidden", v).apply()

    /** Elle seçilen konum; null ise cihaz konumu kullanılır. Hiç seçilmemişse Keçiören Karakaya. */
    var manualPlace: Place?
        get() {
            if (p.getBoolean("place_auto", false)) return null
            val n = p.getString("place_name", null) ?: return DEFAULT_PLACE
            return Place(n, p.getFloat("place_lat", 0f).toDouble(), p.getFloat("place_lon", 0f).toDouble())
        }
        set(v) {
            val e = p.edit()
            e.putBoolean("place_auto", v == null)
            if (v == null) e.remove("place_name") else e.putString("place_name", v.address)
                .putFloat("place_lat", v.lat.toFloat()).putFloat("place_lon", v.lon.toFloat())
            e.apply()
        }

    // --- Güvenilen telefonlar: anahtarın kendisi değil özeti saklanır ---

    data class Trusted(val name: String, val hash: String, val since: Long)

    var trusted: List<Trusted>
        get() = runCatching {
            val a = JSONArray(p.getString("trusted", "[]"))
            (0 until a.length()).map { a.getJSONObject(it) }.map { Trusted(it.getString("n"), it.getString("h"), it.optLong("t")) }
        }.getOrDefault(emptyList())
        private set(v) {
            val a = JSONArray()
            v.forEach { a.put(JSONObject().put("n", it.name).put("h", it.hash).put("t", it.since)) }
            p.edit().putString("trusted", a.toString()).apply()
        }

    fun trusts(token: String) = token.length >= 32 && hash(token).let { h -> trusted.any { it.hash == h } }

    fun trust(name: String): String = synchronized(LOCK) {
        val token = ByteArray(32).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        trusted = (trusted + Trusted(name, hash(token), System.currentTimeMillis())).takeLast(20)
        token
    }

    fun untrust(t: Trusted) = synchronized(LOCK) { trusted = trusted.filter { it.hash != t.hash } }

    private fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Gelen fotoğraf ve video hemen ekranda açılsın mı. */
    var autoShow: Boolean
        get() = p.getBoolean("auto_show", true)
        set(v) = p.edit().putBoolean("auto_show", v).apply()

    /** Güncellemeler kendiliğinden inip kurulsun mu. */
    var autoUpdate: Boolean
        get() = p.getBoolean("auto_update", true)
        set(v) = p.edit().putBoolean("auto_update", v).apply()

    /** Arka plan: Look.WALLS sırası ya da Look.PHOTO. */
    var wall: Int
        get() = p.getInt("wall", 0)
        set(v) = p.edit().putInt("wall", v).apply()
    var wallName: String
        get() = p.getString("wall_name", "") ?: ""
        set(v) = p.edit().putString("wall_name", v).apply()

    var nightOn: Boolean
        get() = p.getBoolean("night", true)
        set(v) = p.edit().putBoolean("night", v).apply()
    var nightStart: Int
        get() = p.getInt("night_from", 23)
        set(v) = p.edit().putInt("night_from", v).apply()
    var nightEnd: Int
        get() = p.getInt("night_to", 7)
        set(v) = p.edit().putInt("night_to", v).apply()
    /** Look.DIM sırası. */
    var nightDim: Int
        get() = p.getInt("night_dim", 1).coerceIn(0, 2)
        set(v) = p.edit().putInt("night_dim", v).apply()

    var matchesOn: Boolean
        get() = p.getBoolean("matches_on", true)
        set(v) = p.edit().putBoolean("matches_on", v).apply()
    var matches: String
        get() = p.getString("matches", "") ?: ""
        set(v) = p.edit().putString("matches", v).apply()

    fun installedVersion(apk: String) = p.getLong("ver_$apk", 0)
    fun setInstalledVersion(apk: String, v: Long) = p.edit().putLong("ver_$apk", v).apply()

    /** Prizma Home'un kendi güncellemesinin başladığı an; ana ekrana dönülünce 0. */
    val comeback: Long get() = p.getLong("comeback", 0)
    fun setComeback(at: Long) {
        p.edit().putLong("comeback", at).commit()
    }

    /** Son güncellemeden sonra ana ekrana dönme denemesinin sonucu. */
    var comebackLog: String
        get() = p.getString("comeback_log", "") ?: ""
        set(v) = p.edit().putString("comeback_log", v).apply()

    /** Ana ekrana dönme izni en son ne zaman istendi. */
    var comebackAsked: Long
        get() = p.getLong("comeback_asked", 0)
        set(v) = p.edit().putLong("comeback_asked", v).apply()

    var toldVersion: Long
        get() = p.getLong("told", 0)
        set(v) = p.edit().putLong("told", v).apply()

    companion object {
        private val LOCK = Any()
        const val MAX = 12
        val DEFAULT_PLACE = Place("Karakaya Mahallesi, Keçiören, Ankara", 40.0005, 32.8590)
    }
}
