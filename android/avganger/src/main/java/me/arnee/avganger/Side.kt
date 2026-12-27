package me.arnee.avganger

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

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

    private fun maler(sykler: Int, plasser: Int) = WaddleUi.row(this, WaddleTokens.SPACE_1 / 2).apply {
        val p = WaddleUi.palette(this@Side)
        val (fulle, tomme) = Bysykkel.ruter(sykler, plasser)
        repeat(fulle + tomme) { i ->
            addView(View(this@Side).apply { setBackgroundColor(if (i < fulle) p.accent else p.border) }, LinearLayout.LayoutParams(0, WaddleUi.dp(this@Side, WaddleTokens.SPACE_3), 1f))
        }
    }

    fun apneKart(s: Stasjon) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${s.lat},${s.lon}?q=${s.lat},${s.lon}(${Uri.encode(s.navn)})"))) }
    }

    fun antall(s: Stasjon) = when (s.sykler) {
        0 -> "Tom"
        1 -> "1 sykkel"
        else -> "${s.sykler} sykler"
    }

    fun LinearLayout.plasser(s: Stasjon) {
        if (s.plasser != null && s.sykler + s.plasser > 0) addView(maler(s.sykler, s.plasser))
        val tekst = listOfNotNull(
            s.meter?.let { "$it m" },
            if (s.elsykler > 0) "${s.elsykler} med motor" else null,
            when (s.plasser) {
                null -> null
                0 -> "ingen plass til retur"
                else -> "${s.plasser} ${if (s.plasser == 1) "ledig plass" else "ledige plasser"}"
            },
        ).joinToString(", ")
        if (tekst.isNotEmpty()) addView(WaddleUi.text(this@Side, tekst.replaceFirstChar { it.uppercase() }, WaddleTokens.TEXT_SM, muted = true))
    }

    fun stasjon(s: Stasjon) = Deler.klikkbar(WaddleUi.column(this, WaddleTokens.SPACE_2).apply {
        val pad = WaddleUi.dp(this@Side, WaddleTokens.SPACE_2)
        setPadding(0, pad, 0, pad)
        addView(WaddleUi.row(this@Side, WaddleTokens.SPACE_3).apply {
            addView(WaddleUi.text(this@Side, s.navn), fyll())
            addView(WaddleUi.text(this@Side, antall(s), bold = s.sykler > 0, muted = s.sykler == 0))
        })
        plasser(s)
    }) { apneKart(s) }
}
