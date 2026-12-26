package com.barslan.sarj

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

val TR: Locale = Locale("tr", "TR")

/** Ayarlar. */
object Ayar {
    private fun p(c: Context) = c.getSharedPreferences("sarj", Context.MODE_PRIVATE)
    fun acik(c: Context) = p(c).getBoolean("acik", true)
    fun kullanirken(c: Context) = p(c).getBoolean("kullanirken", false)
    fun yatayKalsin(c: Context) = p(c).getBoolean("yatay", true)
    /** Saniye; 0 = şarj boyunca. */
    fun sure(c: Context) = p(c).getInt("sure", 10)
    fun yaz(c: Context, k: String, v: Boolean) = p(c).edit().putBoolean(k, v).apply()
    fun sureYaz(c: Context, v: Int) = p(c).edit().putInt("sure", v).apply()
}

data class Pil(val yuzde: Int = 0, val takili: Boolean = false, val dolu: Boolean = false, val derece: Float = 0f, val watt: Float = 0f, val kablosuz: Boolean = false, val kalanDk: Int = -1) {
    val durum: String get() = when {
        dolu -> "Şarj doldu"
        !takili -> "Şarj takılı değil"
        kablosuz -> "Kablosuz şarj oluyor"
        watt >= 12f -> "Hızlı şarj oluyor"
        else -> "Şarj oluyor"
    }
    val kalan: String get() = when {
        dolu -> "Şarjdan çıkarabilirsin"
        !takili -> "Şarja takınca süre burada görünür"
        kalanDk <= 0 -> "Kalan süre hesaplanıyor"
        kalanDk < 60 -> "$kalanDk dakika sonra dolacak"
        kalanDk % 60 == 0 -> "${kalanDk / 60} saat sonra dolacak"
        else -> "${kalanDk / 60} saat ${kalanDk % 60} dakika sonra dolacak"
    }
}

fun pilOku(c: Context, i: Intent): Pil {
    val seviye = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
    val olcek = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
    val fis = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
    val yuzde = (seviye * 100f / olcek).roundToInt()
    val bm = c.getSystemService(BatteryManager::class.java)
    // Bazı telefonlar akımı mikroamper, bazıları miliamper verir; işareti de değişir
    val ham = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW).let { if (it == Long.MIN_VALUE) 0L else abs(it) }
    val ma = if (ham > 20_000) ham / 1000f else ham.toFloat()
    val volt = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / 1000f
    val sistem = runCatching { bm.computeChargeTimeRemaining() }.getOrDefault(-1L)
    val dk = if (sistem > 0) (sistem / 60_000).toInt().coerceAtLeast(1) else {
        // Sistem süre vermezse: kalan kapasite / akım
        val kalanUah = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        if (kalanUah > 0 && ma > 100 && yuzde in 1..99) ((kalanUah / 1000f / yuzde * (100 - yuzde)) / ma * 60 * 1.15f).roundToInt().coerceAtLeast(1) else -1
    }
    return Pil(
        yuzde, fis != 0,
        fis != 0 && (i.getIntExtra(BatteryManager.EXTRA_STATUS, 0) == BatteryManager.BATTERY_STATUS_FULL || yuzde >= 100),
        i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f, ma / 1000f * volt, fis == BatteryManager.BATTERY_PLUGGED_WIRELESS, dk
    )
}

/** 24 saat içindeki ilk alarm. */
fun alarm(c: Context): String {
    val t = c.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime ?: return "Yok"
    return if (t - System.currentTimeMillis() > 86_400_000L) "Yok" else SimpleDateFormat("HH:mm", TR).format(Date(t))
}
