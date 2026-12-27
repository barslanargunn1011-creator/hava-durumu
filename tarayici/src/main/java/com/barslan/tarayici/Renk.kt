package com.barslan.tarayici

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** Gece teması açık mı; bütün renkler buna bakar. */
var gece by mutableStateOf(false)
private fun r(gunduz: Long, karanlik: Long) = Color(if (gece) karanlik else gunduz)

val Mavi get() = r(0xFF1F6FEB, 0xFF5B9BFF)
val AcikMavi get() = r(0xFFDCE8FD, 0xFF1D3357)
val Zemin get() = r(0xFFF7F9FC, 0xFF14171D)
val Kart get() = r(0xFFFFFFFF, 0xFF20242C)
val Kutu get() = r(0xFFE9EEF6, 0xFF2A2F39)
val Yazi get() = r(0xFF1B1F27, 0xFFF0F2F6)
val Soluk get() = r(0xFF5F6877, 0xFFA3ABB9)
val Cizgi get() = r(0xFFE3E8F0, 0xFF323844)
val Kirmizi get() = r(0xFFC4341C, 0xFFFF8A75)
val Yesil get() = r(0xFF1E8E5A, 0xFF55CF95)
val Koyu = Color(0xFF1B1F27)
val Mor = Color(0xFF2B2540); val MorKutu = Color(0xFF40385C)
