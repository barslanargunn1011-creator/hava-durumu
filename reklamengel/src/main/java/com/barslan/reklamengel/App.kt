package com.barslan.reklamengel

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Çökme olursa nedenini dosyaya yazar; Ayarlar'da görünür. */
class ReklamApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Stats.init(this)
        ReklamDaily.ensure(this)
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                val time = SimpleDateFormat("d MMM yyyy HH:mm:ss", Locale.forLanguageTag("tr")).format(Date())
                File(filesDir, "crash.txt").writeText("$time (${t.name})\n${Log.getStackTraceString(e)}")
            } catch (_: Exception) {}
            prev?.uncaughtException(t, e)
        }
    }
}

/** Telefon açılınca ya da uygulama güncellenince koruma açıktıysa yeniden başlatır. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        try {
            if (Store.want(c) && VpnService.prepare(c) == null) DnsVpn.start(c)
        } catch (_: Exception) {}
        ReklamDaily.ensure(c)
    }
}
