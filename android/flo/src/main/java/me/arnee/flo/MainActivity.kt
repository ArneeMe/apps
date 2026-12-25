package me.arnee.flo

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import java.util.Locale
import kotlin.math.roundToInt
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Activity() {
    private val oversikter = HashMap<String, Oversikt>()
    private val feil = HashMap<String, String>()
    private var apen: String? = null

    override fun onResume() {
        super.onResume()
        hent(false)
    }

    private fun hent(tving: Boolean) {
        vis()
        if (oversikter.isEmpty()) Thread {
            val lagret = Data.lagret(this)
            runOnUiThread {
                lagret.forEach { (sok, o) -> oversikter.putIfAbsent(sok, o) }
                if (lagret.isNotEmpty()) vis()
            }
        }.start()
        Data.steder.forEach { s ->
            Thread {
                val r = runCatching { Data.oversikt(this, s, tving) }
                runOnUiThread {
                    r.onSuccess {
                        oversikter[s.sok] = it
                        feil.remove(s.sok)
                    }.onFailure { feil[s.sok] = if (it is java.io.IOException) "Fikk ikke hentet. Sjekk nettet og trykk Oppdater." else it.message ?: "Noe gikk galt." }
                    if (oversikter.size == Data.steder.size) FloWidget.oppdaterAlle(this)
                    vis()
                }
            }.start()
        }
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Flo", "reload", "Oppdater") { hent(true) })
            Data.steder.filter { it.tidevann }.forEach { s ->
                val o = oversikter[s.sok]
                addView(ui.column(k, WaddleTokens.SPACE_2).apply {
                    addView(ui.text(k, "Tidevann, ${s.navn}", WaddleTokens.TEXT_LG, bold = true))
                    if (o == null) {
                        addView(ui.text(k, feil[s.sok] ?: "Henter", muted = true))
                        return@apply
                    }
                    addView(ui.box(k).apply {
                        Data.naa(o.vann)?.let { (cm, stiger) ->
                            addView(ui.row(k, WaddleTokens.SPACE_2).apply {
                                addView(ui.text(k, "Nå", muted = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                                addView(ui.text(k, "${cm.toInt()} cm, " + if (stiger) "stiger" else "synker", WaddleTokens.TEXT_LG, bold = true))
                            })
                        }
                        addView(ui.row(k, 0).apply {
                            o.vann.filter { it.tid.toInstant().toEpochMilli() > System.currentTimeMillis() }.take(4).forEach { v ->
                                addView(kolonne(if (v.flo) "Flo" else "Fjære", null, Data.kl(v.tid), "${v.cm.toInt()} cm"), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                            }
                        })
                    })
                })
            }
            addView(ui.text(k, "Vær", WaddleTokens.TEXT_LG, bold = true))
            addView(ui.box(k).apply {
                Data.steder.forEachIndexed { i, s ->
                    if (i > 0) addView(ui.divider(k))
                    val o = oversikter[s.sok]
                    val na = o?.timer?.firstOrNull()
                    val rad = ui.row(k, WaddleTokens.SPACE_3).apply {
                        val pad = WaddleUi.dp(k, WaddleTokens.SPACE_2)
                        setPadding(0, pad, 0, pad)
                        if (na != null) addView(ui.icon(k, Data.ikon(na.symbol), 48))
                        addView(ui.column(k, WaddleTokens.SPACE_1).apply {
                            addView(ui.text(k, s.navn, WaddleTokens.TEXT_LG, bold = true))
                            val detalj = when {
                                o != null && na != null -> listOfNotNull("${Data.ord(na.symbol)}, ${na.vind.roundToInt()} m/s", regn(o.timer), Data.solKort(o.sol)).joinToString("\n")
                                o != null -> Data.solKort(o.sol)
                                else -> feil[s.sok] ?: "Henter"
                            }
                            addView(ui.text(k, detalj, muted = true))
                        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                        if (na != null) addView(ui.text(k, Data.grader(na.temp), WaddleTokens.TEXT_XL, bold = true))
                    }
                    addView(Deler.klikkbar(rad) {
                        apen = if (apen == s.sok) null else s.sok
                        vis()
                    })
                    if (apen == s.sok && o != null) grupper(o.timer.drop(1).take(12)).forEach { addView(timeRad(it)) }
                }
            })
            addView(ui.text(k, "Været er fra MET Norge og tidevannet fra Kartverket, målt fra sjøkartnull. Sola regnes ut på telefonen. Trykk på et sted for timene framover.", WaddleTokens.TEXT_SM, muted = true))
        })
    }

    private fun regn(timer: List<Time>) = timer.drop(1).take(12).firstOrNull { it.nedbor > 0 }?.let { "Regn fra kl. %02d".format(it.tid.hour) }

    private fun grupper(timer: List<Time>): List<List<Time>> {
        val ut = mutableListOf<MutableList<Time>>()
        for (t in timer) {
            val siste = ut.lastOrNull()
            if (siste != null && t.tid.hour != 0 && siste.size < 6 && Data.ord(siste[0].symbol) == Data.ord(t.symbol) && (siste[0].nedbor > 0) == (t.nedbor > 0)) siste += t else ut += mutableListOf(t)
        }
        return ut
    }

    private fun timeRad(g: List<Time>): LinearLayout {
        val ui = WaddleUi
        val k = this
        val forste = g.first()
        val tid = if (g.size == 1) "%02d".format(forste.tid.hour) else "%02d–%02d".format(forste.tid.hour, (g.last().tid.hour + 1) % 24)
        val min = g.minOf { it.temp }
        val maks = g.maxOf { it.temp }
        val nedbor = g.sumOf { it.nedbor }
        return ui.row(k, WaddleTokens.SPACE_3).apply {
            addView(ui.text(k, tid, muted = true), LinearLayout.LayoutParams(ui.dp(k, WaddleTokens.SPACE_12 + WaddleTokens.SPACE_8), LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(ui.icon(k, Data.ikon(forste.symbol)))
            addView(ui.column(k, 0).apply {
                addView(ui.text(k, Data.ord(forste.symbol)))
                if (nedbor > 0) addView(ui.text(k, "Regn %.1f mm".format(Locale.forLanguageTag("nb"), nedbor), WaddleTokens.TEXT_SM, bold = true).apply { setTextColor(ui.palette(k).accent) })
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(ui.text(k, if (min.roundToInt() == maks.roundToInt()) Data.grader(min) else "${min.roundToInt()}–${Data.grader(maks)}", bold = true))
        }
    }

    private fun kolonne(topp: String, ikon: String?, midt: String, bunn: String) = WaddleUi.column(this, WaddleTokens.SPACE_1).apply {
        val k = this@MainActivity
        gravity = Gravity.CENTER_HORIZONTAL
        addView(WaddleUi.text(k, topp, WaddleTokens.TEXT_SM, muted = true).apply { textAlignment = View.TEXT_ALIGNMENT_CENTER })
        if (ikon != null) addView(WaddleUi.icon(k, ikon, 20))
        addView(WaddleUi.text(k, midt, WaddleTokens.TEXT_SM, bold = true).apply { textAlignment = View.TEXT_ALIGNMENT_CENTER })
        addView(WaddleUi.text(k, bunn, WaddleTokens.TEXT_SM, muted = true).apply { textAlignment = View.TEXT_ALIGNMENT_CENTER })
    }
}
