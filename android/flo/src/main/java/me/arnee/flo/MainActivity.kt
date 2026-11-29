package me.arnee.flo

import android.app.Activity
import android.view.Gravity
import android.widget.LinearLayout
import java.time.LocalDate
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
                        Data.naa(o.vann)?.let { (cm, stiger) -> addView(Deler.verdi(k, "Nå", "${cm.toInt()} cm, " + if (stiger) "stiger" else "synker")) }
                        o.vann.filter { it.tid.toInstant().toEpochMilli() > System.currentTimeMillis() }.take(4).forEach { v ->
                            val dag = if (v.tid.toLocalDate() == LocalDate.now()) "" else "i morgen "
                            addView(Deler.verdi(k, if (v.flo) "Flo" else "Fjære", "$dag${Data.kl(v.tid)} · ${v.cm.toInt()} cm"))
                        }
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
                            addView(ui.column(k, WaddleTokens.SPACE_1).apply {
                                gravity = Gravity.CENTER_HORIZONTAL
                                addView(ui.text(k, "%02d".format(t.tid.hour), WaddleTokens.TEXT_SM, muted = true))
                                addView(ui.icon(k, Data.ikon(t.symbol), 20))
                                addView(ui.text(k, Data.grader(t.temp), WaddleTokens.TEXT_SM, bold = true))
                                addView(ui.text(k, if (t.nedbor >= 0.1) "%.1f".format(nb, t.nedbor) else " ", WaddleTokens.TEXT_SM, muted = true))
                            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                        }
                    })
                })
            }
            addView(ui.text(k, "Været er fra MET Norge og tidevannet fra Kartverket, målt fra sjøkartnull. Sola regnes ut på telefonen. Under timene står nedbør i mm.", WaddleTokens.TEXT_SM, muted = true))
        })
    }
}
