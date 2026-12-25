package com.barslan.abonelik

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** Alt menü sekmelerinin ikonları: Özet, Abonelik, Fatura, Kartlar, Ödemeler, Harcama, Ayarlar. */
val NAV_ICONS: List<ImageVector> = listOf(
    Icons.Rounded.Dashboard, Icons.Rounded.Subscriptions, Icons.Rounded.Receipt,
    Icons.Rounded.CreditCard, Icons.Rounded.Payments, Icons.Rounded.ShoppingCart, Icons.Rounded.Settings
)

/** Abonelik ya da faturanın ikonu: önce fatura türü, yoksa kategori. */
fun subIcon(s: Sub): ImageVector = when (s.name) {
    "Elektrik" -> Icons.Rounded.Bolt
    "Su" -> Icons.Rounded.WaterDrop
    "Doğalgaz" -> Icons.Rounded.LocalFireDepartment
    "İnternet" -> Icons.Rounded.Wifi
    "Cep telefonu" -> Icons.Rounded.PhoneAndroid
    "Ev telefonu" -> Icons.Rounded.Phone
    "Aidat" -> Icons.Rounded.Apartment
    "Kira" -> Icons.Rounded.House
    "Kredi kartı" -> Icons.Rounded.CreditCard
    "Kredi" -> Icons.Rounded.AccountBalance
    "Sigorta" -> Icons.Rounded.Shield
    else -> when (s.category) {
        "Video" -> Icons.Rounded.Movie
        "Müzik" -> Icons.Rounded.MusicNote
        "Oyun" -> Icons.Rounded.SportsEsports
        "Yazılım" -> Icons.Rounded.Code
        "Bulut" -> Icons.Rounded.CloudQueue
        "Haber/Kitap" -> Icons.Rounded.MenuBook
        "Spor" -> Icons.Rounded.FitnessCenter
        "Alışveriş" -> Icons.Rounded.ShoppingBag
        "Telefon/İnternet" -> Icons.Rounded.Wifi
        "Kredi kartı" -> Icons.Rounded.CreditCard
        "Fatura" -> Icons.Rounded.Receipt
        "Eğitim" -> Icons.Rounded.School
        else -> Icons.Rounded.Subscriptions
    }
}

/** Harcama kategorisinin ikonu. */
fun expenseVector(cat: String): ImageVector = when (cat) {
    "Market" -> Icons.Rounded.ShoppingCart
    "Yemek" -> Icons.Rounded.Restaurant
    "Kafe" -> Icons.Rounded.LocalCafe
    "Ulaşım" -> Icons.Rounded.DirectionsBus
    "Akaryakıt" -> Icons.Rounded.LocalGasStation
    "Giyim" -> Icons.Rounded.Checkroom
    "Sağlık" -> Icons.Rounded.LocalHospital
    "Ev" -> Icons.Rounded.Home
    "Elektronik" -> Icons.Rounded.Devices
    "Eğlence" -> Icons.Rounded.LocalActivity
    "Hediye" -> Icons.Rounded.CardGiftcard
    "Eğitim" -> Icons.Rounded.School
    "Kişisel bakım" -> Icons.Rounded.Spa
    "Evcil hayvan" -> Icons.Rounded.Pets
    else -> Icons.Rounded.Payments
}

/** Renkli gradyan kutu içinde beyaz ikon. */
@Composable
fun IconTile(icon: ImageVector, color: Color, size: Int = 40) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size / 3).dp))
            .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.72f)))),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size((size * 0.5f).dp)) }
}
