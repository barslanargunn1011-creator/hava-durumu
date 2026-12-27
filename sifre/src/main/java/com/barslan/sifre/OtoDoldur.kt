package com.barslan.sifre

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Uygulamalarda şifre alanına odaklanınca kayıtlı şifreyi kendisi yazar.
 * Yalnızca kasa açıksa, uygulamanın imzası kayıtlıysa ve o uygulama için tek hesap varsa.
 * Tarayıcılar burada değil: adres çubuğu taklit edilebilir, onlar autofill'in alan adı kontrolüyle doldurulur.
 */
class OtoDoldur : AccessibilityService() {
    override fun onServiceConnected() = Kasa.init(this)

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_VIEW_FOCUSED) return
        val sifre = e.source ?: return
        try {
            if (!sifre.isPassword || !sifre.isEditable) return
            // Zaten yazılmış alana dokunma
            if (!sifre.text.isNullOrEmpty() && !sifre.isShowingHintText) return
            val pkg = e.packageName?.toString() ?: return
            if (pkg == packageName || pkg in Form.BROWSERS) return
            Kasa.init(this)
            if (!Kasa.exists() || !Kasa.check()) return
            val id = Kasa.appId(pkg) ?: return
            val eslesen = Kasa.entries.filter { id in it.apps && it.pass.isNotEmpty() }
            // Birden çok hesap varsa autofill seçim penceresi kullanılır
            if (eslesen.size != 1) return
            val hesap = eslesen[0]
            kullaniciAlani(sifre)?.let { k ->
                try {
                    if (k.text.isNullOrEmpty() && hesap.user.isNotEmpty()) yaz(k, hesap.user)
                } finally {
                    k.recycle()
                }
            }
            yaz(sifre, hesap.pass)
        } finally {
            sifre.recycle()
        }
    }

    private fun yaz(n: AccessibilityNodeInfo, metin: String) {
        n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, metin)
        })
    }

    /** Şifre alanının hemen üstündeki, şifre olmayan düzenlenebilir alan (kullanıcı adı). Dönen düğümü çağıran kapatır. */
    private fun kullaniciAlani(sifre: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val kok = rootInActiveWindow ?: return null
        val sinir = Rect().also { sifre.getBoundsInScreen(it) }
        var en: AccessibilityNodeInfo? = null
        var enAlt = Int.MIN_VALUE
        fun gez(n: AccessibilityNodeInfo) {
            for (i in 0 until n.childCount) {
                val c = n.getChild(i) ?: continue
                val r = Rect().also { c.getBoundsInScreen(it) }
                if (c.isEditable && !c.isPassword && r.bottom <= sinir.top && r.bottom > enAlt) {
                    en?.recycle()
                    en = c
                    enAlt = r.bottom
                } else {
                    gez(c)
                    c.recycle()
                }
            }
        }
        gez(kok)
        kok.recycle()
        return en
    }
}
