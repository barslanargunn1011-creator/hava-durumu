package com.barslan.piyasa

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

// =====================================================================
// Cüzdan: elindeki altın ve dövizin miktarını kaydeder, toplam değerini
// güncel alış kuruyla hesaplar. Veriler yalnızca telefonda tutulur.
// =====================================================================

data class Holding(val name: String, val qty: Double)

/** Cüzdana eklenebilen kalemler: altın ve döviz (ons hariç, çünkü ons dolar cinsinden). */
val WALLET_ITEMS = (GOLD + FX).filter { !it.usd }

/** Miktarın birimi: çeyrek/yarım adet, gram altın gram, döviz para birimi. */
fun unitOf(name: String): String = when (name) {
    "Çeyrek Altın", "Yarım Altın", "Tam Altın", "Cumhuriyet" -> "adet"
    "Gram Altın", "22 Ayar Bilezik", "Gümüş (gram)" -> "gr"
    "Dolar" -> "$"
    "Euro" -> "€"
    "Sterlin" -> "£"
    else -> "birim"
}

private fun fmtNum(v: Double, decimals: Boolean = true): String =
    String.format(Locale("tr", "TR"), if (decimals && v % 1.0 != 0.0) "%,.2f" else "%,.0f", v)

object Wallet {
    private fun prefs(c: Context) = c.getSharedPreferences("cuzdan", Context.MODE_PRIVATE)

    fun list(c: Context): List<Holding> = runCatching {
        val arr = JSONArray(prefs(c).getString("items", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Holding(o.getString("name"), o.getDouble("qty"))
        }
    }.getOrDefault(emptyList())

    private fun save(c: Context, items: List<Holding>) {
        val arr = JSONArray()
        items.forEach { arr.put(JSONObject().put("name", it.name).put("qty", it.qty)) }
        prefs(c).edit().putString("items", arr.toString()).apply()
    }

    /** Aynı kalem varsa miktarını değiştirir, yoksa ekler. */
    fun put(c: Context, name: String, qty: Double) = save(c, list(c).filter { it.name != name } + Holding(name, qty))

    fun remove(c: Context, name: String) = save(c, list(c).filter { it.name != name })
}

private val W_CARD = Color(0xFF16202A)
private val W_MUTED = Color(0xFF8D9AA8)
private val W_GOLD = Color(0xFFFFD36B)

@Composable
fun WalletPanel(quotes: Map<String, Quote>) {
    val context = LocalContext.current
    var list by remember { mutableStateOf(Wallet.list(context)) }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Holding?>(null) }

    val values = list.map { it to (quotes[it.name]?.buy ?: 0.0) * it.qty }
    val total = values.sumOf { it.second }
    val usdRate = quotes["Dolar"]?.buy ?: 0.0
    val eurRate = quotes["Euro"]?.buy ?: 0.0

    LazyColumn {
        item {
            GoldHero(Modifier.padding(vertical = 4.dp)) {
                Text("Toplam değer", color = Color(0xFF14110A).copy(alpha = 0.75f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (total > 0) "₺" + fmtNum(total, false) else "—",
                    color = Color(0xFF14110A), fontSize = 34.sp, fontWeight = FontWeight.Bold
                )
                val other = listOfNotNull(
                    if (usdRate > 0) "$" + fmtNum(total / usdRate, false) else null,
                    if (eurRate > 0) "€" + fmtNum(total / eurRate, false) else null
                )
                if (other.isNotEmpty() && total > 0) {
                    Text("≈ " + other.joinToString("  ·  "), color = Color(0xFF14110A).copy(alpha = 0.8f), fontSize = 14.sp)
                }
                Text(
                    "Alış fiyatıyla hesaplanır, yani bozdurursan alacağın tutar. Yatırım tavsiyesi değildir.",
                    color = Color(0xFF14110A).copy(alpha = 0.7f), fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
        if (list.isEmpty()) {
            item {
                Text(
                    "Henüz bir şey eklemedin. Çeyrek, gram altın, bilezik ya da döviz ekle; değeri güncel kurla hesaplanır.",
                    color = W_MUTED, fontSize = 14.sp, modifier = Modifier.padding(vertical = 14.dp)
                )
            }
        }
        items(values) { (h, v) ->
            val q = quotes[h.name]
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(W_CARD)
                    .clickable { editing = h }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ItemTile(h.name)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(h.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(
                        fmtNum(h.qty) + " " + unitOf(h.name) + (q?.let { "  ·  birim " + money(it.buy, false) } ?: ""),
                        color = W_MUTED, fontSize = 12.sp
                    )
                }
                Text(
                    if (q == null) "—" else "₺" + fmtNum(v, false),
                    color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
            }
        }
        item {
            Text(
                "+ Ekle",
                Modifier.padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).background(W_GOLD.copy(alpha = 0.18f))
                    .clickable { adding = true }.padding(horizontal = 14.dp, vertical = 10.dp),
                color = W_GOLD, fontSize = 15.sp, fontWeight = FontWeight.Bold
            )
        }
    }

    if (adding) {
        var pick by remember { mutableStateOf(WALLET_ITEMS.first().name) }
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Cüzdana ekle") },
            text = {
                Column {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WALLET_ITEMS.forEach { w ->
                            Text(
                                w.name,
                                Modifier.clip(RoundedCornerShape(14.dp))
                                    .background(if (pick == w.name) W_GOLD.copy(alpha = 0.25f) else Color(0x22FFFFFF))
                                    .clickable { pick = w.name }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                color = if (pick == w.name) W_GOLD else Color.White, fontSize = 14.sp
                            )
                        }
                    }
                    OutlinedTextField(
                        text, { text = it }, singleLine = true,
                        label = { Text("Miktar (${unitOf(pick)})") },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val v = parseNumber(text)
                    if (v > 0) {
                        Wallet.put(context, pick, v)
                        list = Wallet.list(context)
                        adding = false
                    }
                }) { Text("Ekle") }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Vazgeç") } }
        )
    }

    editing?.let { h ->
        var text by remember(h.name) {
            mutableStateOf(if (h.qty % 1.0 == 0.0) h.qty.toLong().toString() else h.qty.toString())
        }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(h.name) },
            text = {
                Column {
                    OutlinedTextField(
                        text, { text = it }, singleLine = true,
                        label = { Text("Miktar (${unitOf(h.name)})") },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    Text(
                        "Sil",
                        Modifier.padding(top = 12.dp).clickable {
                            Wallet.remove(context, h.name)
                            list = Wallet.list(context)
                            editing = null
                        }.padding(6.dp),
                        color = Color(0xFFFF6B6B), fontSize = 14.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val v = parseNumber(text)
                    if (v > 0) {
                        Wallet.put(context, h.name, v)
                        list = Wallet.list(context)
                        editing = null
                    }
                }) { Text("Kaydet") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Vazgeç") } }
        )
    }
}
