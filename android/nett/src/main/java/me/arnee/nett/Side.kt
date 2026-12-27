package me.arnee.nett

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi

abstract class Side : Activity() {
    private val hoved = Handler(Looper.getMainLooper())
    private var beror = false
    private var venter = false
    private var synlig = false
    var drar = false
    private val tikk = object : Runnable {
        override fun run() {
            tikk()
            hoved.postDelayed(this, 2_000)
        }
    }

    abstract fun innhold(): View
    abstract fun oppdater()
    open fun side(): Any? = null
    open fun tikk() {}

    override fun onResume() {
        super.onResume()
        synlig = true
        vis()
        hoved.post(tikk)
    }

    override fun onPause() {
        super.onPause()
        synlig = false
        hoved.removeCallbacks(tikk)
    }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) beror = true
        val tatt = super.dispatchTouchEvent(e)
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) hoved.post {
            beror = false
            if (venter) vis()
        }
        return tatt
    }

    fun vis() {
        if (!synlig) return
        venter = beror
        if (beror) return
        WaddleUi.screen(this, innhold(), side())
        WaddleUi.refreshable(this, drar) {
            drar = true
            oppdater()
        }
    }

    fun fyll() = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

    fun maler(fulle: Int) = WaddleUi.row(this, WaddleTokens.SPACE_1).apply {
        val p = WaddleUi.palette(this@Side)
        repeat(10) { i ->
            addView(View(this@Side).apply { setBackgroundColor(if (i < fulle) p.accent else p.border) }, LinearLayout.LayoutParams(0, WaddleUi.dp(this@Side, WaddleTokens.SPACE_3), 1f))
        }
    }

    fun tekst(verdi: String, dempet: Boolean = true) = WaddleUi.text(this, verdi, muted = dempet)

    fun overskrift(verdi: String) = WaddleUi.text(this, verdi, WaddleTokens.TEXT_LG, bold = true)
}
