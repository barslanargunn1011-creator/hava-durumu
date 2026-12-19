package com.barslan.tv

import android.content.Context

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

    /** Ebeveyn kontrolü PIN'i; boşsa kilit kapalı. */
    var pin: String
        get() = p.getString("pin", "") ?: ""
        set(v) = p.edit().putString("pin", v).apply()

    var locked: Set<String>
        get() = p.getStringSet("locked", emptySet())!!.toSet()
        set(v) = p.edit().putStringSet("locked", v).apply()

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

    companion object {
        const val MAX = 12
        val DEFAULT_PLACE = Place("Karakaya Mahallesi, Keçiören, Ankara", 40.0005, 32.8590)
    }
}
