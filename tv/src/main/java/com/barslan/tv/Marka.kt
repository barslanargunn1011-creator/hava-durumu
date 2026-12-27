package com.barslan.tv

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Her ekranın başındaki ad: seçili simge ve "Prizma Home". */
@Composable
fun Marka(boy: Dp = 34.dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val acik = remember { Simge.acikMi(ctx) }
    val yazi = with(LocalDensity.current) { (boy * 0.56f).toSp() }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        // Simgenin güvenli alanı kadar büyütülür; kenardaki boşluk kırpılır.
        Box(Modifier.size(boy).clip(RoundedCornerShape(boy * 0.3f))) {
            Image(painterResource(if (acik) R.drawable.ic_arka_acik else R.drawable.ic_arka), null, Modifier.fillMaxSize().scale(1.45f))
            Image(painterResource(if (acik) R.drawable.ic_on_acik else R.drawable.ic_on), null, Modifier.fillMaxSize().scale(1.45f))
        }
        Spacer(Modifier.width(boy * 0.28f))
        Text("Prizma", fontSize = yazi, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.width(boy * 0.14f))
        Text("Home", fontSize = yazi, fontWeight = FontWeight.Normal, color = Dim, maxLines = 1)
    }
}
