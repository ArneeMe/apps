package me.arnee.flo

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import java.util.Locale
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Activity() {
    private val oversikter = HashMap<String, Oversikt>()
    private val feil = HashMap<String, String>()

    override fun onResume() {
        super.onResume()
        hent(false)
    }

    private fun hent(tving: Boolean) {
        vis()
        Data.steder.forEach { s ->
            Thread {
                val r = runCatching { Data.oversikt(this, s, tving) }
                runOnUiThread {
                    r.onSuccess {
                        oversikter[s.sok] = it
                        feil.remove(s.sok)
                    }.onFailure { feil[s.sok] = it.message ?: "Noe gikk galt." }
                    if (oversikter.size == Data.steder.size) FloWidget.oppdaterAlle(this)
                    vis()
                }
            }.start()
        }
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val nb = Locale.forLanguageTag("nb")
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
            Data.steder.forEach { s ->
                val o = oversikter[s.sok]
                addView(ui.box(k).apply {
                    val na = o?.timer?.firstOrNull()
                    addView(ui.row(k, WaddleTokens.SPACE_2).apply {
                        if (na != null) addView(ui.icon(k, Data.ikon(na.symbol)))
                        addView(ui.text(k, s.navn, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                        if (na != null) addView(ui.text(k, Data.grader(na.temp), WaddleTokens.TEXT_LG, bold = true))
                    })
                    if (o == null) {
                        addView(ui.text(k, feil[s.sok] ?: "Henter", WaddleTokens.TEXT_SM, muted = true))
                        return@apply
                    }
                    val sol = Data.solKort(o.sol)
                    addView(ui.text(k, listOfNotNull(na?.let { "${Data.ord(it.symbol)}, ${it.vind.toInt()} m/s" }, sol).joinToString(" · "), WaddleTokens.TEXT_SM, muted = true))
                    addView(ui.row(k, 0).apply {
                        o.timer.drop(1).filterIndexed { i, _ -> i % 3 == 2 }.take(5).forEach { t ->
                            addView(kolonne("%02d".format(t.tid.hour), Data.ikon(t.symbol), Data.grader(t.temp), if (t.nedbor >= 0.1) "%.1f".format(nb, t.nedbor) else " "), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                        }
                    })
                })
            }
            addView(ui.text(k, "Været er fra MET Norge og tidevannet fra Kartverket, målt fra sjøkartnull. Sola regnes ut på telefonen. Under timene står nedbør i mm.", WaddleTokens.TEXT_SM, muted = true))
        })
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
