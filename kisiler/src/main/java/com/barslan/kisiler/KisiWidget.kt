package com.barslan.kisiler

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.view.View
import android.widget.RemoteViews

/** Yıldızlı (favori) kişileri ana ekranda gösterir. Bir kişiye dokununca numara çevirici açılır. */
class KisiWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, mgr: AppWidgetManager, ids: IntArray) {
        val favs = favorites(c)
        for (id in ids) mgr.updateAppWidget(id, views(c, favs))
    }

    companion object {
        private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        private const val SLOTS = 4
        private val NAMES = intArrayOf(R.id.kn0, R.id.kn1, R.id.kn2, R.id.kn3)

        private class Fav(val name: String, val number: String)

        /** Tüm kişi widget'larını yeniden çizer; kişi eklendiğinde, silindiğinde ya da yıldızlandığında çağrılır. */
        fun refresh(c: Context) {
            refreshMini(c)
            val mgr = AppWidgetManager.getInstance(c)
            val ids = mgr.getAppWidgetIds(ComponentName(c, KisiWidget::class.java))
            if (ids.isEmpty()) return
            val favs = favorites(c)
            for (id in ids) mgr.updateAppWidget(id, views(c, favs))
        }

        /** 2×1: ilk iki favori; dokununca numara çeviricide açılır. */
        fun refreshMini(c: Context) {
            val mgr = AppWidgetManager.getInstance(c)
            val ids = mgr.getAppWidgetIds(ComponentName(c, KisiMiniWidget::class.java))
            if (ids.isEmpty()) return
            val favs = favorites(c)
            val v = RemoteViews(c.packageName, R.layout.w_mini)
            v.setOnClickPendingIntent(R.id.m_root, PendingIntent.getActivity(c, 9000, Intent(c, MainActivity::class.java), FLAGS))
            if (favs.isEmpty()) {
                v.setTextViewText(R.id.m_a, if (canRead(c)) "Yıldızlı kişi yok" else "Kişi izni ver")
                v.setOnClickPendingIntent(R.id.m_a, PendingIntent.getActivity(c, 9000, Intent(c, MainActivity::class.java), FLAGS))
            }
            v.setViewVisibility(R.id.m_b, if (favs.size > 1) View.VISIBLE else View.GONE)
            listOf(R.id.m_a, R.id.m_b).forEachIndexed { i, id ->
                val fav = favs.getOrNull(i) ?: return@forEachIndexed
                v.setTextViewText(id, fav.name)
                v.setOnClickPendingIntent(id, PendingIntent.getActivity(c, 9200 + i, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", fav.number, null)), FLAGS))
            }
            mgr.updateAppWidget(ids, v)
        }

        private fun canRead(c: Context) =
            c.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

        private fun favorites(c: Context): List<Fav> {
            if (!canRead(c)) return emptyList()
            val out = mutableListOf<Fav>()
            c.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
                "${ContactsContract.Contacts.STARRED}=1 AND ${ContactsContract.Contacts.HAS_PHONE_NUMBER}=1",
                null,
                "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
            )?.use { cur ->
                while (cur.moveToNext() && out.size < SLOTS) {
                    val name = cur.getString(1) ?: continue
                    val number = numberOf(c, cur.getLong(0)) ?: continue
                    out += Fav(name, number)
                }
            }
            return out
        }

        private fun numberOf(c: Context, contactId: Long): String? =
            c.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID}=?",
                arrayOf(contactId.toString()),
                "${ContactsContract.CommonDataKinds.Phone.IS_PRIMARY} DESC"
            )?.use { if (it.moveToFirst()) it.getString(0)?.takeIf { n -> n.isNotBlank() } else null }

        private fun views(c: Context, favs: List<Fav>): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget_kisi)
            v.setOnClickPendingIntent(R.id.ktitle, PendingIntent.getActivity(c, 9000, Intent(c, MainActivity::class.java), FLAGS))
            v.setTextViewText(R.id.kempty, if (!canRead(c)) "Kişilere erişim izni verin" else "Yıldızlı kişi yok")
            v.setViewVisibility(R.id.kempty, if (favs.isEmpty()) View.VISIBLE else View.GONE)
            for (i in 0 until SLOTS) {
                val fav = favs.getOrNull(i)
                if (fav == null) {
                    v.setViewVisibility(NAMES[i], View.GONE)
                    continue
                }
                v.setViewVisibility(NAMES[i], View.VISIBLE)
                v.setTextViewText(NAMES[i], fav.name)
                val dial = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", fav.number, null))
                v.setOnClickPendingIntent(NAMES[i], PendingIntent.getActivity(c, 9100 + i, dial, FLAGS))
            }
            return v
        }
    }
}

class KisiMiniWidget : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(c: Context, m: android.appwidget.AppWidgetManager, ids: IntArray) = KisiWidget.refreshMini(c)
}
