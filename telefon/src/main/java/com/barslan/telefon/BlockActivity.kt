package com.barslan.telefon

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color

/** Kişiler ve Mesajlar uygulamalarından gelen "engelle / engeli kaldır" isteği. */
class BlockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val number = intent?.getStringExtra("number").orEmpty()
        if (number.isBlank()) { finish(); return }
        val name = nameFor(this, number) ?: companyName(number) ?: prettyNumber(number)
        val blocked = isBlocked(this, number)
        setContent {
            Themed(Color(0xFF2FBF71)) {
                AlertDialog(
                    onDismissRequest = { finish() },
                    title = { Text(if (blocked) "$name engeli kaldırılsın mı?" else "$name engellensin mi?") },
                    text = { Text(if (blocked) "Bu kişi yeniden seni arayabilir ve mesaj atabilir." else "Bu kişi seni arayamaz ve SMS gönderemez.") },
                    confirmButton = { TextButton(onClick = {
                        val ok = if (blocked) unblock(this@BlockActivity, number) else block(this@BlockActivity, number)
                        Toast.makeText(this@BlockActivity,
                            if (ok) (if (blocked) "Engel kaldırıldı" else "Engellendi") else "Önce Telefon'u varsayılan arama uygulaması yap",
                            Toast.LENGTH_LONG).show()
                        finish()
                    }) { Text(if (blocked) "Engeli kaldır" else "Engelle") } },
                    dismissButton = { TextButton(onClick = { finish() }) { Text("Vazgeç") } }
                )
            }
        }
    }
}
