package me.arnee.avganger

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi

abstract class Side : Activity() {
    private var drar = false
    private val hoved = Handler(Looper.getMainLooper())
    private val tikk = object : Runnable {
        override fun run() {
            Data.hent(ider()) {}
            hoved.postDelayed(this, 30_000)
        }
    }

    abstract fun ider(): List<String>
    abstract fun innhold(): View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Data.start(this)
    }

    override fun onResume() {
        super.onResume()
        Data.endret = { vis() }
        vis()
        hoved.post(tikk)
    }

    override fun onPause() {
        super.onPause()
        Data.endret = null
        hoved.removeCallbacks(tikk)
    }

    fun vis() {
        WaddleUi.screen(this, innhold())
        WaddleUi.refreshable(this, drar) {
            drar = true
            Data.hent(ider()) {
                drar = false
                if (!isDestroyed) vis()
            }
        }
    }

    fun tid(minutter: Long) = if (minutter <= 0) "nå" else "$minutter min"

    fun linje(tekst: String) = WaddleUi.text(this, tekst, bold = true)

    fun linjebredde() = LinearLayout.LayoutParams(WaddleUi.dp(this, WaddleTokens.SPACE_12), LinearLayout.LayoutParams.WRAP_CONTENT)

    fun fyll() = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
}
