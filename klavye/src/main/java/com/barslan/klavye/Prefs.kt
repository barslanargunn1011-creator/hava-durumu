package com.barslan.klavye

import android.content.Context
import android.content.res.Configuration
import android.os.Build

/** Klavye ayarları */
class Prefs(private val c: Context) {
    private val p = c.getSharedPreferences("klavye", Context.MODE_PRIVATE)
    var theme: Int get() = p.getInt("theme", 0); set(v) = p.edit().putInt("theme", v).apply()          // 0 sistem, 1 açık, 2 koyu
    var dynamic: Boolean get() = p.getBoolean("dynamic", false); set(v) = p.edit().putBoolean("dynamic", v).apply()
    var numberRow: Boolean get() = p.getBoolean("numrow", false); set(v) = p.edit().putBoolean("numrow", v).apply()
    var keyHeight: Int get() = p.getInt("keyh", 54); set(v) = p.edit().putInt("keyh", v).apply()
    var vibrate: Boolean get() = p.getBoolean("vib", true); set(v) = p.edit().putBoolean("vib", v).apply()
    var vibMs: Int get() = p.getInt("vibms", 12); set(v) = p.edit().putInt("vibms", v).apply()
    var sound: Boolean get() = p.getBoolean("sound", false); set(v) = p.edit().putBoolean("sound", v).apply()
    var autocorrect: Boolean get() = p.getBoolean("ac", true); set(v) = p.edit().putBoolean("ac", v).apply()
    var autocap: Boolean get() = p.getBoolean("cap", true); set(v) = p.edit().putBoolean("cap", v).apply()
    var doubleSpace: Boolean get() = p.getBoolean("dsp", true); set(v) = p.edit().putBoolean("dsp", v).apply()
    var gesture: Boolean get() = p.getBoolean("gesture", true); set(v) = p.edit().putBoolean("gesture", v).apply()
    var trail: Boolean get() = p.getBoolean("trail", true); set(v) = p.edit().putBoolean("trail", v).apply()
    var preview: Boolean get() = p.getBoolean("preview", true); set(v) = p.edit().putBoolean("preview", v).apply()
    var hints: Boolean get() = p.getBoolean("hints", true); set(v) = p.edit().putBoolean("hints", v).apply()
    var longPressMs: Int get() = p.getInt("lp", 300); set(v) = p.edit().putInt("lp", v).apply()
    var suggestions: Boolean get() = p.getBoolean("sug", true); set(v) = p.edit().putBoolean("sug", v).apply()
    var learn: Boolean get() = p.getBoolean("learn", true); set(v) = p.edit().putBoolean("learn", v).apply()
    var clipboard: Boolean get() = p.getBoolean("clip", true); set(v) = p.edit().putBoolean("clip", v).apply()

    fun dark(): Boolean = when (theme) {
        1 -> false; 2 -> true
        else -> (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    fun colors(): Colors {
        val d = dark()
        if (dynamic && Build.VERSION.SDK_INT >= 31) {
            val r = c.resources
            fun col(id: Int) = r.getColor(id, null)
            return if (d) Colors(
                bg = col(android.R.color.system_neutral1_900), key = col(android.R.color.system_neutral2_800),
                func = col(android.R.color.system_accent2_700), text = col(android.R.color.system_neutral1_50),
                sub = col(android.R.color.system_neutral2_300), enter = col(android.R.color.system_accent1_200),
                enterText = col(android.R.color.system_accent1_900), accent = col(android.R.color.system_accent1_200), dark = true)
            else Colors(
                bg = col(android.R.color.system_neutral1_50), key = col(android.R.color.system_neutral1_10),
                func = col(android.R.color.system_accent2_100), text = col(android.R.color.system_neutral1_900),
                sub = col(android.R.color.system_neutral2_600), enter = col(android.R.color.system_accent1_600),
                enterText = col(android.R.color.system_accent1_0), accent = col(android.R.color.system_accent1_600), dark = false)
        }
        // Gboard varsayılan (mavi) tema
        return if (d) Colors(0xFF1F1F1F.toInt(), 0xFF3B3B3B.toInt(), 0xFF2E3748.toInt(), 0xFFE3E3E3.toInt(), 0xFFA8A8A8.toInt(),
            0xFFA8C7FA.toInt(), 0xFF062E6F.toInt(), 0xFFA8C7FA.toInt(), true)
        else Colors(0xFFE9EEF6.toInt(), 0xFFFFFFFF.toInt(), 0xFFD3E3FD.toInt(), 0xFF1F1F1F.toInt(), 0xFF5E5E5E.toInt(),
            0xFF0B57D0.toInt(), 0xFFFFFFFF.toInt(), 0xFF0B57D0.toInt(), false)
    }
}

data class Colors(
    val bg: Int, val key: Int, val func: Int, val text: Int, val sub: Int,
    val enter: Int, val enterText: Int, val accent: Int, val dark: Boolean
)
