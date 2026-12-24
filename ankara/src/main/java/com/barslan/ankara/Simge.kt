package com.barslan.ankara

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Ana ekrandaki simge: her biri manifestteki bir activity-alias. */
private object Simge {
    private fun ad(c: Context, s: String) = ComponentName(c.packageName, "com.barslan.ankara.$s")
    fun kart(c: Context) = c.packageManager.getComponentEnabledSetting(ad(c, "SimgeKart")) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    fun sec(c: Context, kart: Boolean) {
        val pm = c.packageManager
        // Önce yenisi açılır; uygulama hiçbir an simgesiz kalmaz
        val (ac, kapat) = if (kart) "SimgeKart" to "SimgeOtobus" else "SimgeOtobus" to "SimgeKart"
        pm.setComponentEnabledSetting(ad(c, ac), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        pm.setComponentEnabledSetting(ad(c, kapat), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    }
}

@Composable
fun SimgeSecici() {
    val c = LocalContext.current; val p = LocalPal.current
    var kart by remember { mutableStateOf(Simge.kart(c)) }
    Row(Modifier.fillMaxWidth().glass(p).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        listOf(Triple(false, "Otobüs", R.drawable.ic_launcher_background to R.drawable.ic_launcher_foreground), Triple(true, "Kart", R.drawable.ic_kart_background to R.drawable.ic_kart_foreground)).forEach { (k, ad, r) ->
            val on = k == kart; val s = RoundedCornerShape(18.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(68.dp).clip(s).border(3.dp, if (on) p.accent else Color.Transparent, s).padding(5.dp).clip(RoundedCornerShape(14.dp)).clickable {
                    if (!on) { Simge.sec(c, k); kart = k; Toast.makeText(c, "Uygulama kapanır; simge birkaç saniyede değişir", Toast.LENGTH_LONG).show() }
                }, contentAlignment = Alignment.Center) {
                    // Uyarlanır simgenin görünen orta alanı: 108'de 72
                    Image(painterResource(r.first), null, Modifier.requiredSize(87.dp)); Image(painterResource(r.second), ad, Modifier.requiredSize(87.dp))
                }
                Text(ad, Modifier.padding(top = 6.dp), color = if (on) p.accent else p.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
