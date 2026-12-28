package com.barslan.kurgu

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

/** Çizgi simgeler; 24'lük ızgara, öbür uygulamalarla aynı kalınlık. [dolu] olanlar içi dolu çizilir. */
enum class S(val yol: String, val dolu: Boolean = false) {
    GERI("M15,4.5 L7.5,12 L15,19.5"), ARTI("M12,5 V19 M5,12 H19"), KAPAT("M6,6 L18,18 M18,6 L6,18"), TAMAM("M5,12.5 L9.8,17.2 L19,7"),
    OYNAT("M8,5.2 L18.5,12 L8,18.8 Z", true), DUR("M7,5 H10 V19 H7 Z M14,5 H17 V19 H14 Z", true),
    GERIAL("M8,5 L4,9 L8,13 M4,9 H14.5 A5.5,5.5 0 0 1 14.5,20 H10"), ILERIAL("M16,5 L20,9 L16,13 M20,9 H9.5 A5.5,5.5 0 0 0 9.5,20 H14"),
    COP("M4,6.5 H20 M9,6.5 L9.5,4 H14.5 L15,6.5 M6,6.5 L7,20 H17 L18,6.5 M10,10 V16.5 M14,10 V16.5"),
    BOL("M12,3 V21 M8.5,6 H5.5 A1.5,1.5 0 0 0 4,7.5 V16.5 A1.5,1.5 0 0 0 5.5,18 H8.5 M15.5,6 H18.5 A1.5,1.5 0 0 1 20,7.5 V16.5 A1.5,1.5 0 0 1 18.5,18 H15.5"),
    HIZ("M4.4,17 A9,9 0 1 1 19.6,17 M12,14 L16,8.5 M12,14 m-1.2,0 a1.2,1.2 0 1 0 2.4,0 a1.2,1.2 0 1 0 -2.4,0"), SES("M3.5,9 H7 L11.5,5 V19 L7,15 H3.5 Z M15,9 A4.2,4.2 0 0 1 15,15 M17.8,6.2 A8.2,8.2 0 0 1 17.8,17.8"),
    NOTA("M9,17.5 V5.5 L19,3.5 V15.5 M9,17.5 m-5,0 a2.5,2.5 0 1 0 5,0 a2.5,2.5 0 1 0 -5,0 M19,15.5 m-5,0 a2.5,2.5 0 1 0 5,0 a2.5,2.5 0 1 0 -5,0"),
    YAZI("M5,7 V4.5 H19 V7 M12,4.5 V19.5 M9,19.5 H15"), CIKARTMA("M20.5,12.5 A8.5,8.5 0 1 1 11.5,3.5 C11.5,8.5 15.5,12.5 20.5,12.5 Z M20.5,12.5 L11.5,3.5 M8,12.4 V12.5 M9,16 A4.5,4.5 0 0 0 13,16.8"),
    FILTRE("M12,9 m-5,0 a5,5 0 1 0 10,0 a5,5 0 1 0 -10,0 M8.5,15 m-5,0 a5,5 0 1 0 10,0 a5,5 0 1 0 -10,0 M15.5,15 m-5,0 a5,5 0 1 0 10,0 a5,5 0 1 0 -10,0"),
    AYAR("M4,7 H11 M16,7 H20 M4,17 H8 M13,17 H20 M13.5,7 m-2.5,0 a2.5,2.5 0 1 0 5,0 a2.5,2.5 0 1 0 -5,0 M10.5,17 m-2.5,0 a2.5,2.5 0 1 0 5,0 a2.5,2.5 0 1 0 -5,0"),
    ORAN("M4.5,3.5 H12.5 V20.5 H4.5 Z M12.5,9.5 H20 V20.5 H12.5"), ZEMIN("M3.5,3.5 H20.5 V20.5 H3.5 Z M8,8 H16 V16 H8 Z M3.5,9 L9,3.5 M15,20.5 L20.5,15"),
    DONDUR("M19.5,12 A7.5,7.5 0 1 1 17,6.4 M17.8,2.8 V6.8 H13.8"), CEVIR("M12,3.5 V20.5 M9,7 L3.5,17 H9 Z M15,7 L20.5,17 H15 Z"), KIRP("M7,2.5 V17 H21.5 M2.5,7 H17 V21.5"),
    KOPYA("M8.5,8.5 H20.5 V20.5 H8.5 Z M15.5,8.5 V3.5 H3.5 V15.5 H8.5"), SOL("M11,6 L5,12 L11,18 M5,12 H19"), SAG("M13,6 L19,12 L13,18 M19,12 H5"), SURE("M12,13 m-7.5,0 a7.5,7.5 0 1 0 15,0 a7.5,7.5 0 1 0 -15,0 M12,9 V13 L14.5,14.8 M10,2.8 H14"),
    GECIS("M3.5,6 H11 L12.8,12 L11,18 H3.5 Z M14,6 H20.5 V18 H14 L15.8,12 Z"), HAREKET("M4,9 V4 H9 M20,9 V4 H15 M4,15 V20 H9 M20,15 V20 H15 M12,12 m-2.6,0 a2.6,2.6 0 1 0 5.2,0 a2.6,2.6 0 1 0 -5.2,0"),
    PAYLAS("M12,3.5 V14.5 M8.5,7 L12,3.5 L15.5,7 M8,10 H4.5 V20.5 H19.5 V10 H16"), INDIR("M12,4 V15 M7.5,10.5 L12,15 L16.5,10.5 M4.5,19.5 H19.5"), VIDEO("M3.5,6 H15.5 V18 H3.5 Z M15.5,10.5 L20.5,7.5 V16.5 L15.5,13.5"), KALEM("M17,3.8 L20.2,7 L8.5,18.7 L4,20 L5.3,15.5 Z M14.5,6.3 L17.7,9.5"), RESIM("M3.5,4.5 H20.5 V19.5 H3.5 Z M3.8,17 L9,12.5 L13,16 L16,13.5 L20.2,17 M8.5,9.5 m-1.6,0 a1.6,1.6 0 1 0 3.2,0 a1.6,1.6 0 1 0 -3.2,0"),
}

@Composable
fun Simge(s: S, renk: Color = Color.White, boy: Dp = 24.dp, m: Modifier = Modifier) {
    val p = remember(s) { PathParser().parsePathString(s.yol).toPath() }
    Canvas(m.size(boy)) { scale(size.width / 24f, Offset.Zero) { if (s.dolu) drawPath(p, renk) else drawPath(p, renk, style = Stroke(1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
}
