package com.barslan.sifre

import android.app.assist.AssistStructure
import android.content.Intent
import android.os.Bundle
import android.view.autofill.AutofillManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Doldururken açılan ekran: kilidi açma ya da hesap seçme. */
class FillActivity : SecureActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent.getStringExtra("mode")
        @Suppress("DEPRECATION")
        val form = intent.getParcelableExtra<AssistStructure>(AutofillManager.EXTRA_ASSIST_STRUCTURE)?.let { runCatching { Form.of(it) }.getOrNull() }
        if (form == null) { finish(); return }
        setResult(RESULT_CANCELED)
        setContent {
            AppTheme(ACCENT) {
                Box(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                    if (!Kasa.open) Unlock(this@FillActivity, auto = false)
                    else when (mode) {
                        "ac" -> LaunchedEffect(Unit) { Builder.response(this@FillActivity, form, Kasa.entries)?.let { done(it) } ?: run { android.widget.Toast.makeText(this@FillActivity, "Bu site için kayıtlı kod yok", android.widget.Toast.LENGTH_SHORT).show(); finish() } }
                        else -> Pick(form)
                    }
                }
            }
        }
    }
    private fun done(r: android.os.Parcelable) { Kasa.touch(); setResult(RESULT_OK, Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, r)); finish() }

    @Composable
    private fun Pick(f: Form) {
        val p = LocalPal.current; var q by remember { mutableStateOf("") }; var ask by remember { mutableStateOf<Entry?>(null) }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Title("Hesap seç"); Hint("${f.label} için doldurulacak hesabı seç.")
            Search(q) { q = it }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) { items(find(Kasa.entries, q).filter { it.pass.isNotEmpty() }, key = { it.id }) { e -> EntryRow(e) { ask = e } } }
        }
        ask?.let { e ->
            val known = f.matches(Kasa.entries).any { it.id == e.id }
            // Site eşleşmiyorsa sahte sayfa olabilir
            if (known) LaunchedEffect(e.id) { done(Builder.data(this@FillActivity, f, e)) }
            else AlertDialog(onDismissRequest = { ask = null }, title = { Text("Dikkat") },
                text = { Text(if (f.site.isNotEmpty()) "Bu hesap ${e.host.ifEmpty { e.title }} için kayıtlı, ama şu an ${f.site} sitesindesin. Sahte bir site olabilir. Emin değilsen doldurma." else "${e.title} şifresi ${f.label} uygulamasına verilecek (${f.pkg}). Uygulamaya güveniyorsan devam et, sonraki girişlerde kendiliğinden çıkar.") },
                confirmButton = { TextButton({
                    if (f.site.isEmpty()) Kasa.appId(f.pkg)?.let { id -> Kasa.put(e.copy(apps = e.apps + id)) }
                    done(Builder.data(this@FillActivity, f, e))
                }) { Text(if (f.site.isNotEmpty()) "Yine de doldur" else "Doldur", color = if (f.site.isNotEmpty()) p.red else p.accent) } },
                dismissButton = { TextButton({ ask = null }) { Text("Vazgeç") } })
        }
    }
}
val ACCENT = Color(0xFF3B6FE0)
