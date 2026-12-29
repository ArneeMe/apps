package me.arnee.kontakter

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import java.util.concurrent.Executors
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

abstract class Grunn : Activity() {
    protected val lager by lazy { Lager(this) }
    protected val ui = WaddleUi
    private val ko = Executors.newSingleThreadExecutor()
    private var spurt = false

    abstract fun start()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        spurt = savedInstanceState != null
        if (Lager.har(this)) return start()
        ui.screen(this, View(this))
        if (!spurt) requestPermissions(Lager.TILGANG, 1) else nektet()
    }

    override fun onRequestPermissionsResult(kode: Int, t: Array<out String>, svar: IntArray) {
        if (isDestroyed) return
        if (Lager.har(this)) recreate() else nektet()
    }

    private fun nektet() {
        val k = this
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_4).apply {
            addView(Deler.tittel(k, "Kontakter"))
            addView(ui.text(k, "Appen må få lese og endre kontaktene for å vise dem. De blir på telefonen. Appen har ikke nett.", muted = true))
            addView(ui.button(k, "Gi tilgang", primary = true) {
                if (Lager.TILGANG.any { shouldShowRequestPermissionRationale(it) }) requestPermissions(Lager.TILGANG, 1)
                else startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            })
        })
    }

    override fun onRestart() {
        super.onRestart()
        if (Lager.har(this) && !erStartet()) recreate()
    }

    protected open fun erStartet() = true

    override fun onDestroy() {
        super.onDestroy()
        ko.shutdown()
    }

    protected fun <T> bak(jobb: () -> T, ferdig: (Result<T>) -> Unit) {
        if (ko.isShutdown) return
        ko.execute {
            val r = runCatching(jobb).onFailure { Log.w("Kontakter", it) }
            runOnUiThread { if (!isDestroyed) ferdig(r) }
        }
    }

    protected fun dp(v: Int) = ui.dp(this, v)
    protected fun si(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    protected fun apne(i: Intent, feil: String) {
        runCatching { startActivity(i) }.onFailure { si(feil) }
    }

    protected fun knapp(ikon: String, beskrivelse: String, farge: Int = ui.palette(this).text, trykk: () -> Unit) = ui.icon(this, ikon, color = farge).apply {
        val pad = dp(WaddleTokens.SPACE_3)
        layoutParams = LinearLayout.LayoutParams(dp(WaddleTokens.SPACE_12), dp(WaddleTokens.SPACE_12))
        setPadding(pad, pad, pad, pad)
        contentDescription = beskrivelse
        Deler.klikkbar(this, trykk)
    }

    protected fun hode(tittel: String, vararg knapper: View) = ui.row(this, WaddleTokens.SPACE_3).apply {
        addView(Deler.pingvin(context))
        addView(ui.text(context, tittel, WaddleTokens.TEXT_XL, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        knapper.forEach { addView(it) }
    }

    protected fun plate(side: Int, navn: String, bilde: ByteArray?) = FrameLayout(this).apply {
        val p = ui.palette(context)
        val kant = dp(WaddleTokens.BORDER_WIDTH)
        background = ui.outline(context, p.surface, p.border)
        setPadding(kant, kant, kant, kant)
        layoutParams = LinearLayout.LayoutParams(dp(side), dp(side))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        addView(ui.text(context, initialer(navn), if (side > 60) WaddleTokens.TEXT_XL else WaddleTokens.TEXT_SM, bold = true, muted = true).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            bilde?.let { b -> setImageBitmap(BitmapFactory.decodeByteArray(b, 0, b.size)) }
        }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    protected fun initialer(navn: String): String {
        val o = navn.split(' ').filter { it.firstOrNull()?.isLetter() == true }
        return (listOfNotNull(o.firstOrNull(), o.drop(1).lastOrNull())).joinToString("") { it.take(1).uppercase() }.ifEmpty { "#" }
    }
}
