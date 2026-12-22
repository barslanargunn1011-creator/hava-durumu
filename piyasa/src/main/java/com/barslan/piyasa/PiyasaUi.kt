package com.barslan.piyasa

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Her kalemin ikonu. */
fun itemIcon(name: String): ImageVector = when (name) {
    "Gram Altın" -> Icons.Rounded.MonetizationOn
    "Çeyrek Altın", "Yarım Altın", "Tam Altın" -> Icons.Rounded.Paid
    "Cumhuriyet" -> Icons.Rounded.Stars
    "Ons ($)" -> Icons.Rounded.Diamond
    "22 Ayar Bilezik" -> Icons.Rounded.Watch
    "Gümüş (gram)" -> Icons.Rounded.Lens
    "Dolar", "Kanada Doları" -> Icons.Rounded.AttachMoney
    "Euro" -> Icons.Rounded.Euro
    "Sterlin" -> Icons.Rounded.CurrencyPound
    "İsviçre Frangı" -> Icons.Rounded.CurrencyFranc
    "Riyal" -> Icons.Rounded.Payments
    "Ruble" -> Icons.Rounded.CurrencyRuble
    "Japon Yeni" -> Icons.Rounded.CurrencyYen
    else -> Icons.Rounded.Paid
}

/** Altın kalemleri sarı, gümüş gri, dövizler mavi. */
fun itemColor(name: String): Color = when {
    name.startsWith("Gümüş") -> Color(0xFFC3CCD6)
    name.contains("Altın") || name.contains("Bilezik") || name.contains("Cumhuriyet") || name.startsWith("Ons") -> Color(0xFFFFD36B)
    else -> Color(0xFF6FD3FF)
}

/** Kalem için renkli gradyan kutu içinde koyu ikon. */
@Composable
fun ItemTile(name: String, size: Int = 44) {
    val c = itemColor(name)
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(c, c.copy(alpha = 0.55f)))),
        contentAlignment = Alignment.Center
    ) { Icon(itemIcon(name), null, tint = Color(0xFF14110A), modifier = Modifier.size((size * 0.52f).dp)) }
}

/** Altın gradyanlı öne çıkan kart; içerik koyu renk yazılır. */
@Composable
fun GoldHero(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().shadow(18.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFFFE08A), Color(0xFFE0A526), Color(0xFF9A6A12)))).padding(20.dp),
        content = content
    )
}

val TAB_NAMES = listOf("Altın", "Döviz", "Cüzdan")
val TAB_ICONS: List<ImageVector> = listOf(Icons.Rounded.MonetizationOn, Icons.Rounded.CurrencyExchange, Icons.Rounded.AccountBalanceWallet)

/** Üç sekmeli hap çubuğu; seçili sekme altın gradyanlı. */
@Composable
fun TabBar(tab: Int, onTab: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Color(0xFF16202A)).padding(5.dp)) {
        TAB_NAMES.forEachIndexed { i, t ->
            val on = tab == i
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(50))
                    .then(if (on) Modifier.background(Brush.horizontalGradient(listOf(Color(0xFFFFD36B), Color(0xFFE0A526)))) else Modifier)
                    .clickable { onTab(i) }.padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(TAB_ICONS[i], t, tint = if (on) Color(0xFF14110A) else Color(0xFF8D9AA8), modifier = Modifier.size(18.dp))
                Text(t, Modifier.padding(start = 6.dp), color = if (on) Color(0xFF14110A) else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
