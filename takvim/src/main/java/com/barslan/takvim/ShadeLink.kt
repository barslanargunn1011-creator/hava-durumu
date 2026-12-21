package com.barslan.takvim

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/**
 * HyperOS bildirim/kontrol ekranındaki tarih Xiaomi Takvim'e sabit bağlı.
 * Bu servis tarihe yapılan dokunuşu yakalayıp bizim Takvim'i açar (Xiaomi'ninki açılsa da üstüne gelir).
 * Yalnızca systemui tıklamalarını dinler; yazılan hiçbir şeyi okumaz.
 */
class ShadeLink : AccessibilityService() {
    private val h = Handler(Looper.getMainLooper())
    private val dateRe = Regex(
        "(ocak|şubat|mart|nisan|mayıs|haziran|temmuz|ağustos|eylül|ekim|kasım|aralık|pazartesi|salı|çarşamba|perşembe|cuma|cumartesi|pazar|" +
            "jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec|mon|tue|wed|thu|fri|sat|sun)|\\d{1,2}[./]\\d{1,2}([./]\\d{2,4})?",
        RegexOption.IGNORE_CASE)
    private val timeRe = Regex("^\\s*\\d{1,2}[:.]\\d{2}(\\s*[APap][Mm])?\\s*$")

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED || e.packageName != "com.android.systemui") return
        val id = runCatching { e.source?.viewIdResourceName }.getOrNull()?.substringAfter(":id/")?.lowercase() ?: ""
        val text = (e.text.joinToString(" ") + " " + (e.contentDescription ?: "")).trim()
        if (id.contains("notification") || id.contains("weather")) return
        val isDate = id.contains("date") || id.contains("calendar") ||
            (!timeRe.matches(e.text.joinToString("")) && !id.contains("clock") && text.isNotEmpty() && dateRe.containsMatchIn(text))
        if (!isDate) return
        val i = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        runCatching { startActivity(i) }
        if (Build.VERSION.SDK_INT >= 31) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        // Xiaomi Takvim biraz geç açılıp üste çıkabiliyor; bizimkini tekrar öne getir
        h.postDelayed({ runCatching { startActivity(i) } }, 450)
    }

    override fun onInterrupt() {}

    companion object {
        fun enabled(c: Context): Boolean {
            val list = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val cn = ComponentName(c, ShadeLink::class.java)
            return list.split(':').any { it.equals(cn.flattenToString(), true) || it.equals(cn.flattenToShortString(), true) }
        }

        fun openSettings(c: Context) {
            android.widget.Toast.makeText(c, "\"Yüklü uygulamalar\" > \"Takvim kısayolu\"nu aç", android.widget.Toast.LENGTH_LONG).show()
            runCatching { c.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}
