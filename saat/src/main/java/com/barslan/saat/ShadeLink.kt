package com.barslan.saat

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/**
 * HyperOS bildirim/kontrol ekranındaki saat Xiaomi Saat'e sabit bağlı.
 * Bu servis o saate (ve tarihe) yapılan dokunuşu yakalayıp bizim Saat'i (ve Takvim'i) açar.
 * Yalnızca systemui tıklamalarını dinler; yazılan hiçbir şeyi okumaz.
 */
class ShadeLink : AccessibilityService() {
    private val timeRe = Regex("^\\s*\\d{1,2}[:.]\\d{2}(\\s*[APap][Mm])?\\s*$")

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED || e.packageName != "com.android.systemui") return
        val id = runCatching { e.source?.viewIdResourceName }.getOrNull()?.substringAfter(":id/")?.lowercase() ?: ""
        val text = (e.text.joinToString(" ") + " " + (e.contentDescription ?: "")).trim()
        val kind = when {
            id.contains("date") || id.contains("calendar") -> "date"
            id.contains("clock") || id.contains("time") -> "clock"
            timeRe.matches(e.text.joinToString("")) -> "clock"
            else -> null
        } ?: return
        if (id.contains("notification") || id.contains("weather") || id.contains("timer_") && text.isEmpty()) return
        if (kind == "date" && (Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "")
                .contains("com.barslan.takvim/", ignoreCase = true)) return
        val i = if (kind == "date") packageManager.getLaunchIntentForPackage("com.barslan.takvim") ?: return
        else Intent(this, MainActivity::class.java).putExtra("tab", 1)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        runCatching { startActivity(i) }
        if (Build.VERSION.SDK_INT >= 31) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
    }

    override fun onInterrupt() {}

    companion object {
        fun enabled(c: Context): Boolean {
            val list = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val me = ComponentName(c, ShadeLink::class.java).flattenToString()
            return list.split(':').any { it.equals(me, ignoreCase = true) || it.equals(ComponentName(c, ShadeLink::class.java).flattenToShortString(), true) }
        }
    }
}
