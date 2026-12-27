package me.arnee.hoyttalere

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

abstract class Side : Activity() {
    private var drar = false
    private var sist: Any? = null

    abstract fun modell(): Any?
    abstract fun innhold(): View

    override fun onStart() {
        super.onStart()
        sist = null
        Okt.endret = { vis() }
        Okt.start(this)
        vis()
    }

    override fun onStop() {
        super.onStop()
        Okt.stopp()
    }

    fun vis(tving: Boolean = false) {
        if (drar || isDestroyed) return
        val ny = modell()
        if (!tving && ny == sist) return
        sist = ny
        val y = rulle()?.scrollY ?: 0
        WaddleUi.screen(this, innhold())
        Deler.tastatur(this)
        rulle()?.let { r -> r.post { r.scrollTo(0, y) } }
    }

    private fun rulle() = findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as? ScrollView

    @SuppressLint("ClickableViewAccessibility")
    fun glider(maks: Int, verdi: Int, navn: String, endret: (Int) -> Unit, sluppet: (Int) -> Unit = {}) =
        Deler.glider(this, maks, verdi, endret).apply {
            contentDescription = navn
            setOnTouchListener { v, e ->
                if (e.actionMasked == MotionEvent.ACTION_DOWN) drar = true
                if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
                    drar = false
                    v.post {
                        if (e.actionMasked != MotionEvent.ACTION_CANCEL) sluppet(progress)
                        vis()
                    }
                }
                false
            }
        }

    fun volum(s: Spiller): View = WaddleUi.row(this).apply {
        val k = this@Side
        addView(knapp(k, if (s.dempet) "volume-x" else "volume-2", if (s.dempet) "Slå på lyden på ${s.navn}" else "Demp ${s.navn}") {
            val pa = !s.dempet
            Okt.gjor(s) { Bluos.demp(s.adresse, pa) }
        })
        val tall = WaddleUi.text(k, "${s.volum}", bold = true)
        addView(glider(100, s.volum, "Volum på ${s.navn}", {
            tall.text = "$it"
            Okt.volum(s, it)
        }), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        tall.minEms = 2
        addView(tall)
    }

    fun knapp(context: Context, ikon: String, beskrivelse: String, storrelse: Int = 24, trykk: () -> Unit) =
        WaddleUi.icon(context, ikon, storrelse).apply {
            val pad = WaddleUi.dp(context, WaddleTokens.SPACE_3)
            val side = WaddleUi.dp(context, storrelse) + 2 * pad
            layoutParams = LinearLayout.LayoutParams(side, side)
            setPadding(pad, pad, pad, pad)
            contentDescription = beskrivelse
            Deler.klikkbar(this, trykk)
        }

    fun volumtast(s: Spiller?, tast: Int): Boolean {
        if (s == null || s.volum < 0) return false
        val steg = when (tast) {
            KeyEvent.KEYCODE_VOLUME_UP -> 2
            KeyEvent.KEYCODE_VOLUME_DOWN -> -2
            else -> return false
        }
        Okt.volum(s, s.volum + steg)
        vis()
        return true
    }
}
