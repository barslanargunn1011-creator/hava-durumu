package com.barslan.baslatici

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

/** Çift dokunarak ekranı kapatmak için (parmak izi ile açma bozulmaz). */
class LockA11y : AccessibilityService() {
    companion object {
        @Volatile private var instance: LockA11y? = null

        fun lock(): Boolean {
            val s = instance ?: return false
            if (Build.VERSION.SDK_INT < 28) return false
            return s.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        }

        fun enabled(ctx: Context): Boolean {
            val list = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val me = ComponentName(ctx, LockA11y::class.java)
            return list.split(':').any { ComponentName.unflattenFromString(it) == me }
        }

        fun ask(ctx: Context) {
            Toast.makeText(ctx, "Erişilebilirlik › Başlatıcı'yı aç (ekranı kapatmak için)", Toast.LENGTH_LONG).show()
            runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onDestroy() { instance = null; super.onDestroy() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
