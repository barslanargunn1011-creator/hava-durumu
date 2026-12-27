package com.barslan.iptv

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.pointerInput

/** Arka plan karartısı kumandayla seçilmesin. */
fun Modifier.focusProperties1() = this.focusProperties { canFocus = false }
/** Panelin boş yerine dokununca panel kapanmasın. */
fun Modifier.pointerYut() = this.pointerInput(Unit) { detectTapGestures { } }
