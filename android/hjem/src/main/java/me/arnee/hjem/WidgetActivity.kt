package me.arnee.hjem

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class WidgetActivity : Activity() {
    private val vert by lazy { AppWidgetHost(applicationContext, WIDGETVERT) }
    private val awm by lazy { AppWidgetManager.getInstance(this) }
    private var id = 0
    private var info: AppWidgetProviderInfo? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        id = savedInstanceState?.getInt("id") ?: 0
        if (id != 0) info = awm.getAppWidgetInfo(id)
        val ui = WaddleUi
        val k = this
        val alle = awm.installedProviders.groupBy { it.provider.packageName }.map { (p, l) ->
            (runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(p, 0)).toString() }.getOrDefault(p)) to l
        }.sortedBy { it.first.lowercase() }
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Widgeter"))
            if (alle.isEmpty()) addView(ui.text(k, "Ingen av appene dine har widgeter.", muted = true))
            alle.forEach { (app, l) ->
                addView(ui.box(k).apply {
                    addView(ui.text(k, app, bold = true))
                    l.forEach { w -> addView(Deler.klikkbar(ui.listRow(k, w.loadLabel(packageManager), iconName = "plus")) { velg(w) }) }
                })
            }
        })
    }

    override fun onSaveInstanceState(ut: Bundle) {
        super.onSaveInstanceState(ut)
        ut.putInt("id", id)
    }

    private fun velg(w: AppWidgetProviderInfo) {
        id = vert.allocateAppWidgetId()
        info = w
        if (awm.bindAppWidgetIdIfAllowed(id, w.profile, w.provider, null)) return sett()
        startActivityForResult(
            Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, w.provider).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, w.profile),
            BIND,
        )
    }

    private fun sett() {
        val w = info ?: return avbryt()
        val valgfri = w.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0 && w.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0
        if (w.configure == null || valgfri) return ferdig()
        runCatching { vert.startAppWidgetConfigureActivityForResult(this, id, 0, OPPSETT, null) }.onFailure { avbryt() }
    }

    private fun ferdig() {
        val lager = Lager(this)
        lager.widgeter = lager.widgeter + id
        finish()
    }

    private fun avbryt() {
        if (id != 0) vert.deleteAppWidgetId(id)
        id = 0
        Toast.makeText(this, "Widgeten ble ikke hengt opp.", Toast.LENGTH_SHORT).show()
    }

    override fun onActivityResult(kode: Int, resultat: Int, data: Intent?) {
        super.onActivityResult(kode, resultat, data)
        if (resultat != RESULT_OK) return avbryt()
        if (kode == BIND) {
            info = awm.getAppWidgetInfo(id) ?: info
            sett()
        } else if (kode == OPPSETT) ferdig()
    }

    private companion object {
        const val BIND = 1
        const val OPPSETT = 2
    }
}
