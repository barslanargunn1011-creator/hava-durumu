package com.barslan.telefon

import android.content.Context
import java.io.File

/** Uygulama çökerse hatayı dosyaya yazar; bir sonraki açılışta gösterilir. */
object CrashLog {
    fun install(context: Context) {
        val file = File(context.filesDir, "crash.txt")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { file.writeText(e.stackTraceToString().take(4000)) }
            previous?.uncaughtException(t, e)
        }
    }

    fun take(context: Context): String? {
        val file = File(context.filesDir, "crash.txt")
        if (!file.exists()) return null
        return runCatching { file.readText() }.getOrNull().also { file.delete() }
    }
}
