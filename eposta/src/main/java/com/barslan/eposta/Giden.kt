package com.barslan.eposta

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.mail.AuthenticationFailedException
import org.json.JSONArray
import org.json.JSONObject

/** Gönderilmeyi bekleyen ileti. [hata]: gönderilemediyse nedeni. */
class Bekleyen(val id: String, val taslak: Taslak, val zaman: Long, val hata: String?)

/**
 * Giden kutusu. Her ileti kendi klasöründe durur; durumu dosya adıdır:
 * bekliyor.json, gidiyor.json ya da hata.json. Ad değiştirme tek adımda olduğu için
 * "Geri al" ile gönderim aynı anda olursa yalnızca biri kazanır.
 */
object Giden {
    const val GERI_AL = 8000L
    private fun kok(c: Context) = File(c.filesDir, "giden").apply { mkdirs() }

    fun ekle(c: Context, t: Taslak, zaman: Long): String {
        val id = UUID.randomUUID().toString()
        val k = File(kok(c), id).apply { mkdirs() }
        val ekler = t.ekler.mapIndexed { i, f -> File(k, "$i").apply { mkdirs() }.let { File(it, f.name) }.also { f.copyTo(it, true) } }
        val tmp = File(k, "yeni.tmp")
        tmp.writeText(yaz(t.copy(ekler = ekler)).put("zaman", zaman).toString())
        check(tmp.renameTo(File(k, "bekliyor.json"))) { "ileti saklanamadı" }
        kur(c, id, zaman)
        return id
    }

    private fun kur(c: Context, id: String, zaman: Long) {
        WorkManager.getInstance(c).enqueueUniqueWork("giden-$id", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<Gonderici>().setInputData(workDataOf("id" to id))
                .setInitialDelay((zaman - System.currentTimeMillis()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }

    /** Göndermeyi iptal edip iletiyi yazma ekranına verir. Gönderim başladıysa null. */
    fun geriAl(c: Context, id: String): Taslak? {
        val k = File(kok(c), id)
        val alinan = File(k, "alindi.json")
        if (!File(k, "bekliyor.json").renameTo(alinan) && !File(k, "hata.json").renameTo(alinan)) return null
        WorkManager.getInstance(c).cancelUniqueWork("giden-$id")
        val t = runCatching { oku(JSONObject(alinan.readText())) }.getOrNull() ?: return null
        // Ekler yazma ekranı kapanana kadar gerekli olduğundan geçici klasöre alınır
        val ekler = t.ekler.mapIndexed { i, f -> File(c.cacheDir, "gonderilecek/$id/$i/${f.name}").also { h -> h.parentFile?.mkdirs(); f.copyTo(h, true) } }
        k.deleteRecursively()
        return t.copy(ekler = ekler)
    }

    fun liste(c: Context): List<Bekleyen> = kok(c).listFiles().orEmpty().mapNotNull { k ->
        val f = listOf("bekliyor.json", "hata.json").map { File(k, it) }.firstOrNull { it.exists() } ?: return@mapNotNull null
        runCatching { val o = JSONObject(f.readText()); Bekleyen(k.name, oku(o), o.getLong("zaman"), if (f.name == "hata.json") o.optString("hata", "Gönderilemedi") else null) }.getOrNull()
    }.sortedBy { it.zaman }

    internal fun klasor(c: Context, id: String) = File(kok(c), id)

    fun yaz(t: Taslak): JSONObject = JSONObject().put("hesap", t.hesap).put("kime", t.kime).put("bilgi", t.bilgi).put("gizli", t.gizli).put("konu", t.konu)
        .put("metin", t.metin).put("ekler", JSONArray(t.ekler.map { it.path })).put("yanitId", t.yanitId).put("referans", t.referans)
        .put("tk", t.taslakKlasor).put("tu", t.taslakUid)

    fun oku(o: JSONObject): Taslak {
        val e = o.getJSONArray("ekler")
        return Taslak(o.getString("hesap"), o.getString("kime"), o.getString("bilgi"), o.getString("gizli"), o.getString("konu"), o.getString("metin"),
            (0 until e.length()).map { File(e.getString(it)) }.filter { it.exists() }, o.getString("yanitId"), o.getString("referans"), o.optString("tk"), o.optLong("tu"))
    }
}

class Gonderici(c: Context, p: WorkerParameters) : Worker(c, p) {
    override fun doWork(): Result {
        val c = applicationContext
        val k = Giden.klasor(c, inputData.getString("id") ?: return Result.success())
        val bekliyor = File(k, "bekliyor.json"); val gidiyor = File(k, "gidiyor.json")
        // Önceki deneme yarıda kesildiyse posta gitmiş olabilir; iki kez göndermektense sorulur
        if (gidiyor.exists()) return basarisiz(c, k, gidiyor, "Gönderim yarıda kesildi. Gönderilenler kutusuna bak, yoksa yeniden gönder.")
        if (!bekliyor.renameTo(gidiyor)) return Result.success()
        val t = runCatching { Giden.oku(JSONObject(gidiyor.readText())) }.getOrNull() ?: return basarisiz(c, k, gidiyor, "İleti okunamadı")
        val h = Hesaplar.oku(c).firstOrNull { it.id == t.hesap } ?: return basarisiz(c, k, gidiyor, "Hesap kaldırılmış")
        return try {
            Posta.gonder(h, t.gonderi())
            if (t.taslakUid > 0) runCatching { Posta.taslakSil(h, t.taslakKlasor, t.taslakUid) }
            k.deleteRecursively()
            M.gidenDegisti()
            Result.success()
        } catch (e: Exception) {
            val kalici = e is AuthenticationFailedException || e is Posta.SifreYok || e is javax.mail.internet.AddressException || e is javax.mail.SendFailedException || runAttemptCount >= 5
            if (kalici) basarisiz(c, k, gidiyor, Posta.hata(e)) else { gidiyor.renameTo(bekliyor); Result.retry() }
        }
    }

    private fun basarisiz(c: Context, k: File, f: File, neden: String): Result {
        runCatching { val o = JSONObject(f.readText()); f.writeText(o.put("hata", neden).toString()) }
        f.renameTo(File(k, "hata.json"))
        Kontrol.uyar(c, "E-posta gönderilemedi", neden)
        M.gidenDegisti()
        return Result.success()
    }
}
