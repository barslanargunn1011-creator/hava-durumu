package com.barslan.arac

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File

fun toast(c: Context, t: String) = Toast.makeText(c, t, Toast.LENGTH_LONG).show()
fun fuelColor(f: Fuel) = when (f) { Fuel.LPG -> Accent; Fuel.BENZIN -> Orange; Fuel.MAZOT -> Blue }
fun fuelIcon(f: Fuel): ImageVector = if (f == Fuel.LPG) Icons.Outlined.LocalFireDepartment else Icons.Outlined.LocalGasStation

/** Formda metin alanı; [bad] doluyken yanlışsa kırmızı olur. */
@Composable
fun Field(label: String, value: String, modifier: Modifier = Modifier.fillMaxWidth(), number: Boolean = true, bad: Boolean = false, set: (String) -> Unit) = OutlinedTextField(
    value, set, modifier.padding(vertical = 4.dp), label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(16.dp), isError = bad,
    keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text))

@Composable
fun ErrorText(t: String?) { if (t != null) Text(t, Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = Danger, fontSize = 15.sp) }

@Composable
fun SaveRow(onDelete: (() -> Unit)? = null, text: String = "Kaydet", onSave: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
        BigBtn(text, modifier = Modifier.fillMaxWidth(), onClick = onSave)
        if (onDelete != null) { Spacer(Modifier.height(12.dp)); SmallBtn("Sil", Danger) { ask = true } }
    }
    if (ask && onDelete != null) Confirm("Bu kayıt silinsin mi? Geri alınamaz.", "Sil", { ask = false }) { ask = false; onDelete() }
}

@Composable
fun Line(icon: ImageVector, color: Color, title: String, sub: String, right: String = "", rightSub: String = "", rightColor: Color = Ink, onClick: (() -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically
) {
    IconTile(icon, color, 42); Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) { Text(title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold); if (sub.isNotEmpty()) Hint(sub) }
    Column(Modifier.padding(start = 8.dp), horizontalAlignment = Alignment.End) {
        Text(right, color = rightColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold); if (rightSub.isNotEmpty()) Hint(rightSub)
    }
}

/** Fotoğraf çekme ve galeriden seçme düğmeleri. Çekilen fotoğraf önbelleğe yazılır. */
@Composable
fun PhotoButtons(onPhoto: (Uri) -> Unit) {
    val c = LocalContext.current
    var shot by rememberSaveable { mutableStateOf("") }
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok && shot.isNotEmpty()) onPhoto(Uri.parse(shot)) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) onPhoto(u) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BigBtn("Fotoğraf çek", Blue, Modifier.weight(1f), Icons.Outlined.PhotoCamera) {
            runCatching {
                val dir = File(c.cacheDir, "foto").apply { mkdirs() }; dir.listFiles()?.forEach { it.delete() }
                val u = FileProvider.getUriForFile(c, "com.barslan.arac.files", File(dir, "${newId()}.jpg")); shot = u.toString(); cam.launch(u)
            }.onFailure { toast(c, "Kamera açılamadı") }
        }
        BigBtn("Galeri", Violet, Modifier.weight(1f), Icons.Outlined.PhotoLibrary) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }
}

fun share(c: Context, f: File, mime: String) = runCatching {
    val u = FileProvider.getUriForFile(c, "com.barslan.arac.files", f)
    val i = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    i.clipData = ClipData.newRawUri(f.name, u)
    c.startActivity(Intent.createChooser(i, null))
}.onFailure { toast(c, "Paylaşılamadı") }.let { }
