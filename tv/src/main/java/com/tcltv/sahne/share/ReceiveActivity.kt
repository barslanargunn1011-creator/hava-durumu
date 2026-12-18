package com.tcltv.sahne.share

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageInstaller
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.format.Formatter
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Asks on the TV whether to accept an app sent from the phone, shows the transfer, then opens Android's installer. */
class ReceiveActivity : Activity() {

    private val inbox by lazy { AppInbox.get(this) }
    private val scope: CoroutineScope = MainScope()
    private lateinit var title: TextView
    private lateinit var message: TextView
    private lateinit var progress: ProgressBar
    private lateinit var primary: Button
    private lateinit var secondary: Button
    private var currentId: String? = null
    private var pendingInstall: File? = null
    private var installing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildLayout())
        scope.launch { inbox.transfer.collectLatest { show(it) } }
        handleInstallStatus(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleInstallStatus(intent)
    }

    override fun onResume() {
        super.onResume()
        // Back from the "install unknown apps" setting.
        pendingInstall?.let { if (packageManager.canRequestPackageInstalls()) install(it) }
    }

    override fun onDestroy() {
        currentId?.let { inbox.dismiss(it) }
        scope.cancel()
        super.onDestroy()
    }

    private fun show(t: AppInbox.Transfer?) {
        if (installing) return
        if (t == null) { if (currentId != null) finish(); return }
        currentId = t.id
        val size = Formatter.formatShortFileSize(this, t.size)
        when (val p = t.phase) {
            AppInbox.Phase.Asking -> {
                title.text = "Telefondan uygulama geliyor"
                message.text = "${t.from} sana ${t.name} ($size) göndermek istiyor."
                progress.visibility = View.GONE
                primary.text = "Kabul et"; primary.visibility = View.VISIBLE; primary.setOnClickListener { inbox.accept(t.id) }
                secondary.text = "Reddet"; secondary.visibility = View.VISIBLE; secondary.setOnClickListener { inbox.reject(t.id); finish() }
                primary.requestFocus()
            }
            is AppInbox.Phase.Receiving -> {
                title.text = "Alınıyor…"
                message.text = "${t.name}\n${Formatter.formatShortFileSize(this, p.received)} / $size"
                progress.visibility = View.VISIBLE
                progress.progress = ((p.received * 1000) / t.size.coerceAtLeast(1)).toInt()
                primary.visibility = View.GONE
                secondary.text = "Gizle"; secondary.visibility = View.VISIBLE; secondary.setOnClickListener { moveTaskToBack(true) }
                secondary.requestFocus()
            }
            is AppInbox.Phase.Done -> {
                progress.visibility = View.GONE
                startInstall(p.file)
            }
            is AppInbox.Phase.Failed -> finishWith("Alınamadı", p.message)
            AppInbox.Phase.Rejected -> finish()
        }
    }

    private fun startInstall(file: File) {
        if (!packageManager.canRequestPackageInstalls()) {
            pendingInstall = file
            title.text = "Kurulum izni gerekiyor"
            message.text = "TV Başlatıcı'nın uygulama kurmasına izin ver, sonra Geri tuşuyla buraya dön."
            primary.text = "İzin ver"; primary.visibility = View.VISIBLE
            primary.setOnClickListener {
                runCatching {
                    startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                }.onFailure { message.text = "Ayarlar açılamadı. TV ayarlarında Güvenlik › Bilinmeyen kaynaklar bölümünden TV Başlatıcı'ya izin ver." }
            }
            secondary.text = "Vazgeç"; secondary.visibility = View.VISIBLE; secondary.setOnClickListener { finish() }
            primary.requestFocus()
            return
        }
        install(file)
    }

    private fun install(file: File) {
        if (installing) return
        installing = true
        pendingInstall = null
        title.text = "Kuruluyor…"
        message.text = file.name
        primary.visibility = View.GONE
        secondary.visibility = View.GONE
        progress.visibility = View.VISIBLE
        progress.isIndeterminate = true
        scope.launch {
            val error = withContext(Dispatchers.IO) {
                runCatching {
                    val installer = packageManager.packageInstaller
                    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                    params.setSize(file.length())
                    val sessionId = installer.createSession(params)
                    installer.openSession(sessionId).use { session ->
                        session.openWrite("app.apk", 0, file.length()).use { out ->
                            file.inputStream().use { it.copyTo(out, 64 * 1024) }
                            session.fsync(out)
                        }
                        val status = PendingIntent.getActivity(
                            this@ReceiveActivity, sessionId,
                            Intent(this@ReceiveActivity, ReceiveActivity::class.java).setAction(ACTION_INSTALL_STATUS)
                                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0),
                        )
                        session.commit(status.intentSender)
                    }
                }.exceptionOrNull()
            }
            if (error != null) finishWith("Kurulamadı", error.message ?: "Dosya bozuk olabilir.")
        }
    }

    private fun handleInstallStatus(intent: Intent?) {
        if (intent?.action != ACTION_INSTALL_STATUS) return
        installing = true
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else intent.getParcelableExtra(Intent.EXTRA_INTENT)
                confirm?.let { runCatching { startActivity(it) } }
            }
            PackageInstaller.STATUS_SUCCESS -> finishWith("Kuruldu", "Uygulama artık ana ekranında.", success = true)
            PackageInstaller.STATUS_FAILURE_ABORTED -> finishWith("Kurulum iptal edildi", "")
            else -> finishWith("Kurulamadı", intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty().ifBlank {
                "Uygulama bu TV ile uyumlu olmayabilir ya da eski sürümle imzası farklı olabilir."
            })
        }
    }

    private fun finishWith(head: String, body: String, success: Boolean = false) {
        installing = true
        title.text = head
        message.text = body
        progress.visibility = View.GONE
        primary.visibility = View.GONE
        secondary.text = "Tamam"; secondary.visibility = View.VISIBLE; secondary.setOnClickListener { finish() }
        secondary.requestFocus()
        File(cacheDir, "inbox").deleteRecursively()
        currentId?.let { inbox.dismiss(it) }
        if (success) window.decorView.postDelayed({ if (lifecycleActive()) finish() }, 4000)
    }

    private fun lifecycleActive() = !isFinishing && !isDestroyed

    private fun buildLayout(): View {
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        title = TextView(this).apply { setTextColor(Color.WHITE); textSize = 26f; typeface = Typeface.DEFAULT_BOLD }
        message = TextView(this).apply { setTextColor(Color.parseColor("#B8B8C2")); textSize = 18f; setPadding(0, px(10), 0, px(18)) }
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000; visibility = View.GONE }
        fun button() = Button(this).apply {
            textSize = 18f; isAllCaps = false; setTextColor(Color.WHITE); isFocusable = true
            background = android.graphics.drawable.StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().apply { cornerRadius = px(28).toFloat(); setColor(Color.parseColor("#3D7BFF")) })
                addState(intArrayOf(), GradientDrawable().apply { cornerRadius = px(28).toFloat(); setColor(Color.parseColor("#33FFFFFF")) })
            }
            setPadding(px(28), px(12), px(28), px(12))
        }
        primary = button()
        secondary = button()
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, px(18), 0, 0)
            addView(primary, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = px(16) })
            addView(secondary, LinearLayout.LayoutParams(-2, -2))
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(36), px(32), px(36), px(32))
            background = GradientDrawable().apply { cornerRadius = px(32).toFloat(); setColor(Color.parseColor("#F21C1C22")) }
            addView(title); addView(message); addView(progress, LinearLayout.LayoutParams(-1, -2)); addView(buttons)
        }
        return FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#99000000"))
            addView(card, FrameLayout.LayoutParams(px(560), -2, Gravity.CENTER))
        }
    }

    companion object {
        private const val ACTION_INSTALL_STATUS = "com.barslan.tv.INSTALL_STATUS"
    }
}
