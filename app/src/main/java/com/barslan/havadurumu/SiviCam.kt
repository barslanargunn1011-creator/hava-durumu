package com.barslan.havadurumu

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Sıvı cam: sekmeler arasında kayan mercek. Düğmeler yerini [camYer] ile bildirir, çubuk [siviCam] ile çizer. */
class SiviCam { val yer = mutableStateMapOf<Int, Rect>(); internal var son = -1; internal val sol = Animatable(0f); internal val sag = Animatable(0f) }

@Composable
fun rememberSiviCam() = remember { SiviCam() }

fun Modifier.camYer(c: SiviCam, i: Int) = onPlaced { val r = it.boundsInParent(); if (c.yer[i] != r) c.yer[i] = r }

/**
 * Çubuğun kendi dolgusundan ve kenar boşluğundan SONRA yazılır. Merceğin içindeki yazı ve simgeler [renk] rengini alır, hafifçe büyür;
 * Android 13 ve üstünde kenarda kırılır. [boya] kapalıysa içerik kendi renginde kalır.
 */
@Composable
fun Modifier.siviCam(c: SiviCam, secili: Int, renk: Color, koyu: Boolean, boya: Boolean = true): Modifier {
    val hedef = c.yer[secili]; val kat = rememberGraphicsLayer()
    LaunchedEffect(secili, hedef) {
        if (hedef == null) return@LaunchedEffect
        if (c.son == secili || c.son == -1) { if (!c.sol.isRunning && !c.sag.isRunning || c.son == -1) { c.sol.snapTo(hedef.left); c.sag.snapTo(hedef.right) } else { launch { c.sol.animateTo(hedef.left, spring(.8f, 420f)) }; launch { c.sag.animateTo(hedef.right, spring(.8f, 420f)) } } }
        else {
            // Öndeki kenar hızlı, arkadaki yavaş: cam yolda uzar, varınca toplanır
            val ileri = hedef.left > c.sol.value; val on = spring<Float>(.74f, 520f); val ark = spring<Float>(.78f, 210f)
            launch { c.sol.animateTo(hedef.left, if (ileri) ark else on) }; launch { c.sag.animateTo(hedef.right, if (ileri) on else ark) }
        }
        c.son = secili
    }
    val golge = remember { if (Build.VERSION.SDK_INT >= 33) Kirilma() else null }
    return drawWithContent {
        val h = hedef
        if (h == null || c.sag.value <= c.sol.value) { drawContent(); return@drawWithContent }
        val esneme = (abs(c.sag.value - c.sol.value - h.width) / h.width).coerceIn(0f, 1f)
        // Yolda biraz kabarır, dururken düğmenin tam üstünde
        val kab = 3.dp.toPx() * esneme; val m = Rect(c.sol.value, h.top - kab, c.sag.value, h.bottom + kab)
        val r = CornerRadius(minOf(m.height / 2, 28.dp.toPx())); val yol = Path().apply { addRoundRect(RoundRect(m, r)) }
        val o = this; kat.record { o.drawContent() }
        clipPath(yol, ClipOp.Difference) { drawLayer(kat) }
        // Camın gövdesi: üstte ışık, ortada saydam, altta yansıma
        drawRoundRect(renk.copy(alpha = if (koyu) .16f else .10f), m.topLeft, m.size, r)
        drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (koyu) .22f else .75f), Color.White.copy(alpha = if (koyu) .03f else .10f), Color.White.copy(alpha = if (koyu) .10f else .45f)), m.top, m.bottom), m.topLeft, m.size, r)
        val buyut = 1.05f + .07f * esneme
        clipPath(yol) {
            if (golge != null && Build.VERSION.SDK_INT >= 33) { kat.colorFilter = null; kat.renderEffect = golge.etki(m, r.x, buyut, 11.dp.toPx(), renk, boya); drawLayer(kat); kat.renderEffect = null }
            else { kat.colorFilter = if (boya) ColorFilter.tint(renk, BlendMode.SrcIn) else null; scale(buyut, m.center) { drawLayer(kat) }; kat.colorFilter = null }
            // Eğimli ayna parıltısı; cam kaydıkça üstünden geçer
            val g = m.left + m.width * (.18f + .5f * esneme)
            drawPath(Path().apply { moveTo(g, m.top); lineTo(g + m.width * .16f, m.top); lineTo(g + m.width * .16f - m.height * .45f, m.bottom); lineTo(g - m.height * .45f, m.bottom); close() }, Color.White.copy(alpha = if (koyu) .07f else .28f))
        }
        val k = 1.2.dp.toPx(); val ic = Rect(m.left + k / 2, m.top + k / 2, m.right - k / 2, m.bottom - k / 2)
        drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (koyu) .65f else 1f), Color.White.copy(alpha = .12f), Color.White.copy(alpha = if (koyu) .4f else .9f)), m.top, m.bottom), ic.topLeft, ic.size, r, style = Stroke(k))
        drawRoundRect(if (koyu) Color.White.copy(alpha = .10f) else renk.copy(alpha = .28f), m.topLeft, m.size, r, style = Stroke(.8.dp.toPx()))
        // Yolda kenarlarda ince gökkuşağı kırılması
        if (esneme > .02f) { val a = .55f * esneme; val s = Size(ic.width, ic.height)
            drawRoundRect(Brush.horizontalGradient(0f to Color(0xFFFF7A59).copy(alpha = a), .08f to Color.Transparent, .92f to Color.Transparent, 1f to Color(0xFF35C6F4).copy(alpha = a), startX = m.left, endX = m.right), Offset(ic.left, ic.top), s, r, style = Stroke(k * 1.6f)) }
    }
}

@RequiresApi(33)
private class Kirilma {
    private val s = RuntimeShader("""
        uniform shader content; uniform float2 c; uniform float2 b; uniform float r; uniform float buyut; uniform float en; uniform float4 renk; uniform float boya;
        float sd(float2 p) { float2 q = abs(p) - b + r; return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - r; }
        half4 main(float2 p) {
            float2 d = p - c; float s = sd(d); if (s > 0.5) return half4(0.0);
            float2 n = float2(sd(d + float2(1.0, 0.0)) - sd(d - float2(1.0, 0.0)), sd(d + float2(0.0, 1.0)) - sd(d - float2(0.0, 1.0)));
            float e = clamp(1.0 + s / en, 0.0, 1.0); float k = e * e;
            float2 q = c + d / buyut + n * k * en * 0.45;
            half4 g = content.eval(q); half4 kr = content.eval(q + n * k * 3.0); half4 mv = content.eval(q - n * k * 3.0);
            half4 t = half4(half3(renk.rgb), 1.0) * g.a; half4 x = mix(g, t, half(boya));
            half f = half(k * 0.7); x.r += (kr.a - g.a) * f; x.b += (mv.a - g.a) * f; x.a = max(x.a, max(kr.a, mv.a) * f);
            return half4(clamp(x.rgb, half3(0.0), half3(x.a)), x.a);
        }""")
    fun etki(m: Rect, r: Float, buyut: Float, en: Float, renk: Color, boya: Boolean): androidx.compose.ui.graphics.RenderEffect {
        s.setFloatUniform("c", m.center.x, m.center.y); s.setFloatUniform("b", m.width / 2, m.height / 2); s.setFloatUniform("r", r); s.setFloatUniform("buyut", buyut); s.setFloatUniform("en", en)
        s.setFloatUniform("renk", renk.red, renk.green, renk.blue, 1f); s.setFloatUniform("boya", if (boya) 1f else 0f)
        return RenderEffect.createRuntimeShaderEffect(s, "content").asComposeRenderEffect()
    }
}
