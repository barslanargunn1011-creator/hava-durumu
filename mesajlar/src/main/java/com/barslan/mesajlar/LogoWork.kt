package com.barslan.mesajlar

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Uygulama açık olmasa da sohbetlerdeki gönderenlerin logolarını indirip diskte saklar.
 * İnternet gelince çalışır; uygulama açıldığında logolar hazır olur.
 */
class LogoWork(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val threads = runCatching { loadThreads(ctx) }.getOrDefault(emptyList())
        threads.take(80).forEach { t ->
            if (t.address.isBlank() || nameFor(ctx, t.address) != null) return@forEach
            runCatching { brandLogo(ctx, t.address, t.lastIn.takeIf { it.isNotBlank() }) }
        }
        return Result.success()
    }

    companion object {
        private val NET = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** 15 dakikada bir, bağlantı varken. */
        fun schedule(c: Context) {
            WorkManager.getInstance(c).enqueueUniquePeriodicWork(
                "logolar", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<LogoWork>(15, TimeUnit.MINUTES).setConstraints(NET).build()
            )
        }

        /** Hemen bir kez; internet yoksa bağlanınca çalışır. */
        fun now(c: Context) {
            WorkManager.getInstance(c).enqueueUniqueWork(
                "logolar-hemen", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<LogoWork>().setConstraints(NET).build()
            )
        }
    }
}
