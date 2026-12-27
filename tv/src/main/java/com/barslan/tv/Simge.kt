package com.barslan.tv

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/** Uygulama simgesi: aydınlık ya da koyu. Yeni simge önce açılır, sonra öteki kapanır; arada simgesiz kalmaz. */
object Simge {
    private fun ad(c: Context, acik: Boolean) = ComponentName(c, "com.barslan.tv.Simge" + if (acik) "Acik" else "Koyu")
    fun acikMi(c: Context): Boolean = when (c.packageManager.getComponentEnabledSetting(ad(c, true))) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
        else -> false
    }
    fun sec(c: Context, acik: Boolean) {
        val p = c.packageManager
        p.setComponentEnabledSetting(ad(c, acik), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        p.setComponentEnabledSetting(ad(c, !acik), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    }
}
