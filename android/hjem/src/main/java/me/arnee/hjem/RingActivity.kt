package me.arnee.hjem

import android.app.Activity
import android.widget.ImageView
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class RingActivity : Activity() {
    private val lager by lazy { Lager(this) }
    private var alle: List<App> = emptyList()

    override fun onResume() {
        super.onResume()
        vis()
        Thread {
            val l = runCatching { Apper.hent(this) }.getOrDefault(emptyList())
            runOnUiThread {
                alle = l
                if (!isDestroyed) vis()
            }
        }.start()
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val synlige = alle.filter { it.nokkel !in lager.skjult }
        val ring = lager.ring.filter { n -> synlige.any { it.nokkel == n } }
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Ringen"))
            addView(ui.text(k, if (ring.isEmpty()) "Pingvinen velger selv, etter hva du pleier å åpne på denne tida." else "${ring.size} av ${Lager.RINGPLASS} valgt. De står i den rekkefølgen du velger dem, med den første øverst.", muted = true))
            if (ring.isNotEmpty()) addView(ui.button(k, "La pingvinen velge") {
                lager.ring = emptyList()
                vis()
            })
            addView(ui.column(k, 0).apply {
                synlige.sortedBy { a -> ring.indexOf(a.nokkel).let { if (it < 0) Int.MAX_VALUE else it } }.forEach { a ->
                    val plass = ring.indexOf(a.nokkel)
                    addView(Deler.klikkbar(ui.row(k, WaddleTokens.SPACE_3).apply {
                        minimumHeight = ui.dp(k, 60)
                        addView(ImageView(k).apply { setImageDrawable(a.ikon()) }, LinearLayout.LayoutParams(ui.dp(k, 44), ui.dp(k, 44)))
                        addView(ui.text(k, a.navn, bold = plass >= 0), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                        if (plass >= 0) addView(ui.text(k, "${plass + 1}", bold = true))
                    }) {
                        if (plass >= 0) lager.ring = ring - a.nokkel else if (ring.size < Lager.RINGPLASS) lager.ring = ring + a.nokkel
                        vis()
                    })
                }
            })
        })
    }
}
