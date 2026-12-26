package com.expressive.keyboard

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.ShortText
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

// Özgün projede olmayan, bizim eklediğimiz özellikler: kısayollar, hazır yanıtlar, çevrimdışı mod.

/** Kullanıcının kısayolları: "adr" yazıp boşluğa basınca açık adres. */
object Kisayollar {
    const val AYAR = "kisayollar"

    fun oku(context: Context): Map<String, String> = runCatching {
        val o = JSONObject(KeyboardPrefs.prefs(context).getString(AYAR, null) ?: return emptyMap())
        LinkedHashMap<String, String>().apply { for (k in o.keys()) put(k, o.getString(k)) }
    }.getOrDefault(emptyMap())

    private fun yaz(context: Context, m: Map<String, String>) {
        val o = JSONObject()
        for ((k, v) in m) o.put(k, v)
        KeyboardPrefs.edit(context) { putString(AYAR, o.toString()) }
        PluginRepository.kisayollariKur(context)
    }

    /** Boşluksuz, küçük harfli kısayol; geçersizse null. */
    fun duzelt(ham: String): String? = ham.trim().replace('I', 'ı').replace('İ', 'i').lowercase()
        .takeIf { k -> k.length in 1..24 && k.none { it.isWhitespace() } }

    /** Var olan kısayollar korunur; eklenen sayısını döndürür. */
    fun topluEkle(context: Context, yeni: Map<String, String>): Int {
        val m = LinkedHashMap(oku(context))
        val once = m.size
        for ((k, v) in yeni) duzelt(k)?.let { if (v.isNotBlank()) m.putIfAbsent(it, v) }
        if (m.size > once) yaz(context, m)
        return m.size - once
    }

    fun ekle(context: Context, kisa: String, uzun: String) {
        val k = duzelt(kisa) ?: return
        if (uzun.isBlank()) return
        yaz(context, oku(context) + (k to uzun))
    }

    fun sil(context: Context, kisa: String) = yaz(context, oku(context) - kisa)
}

/** Hazır yanıtlar: panonun üstünde sabit duran metinler. */
object HazirYanit {
    /** Klavye açıkken liste değişirse yeniden okusun. */
    @Volatile var degisti: (() -> Unit)? = null

    private fun p(context: Context) = context.getSharedPreferences(WordPredictorEngine.DATA_PREFS, Context.MODE_PRIVATE)

    fun oku(context: Context): List<String> = runCatching {
        val a = JSONArray(p(context).getString("pinned_clips", "[]"))
        List(a.length()) { a.getString(it) }
    }.getOrDefault(emptyList())

    private fun yaz(context: Context, l: List<String>) {
        p(context).edit().putString("pinned_clips", JSONArray(l).toString()).apply()
        degisti?.invoke()
    }

    fun ekle(context: Context, metin: String) { if (metin.isNotBlank()) yaz(context, (listOf(metin) + oku(context)).distinct()) }
    fun sil(context: Context, metin: String) = yaz(context, oku(context) - metin)
}

/** Çevrimdışı mod: açıkken klavye internete hiç çıkmaz (çeviri ve GIF kapanır). */
object Ag {
    @Volatile var kapali = false

    fun denetle() { if (kapali) throw java.io.IOException("Çevrimdışı mod açık") }
}

@Composable
internal fun KisayolPage() {
    val context = LocalContext.current
    var kisayollar by remember { mutableStateOf(Kisayollar.oku(context)) }
    var yanitlar by remember { mutableStateOf(HazirYanit.oku(context).filterNot { ClipImages.isImage(it) }) }
    var duzenlenen by remember { mutableStateOf<Pair<String, String>?>(null) }
    var yanitEkle by remember { mutableStateOf(false) }

    InfoCard(
        Icons.Rounded.ShortText,
        "Kısa bir harf grubu yazıp boşluğa basın, yerine uzun metin gelsin: “iban” → IBAN’ınız, “adr” → açık adresiniz. Metinde {date} bugünün tarihini, {time} saati yazar."
    )
    SettingsSection("Kısayollar") {
        ActionItem(Icons.Rounded.Add, "Kısayol ekle", null, onClick = { duzenlenen = "" to "" })
        kisayollar.forEach { (k, v) ->
            Satir(k, v, { duzenlenen = k to v }) { Kisayollar.sil(context, k); kisayollar = Kisayollar.oku(context) }
        }
    }
    SettingsSection("Hazır yanıtlar") {
        ActionItem(Icons.Rounded.PushPin, "Hazır yanıt ekle", "Panonun en üstünde durur, dokununca yazılır; silinmez", onClick = { yanitEkle = true })
        yanitlar.forEach { y ->
            Satir(y, null, null) { HazirYanit.sil(context, y); yanitlar = HazirYanit.oku(context).filterNot { ClipImages.isImage(it) } }
        }
    }
    duzenlenen?.let { (eskiK, eskiV) ->
        var k by remember(eskiK) { mutableStateOf(eskiK) }
        var v by remember(eskiK) { mutableStateOf(eskiV) }
        AlertDialog(
            onDismissRequest = { duzenlenen = null },
            title = { Text(if (eskiK.isEmpty()) "Yeni kısayol" else "Kısayolu düzenle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(k, { k = it }, Modifier.fillMaxWidth(), label = { Text("Kısa yazım") }, singleLine = true, shape = RoundedCornerShape(16.dp))
                    OutlinedTextField(v, { v = it }, Modifier.fillMaxWidth(), label = { Text("Yerine gelecek metin") }, maxLines = 5, shape = RoundedCornerShape(16.dp))
                }
            },
            confirmButton = {
                Button(enabled = Kisayollar.duzelt(k) != null && v.isNotBlank(), onClick = {
                    if (eskiK.isNotEmpty() && Kisayollar.duzelt(k) != eskiK) Kisayollar.sil(context, eskiK)
                    Kisayollar.ekle(context, k, v)
                    kisayollar = Kisayollar.oku(context)
                    duzenlenen = null
                }) { Text("Kaydet") }
            },
            dismissButton = { TextButton(onClick = { duzenlenen = null }) { Text("Vazgeç") } }
        )
    }
    if (yanitEkle) {
        var m by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { yanitEkle = false },
            title = { Text("Yeni hazır yanıt") },
            text = { OutlinedTextField(m, { m = it }, Modifier.fillMaxWidth(), label = { Text("Metin") }, maxLines = 5, shape = RoundedCornerShape(16.dp)) },
            confirmButton = {
                Button(enabled = m.isNotBlank(), onClick = {
                    HazirYanit.ekle(context, m.trim())
                    yanitlar = HazirYanit.oku(context).filterNot { ClipImages.isImage(it) }
                    yanitEkle = false
                }) { Text("Kaydet") }
            },
            dismissButton = { TextButton(onClick = { yanitEkle = false }) { Text("Vazgeç") } }
        )
    }
}

@Composable
private fun Satir(baslik: String, alt: String?, ac: (() -> Unit)?, sil: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    GroupItem(onClick = ac) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(baslik, style = MaterialTheme.typography.titleMedium, color = cs.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (alt != null) Text(alt, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = sil) { Icon(Icons.Rounded.Close, "Sil") }
        }
    }
}
