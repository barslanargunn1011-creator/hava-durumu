package com.barslan.eposta

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Mektup'un ince çizgili ikon takımı: hepsi 24'lük ızgarada, aynı kalınlıkta. Liste, menü, çubuklar ve bildirim aynı çizimleri kullanır. */
enum class Im(val yol: String) {
    ARA("M4 10.5a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0-13 0zM15.3 15.3 20.5 20.5"),
    ARSIV("M4 4h16a1.5 1.5 0 0 1 1.5 1.5v2a1.5 1.5 0 0 1 -1.5 1.5h-16a1.5 1.5 0 0 1 -1.5 -1.5v-2a1.5 1.5 0 0 1 1.5 -1.5zM4.5 9v9a2 2 0 0 0 2 2h11a2 2 0 0 0 2-2V9M10 13h4"),
    ARTI("M12 5v14M5 12h14"),
    AYAR("M4 7h9M18 7h2M4 17h2M11 17h9M13 7a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0zM6 17a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0z"),
    BILGI("M2.5 12a9.5 9.5 0 1 0 19 0a9.5 9.5 0 1 0-19 0zM12 16.5v-5M12 7.7v.1"),
    COP("M3.5 6h17M8.5 6V4a1.5 1.5 0 0 1 1.5-1.5h4A1.5 1.5 0 0 1 15.5 4v2M18.5 6l-.8 13.2a2 2 0 0 1-2 1.9H8.3a2 2 0 0 1-2-1.9L5.5 6M10 11v5.5M14 11v5.5"),
    EK("M21 11.2l-8.9 8.9a5.7 5.7 0 0 1-8.1-8.1l8.9-8.9a3.8 3.8 0 0 1 5.4 5.4l-8.9 8.9a1.9 1.9 0 0 1-2.7-2.7l8.2-8.2"),
    FORUM("M20.5 11.5a8 8 0 0 1-8.5 8 9 9 0 0 1-3.6-.7L3.5 20.5l1.5-4.2a7.6 7.6 0 0 1-1.5-4.8 8 8 0 0 1 8.5-8 8 8 0 0 1 8.5 8z"),
    GELEN("M22 12h-6l-2 3h-4l-2-3H2M5.5 5.1 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.5-6.9A2 2 0 0 0 16.7 4H7.3a2 2 0 0 0-1.8 1.1z"),
    GENEAL("M3 9.5h11.5a6 6 0 0 1 0 12H8M7.5 5 3 9.5 7.5 14"),
    GERI("M14.5 5l-7 7 7 7"),
    GONDER("M21.5 2.5 10.8 13.2M21.5 2.5 14.7 21.5l-3.9-8.3-8.3-3.9z"),
    GORUNUM("M2.5 12a9.5 9.5 0 1 0 19 0a9.5 9.5 0 1 0-19 0zM12 2.5v19M12 7l7.5-.5M12 12h9.4M12 17l7.5.5"),
    HEPSI("M10.5 7.5h8a3 3 0 0 1 3 3v8a3 3 0 0 1 -3 3h-8a3 3 0 0 1 -3 -3v-8a3 3 0 0 1 3 -3zM4.5 16.5a2 2 0 0 1-2-2v-10a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2M11.2 14.7l2.3 2.3 4.3-4.6"),
    ILERI("M9.5 5l7 7-7 7"),
    ILET("M15 14l5-5-5-5M20 9H9.5a5.5 5.5 0 0 0 0 11H13"),
    INDIR("M12 3.5v12M7 10.5l5 5 5-5M4 20.5h16"),
    KALEM("M12 20.5h9M16.5 3.6a2.1 2.1 0 0 1 3 3L7.5 18.6l-4 1 1-4z"),
    KAPAT("M5.5 5.5l13 13M18.5 5.5l-13 13"),
    KISI("M8 7.5a4 4 0 1 0 8 0a4 4 0 1 0-8 0zM4.5 21v-1.5A4.5 4.5 0 0 1 9 15h6a4.5 4.5 0 0 1 4.5 4.5V21"),
    KLASOR("M20 19.5H4a2 2 0 0 1-2-2v-12a2 2 0 0 1 2-2h4.6a2 2 0 0 1 1.7.9l.9 1.3a2 2 0 0 0 1.7.9H20a2 2 0 0 1 2 2v8.9a2 2 0 0 1-2 2z"),
    MENU("M4 6.5h16M4 12h16M4 17.5h10"),
    NOKTA3("M5 12h.1M12 12h.1M19 12h.1"),
    OKUNDU("M21.5 9.5V18a2 2 0 0 1-2 2h-15a2 2 0 0 1-2-2V9.5l8.4-5.6a2 2 0 0 1 2.2 0zM2.5 9.5l8.4 5.2a2 2 0 0 0 2.2 0l8.4-5.2"),
    SAAT("M2.5 12a9.5 9.5 0 1 0 19 0a9.5 9.5 0 1 0 -19 0zM12 6.5V12l3.7 2.2"),
    SOSYAL("M5 7.5a4 4 0 1 0 8 0a4 4 0 1 0 -8 0zM2 21v-1.5A4.5 4.5 0 0 1 6.5 15h5a4.5 4.5 0 0 1 4.5 4.5V21M16 3.7a4 4 0 0 1 0 7.6M22 21v-1.5a4.5 4.5 0 0 0-3.3-4.3"),
    SPAM("M8 2.5h8L21.5 8v8L16 21.5H8L2.5 16V8zM12 7.5v5M12 16.3v.1"),
    SUPURGE("M19.5 4.5 12.7 11.3M9.3 9.3l5.4 5.4-2 5.8a1 1 0 0 1-1.6.4L3.1 12.9a1 1 0 0 1 .4-1.6zM6.5 16.3l2.3-2.3"),
    TANITIM("M12.6 2.6A2 2 0 0 0 11.2 2H4a2 2 0 0 0-2 2v7.2a2 2 0 0 0 .6 1.4l8.7 8.7a2.4 2.4 0 0 0 3.4 0l6.6-6.6a2.4 2.4 0 0 0 0-3.4zM7.5 7.5h.1"),
    TASLAK("M14.5 2.5H6.5a2 2 0 0 0-2 2v15a2 2 0 0 0 2 2h11a2 2 0 0 0 2-2v-12zM14.5 2.5v5h5M8.5 13h7M8.5 17h4.5"),
    TIK("M4.5 12.5l5 5L19.5 7"),
    UYARI("M12 3l9.5 16.5a1 1 0 0 1-.9 1.5H3.4a1 1 0 0 1-.9-1.5zM12 9.5v4.5M12 17.3v.1"),
    YANIT("M9 14 4 9l5-5M4 9h10.5a5.5 5.5 0 0 1 0 11H11"),
    YENILE("M20.5 12a8.5 8.5 0 1 1-2.5-6L20.5 8.5M20.5 3.5v5h-5"),
    YILDIZ("M12 2.5l2.95 5.98 6.6.96-4.78 4.65 1.13 6.57L12 17.56l-5.9 3.1 1.13-6.57L2.45 9.44l6.6-.96z"),
    ZARF("M4.5 4.5h15a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2h-15a2 2 0 0 1-2-2v-11a2 2 0 0 1 2-2zM3 7l7.9 5.3a2 2 0 0 0 2.2 0L21 7")
}

@Composable
fun Simge(i: Im, renk: Color, boy: Dp = 24.dp, m: Modifier = Modifier, dolu: Boolean = false) {
    val yol = remember(i) { PathParser().parsePathString(i.yol).toPath() }
    Canvas(m.size(boy)) { scale(size.width / 24f, Offset.Zero) { if (dolu) drawPath(yol, renk); drawPath(yol, renk, style = Stroke(if (i == Im.NOKTA3) 2.8f else 1.75f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
}
