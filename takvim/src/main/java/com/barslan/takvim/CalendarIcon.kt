package com.barslan.takvim

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/**
 * Ana ekran ikonu o günün gün sayısını ve gün adını gösterir. Android ikonu çalışırken çizemediği için her gün-gün adı
 * çifti için ayrı bir ikon ve manifestte ona bağlı bir takma ad (activity-alias) var. Gece yarısı bugünün takma adı
 * açılır, eskisi kapanır.
 */
object CalendarIcon {
    /** Gece yarısı tetiklenen alarmın eylemi; Ticker dinler. */
    const val ACTION = "com.barslan.takvim.ICON_DAY"
    private const val DEFAULT = "Varsayilan"
    private const val PREFS = "takvim_icon"
    private const val KEY_ACTIVE = "active"

    private val ZONE: ZoneId get() = ZoneId.systemDefault()

    private val NAMES = mapOf(
        DayOfWeek.MONDAY to "Pazartesi", DayOfWeek.TUESDAY to "Sali", DayOfWeek.WEDNESDAY to "Carsamba",
        DayOfWeek.THURSDAY to "Persembe", DayOfWeek.FRIDAY to "Cuma", DayOfWeek.SATURDAY to "Cumartesi", DayOfWeek.SUNDAY to "Pazar"
    )

    /** Manifestteki takma adın adı, örneğin "Cal18Cuma". */
    fun aliasFor(date: LocalDate): String = "Cal%02d%s".format(date.dayOfMonth, NAMES.getValue(date.dayOfWeek))

    /** Bugünün ikonunu açar, eskisini kapatır. Zaten doğruysa hiçbir şey yapmaz. */
    fun sync(context: Context, today: LocalDate = LocalDate.now(ZONE)) {
        val pm = context.packageManager
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val active = prefs.getString(KEY_ACTIVE, DEFAULT) ?: DEFAULT
        val wanted = aliasFor(today)
        if (active == wanted) return
        // Önce yeni ikon açılır, sonra eskisi kapanır: ikon bir an bile kaybolmaz
        pm.setComponentEnabledSetting(componentOf(context, wanted), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        pm.setComponentEnabledSetting(componentOf(context, active), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        prefs.edit().putString(KEY_ACTIVE, wanted).apply()
    }

    /** Her gece yarısından biraz sonra ikonu günceller. Yeniden başlatmadan ve güncellemeden sonra yeniden kurulur. */
    fun schedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val next = LocalDate.now(ZONE).plusDays(1).atStartOfDay(ZONE).plusMinutes(2).toInstant().toEpochMilli()
        val intent = Intent(context, Ticker::class.java).setAction(ACTION)
        val pi = PendingIntent.getBroadcast(context, 91, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.setInexactRepeating(AlarmManager.RTC, next, AlarmManager.INTERVAL_DAY, pi)
    }

    private fun componentOf(context: Context, alias: String) =
        ComponentName(context.packageName, "com.barslan.takvim.$alias")
}
