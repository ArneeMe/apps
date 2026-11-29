package me.arnee.flo

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class FloWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ider: IntArray) {
        val svar = goAsync()
        Thread {
            runCatching { oppdater(context, manager, ider) }
            svar.finish()
        }.start()
    }

    companion object {
        fun oppdaterAlle(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ider = manager.getAppWidgetIds(ComponentName(context, FloWidget::class.java))
            if (ider.isNotEmpty()) Thread { runCatching { oppdater(context, manager, ider) } }.start()
        }

        private fun oppdater(context: Context, manager: AppWidgetManager, ider: IntArray) {
            val v = RemoteViews(context.packageName, R.layout.widget_flo)
            v.setOnClickPendingIntent(R.id.rot, PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ))
            val felt = listOf(Triple(R.id.ikon1, R.id.navn1, R.id.temp1) to R.id.info1, Triple(R.id.ikon2, R.id.navn2, R.id.temp2) to R.id.info2)
            Data.steder.forEachIndexed { i, s ->
                val (topp, info) = felt[i]
                val o = runCatching { Data.oversikt(context, s) }.getOrNull()
                v.setTextViewText(topp.second, s.navn)
                if (o == null) {
                    v.setTextViewText(info, "Fikk ikke hentet været.")
                    return@forEachIndexed
                }
                val na = o.timer.firstOrNull()
                if (na != null) {
                    v.setTextViewText(topp.third, Data.grader(na.temp))
                    val id = context.resources.getIdentifier("ic_" + Data.ikon(na.symbol).replace('-', '_'), "drawable", context.packageName)
                    if (id != 0) v.setImageViewResource(topp.first, id)
                }
                v.setTextViewText(info, listOfNotNull(na?.let { Data.ord(it.symbol) + ", ${it.vind.toInt()} m/s" }, Data.solKort(o.sol)).joinToString(" · "))
                if (s.tidevann) {
                    val neste = o.vann.filter { it.tid.toInstant().toEpochMilli() > System.currentTimeMillis() }.take(2).joinToString(" · ") { (if (it.flo) "flo " else "fjære ") + Data.kl(it.tid) }
                    val stand = Data.naa(o.vann)?.let { (cm, stiger) -> "${cm.toInt()} cm " + if (stiger) "↑" else "↓" }
                    v.setTextViewText(R.id.vann, listOfNotNull(stand, neste.ifEmpty { null }).joinToString(" · ").ifEmpty { "Fikk ikke tidevann." })
                }
            }
            ider.forEach { manager.updateAppWidget(it, v) }
        }
    }
}
