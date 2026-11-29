package me.arnee.flo

import android.app.Activity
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
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Flo", "reload", "Oppdater") { hent(true) })
            Data.steder.forEach { s ->
                val o = oversikter[s.sok]
                addView(ui.column(k, WaddleTokens.SPACE_2).apply {
                    addView(ui.text(k, s.navn, WaddleTokens.TEXT_LG, bold = true))
                    if (o == null) {
                        addView(ui.text(k, feil[s.sok] ?: "Henter", muted = true))
                        return@apply
                    }
                    val na = o.timer.firstOrNull()
                    if (na != null) addView(ui.row(k, WaddleTokens.SPACE_3).apply {
                        addView(ui.icon(k, Data.ikon(na.symbol), 48))
                        addView(ui.column(k, WaddleTokens.SPACE_1).apply {
                            addView(ui.text(k, Data.grader(na.temp), WaddleTokens.TEXT_XL, bold = true))
                            addView(ui.text(k, "${Data.ord(na.symbol)}, ${na.vind.toInt()} m/s", muted = true))
                        })
                    })
                    addView(ui.box(k).apply {
                        o.timer.drop(1).filterIndexed { i, _ -> i % 3 == 2 }.take(5).forEach { t ->
                            addView(Deler.verdi(k, "Kl ${t.tid.hour}", "${Data.grader(t.temp)} ${Data.ord(t.symbol)}" + if (t.nedbor >= 0.1) ", %.1f mm".format(java.util.Locale.forLanguageTag("nb"), t.nedbor) else ""))
                        }
                    })
                    addView(ui.box(k).apply {
                        addView(Deler.verdi(k, "Sol i dag", Data.solTekst(o.sol)))
                        addView(Deler.verdi(k, "Sol i morgen", Data.solTekst(o.solIMorgen)))
                    })
                    if (s.tidevann) addView(ui.box(k).apply {
                        Data.naa(o.vann)?.let { (cm, stiger) -> addView(Deler.verdi(k, "Vannet nå", "${cm.toInt()} cm, " + if (stiger) "stiger" else "synker")) }
                        o.vann.filter { it.tid.toInstant().toEpochMilli() > System.currentTimeMillis() }.take(4).forEach { v ->
                            val dag = if (v.tid.toLocalDate() == java.time.LocalDate.now()) "" else "i morgen "
                            addView(Deler.verdi(k, if (v.flo) "Flo" else "Fjære", "$dag${Data.kl(v.tid)} · ${v.cm.toInt()} cm"))
                        }
                    })
                })
            }
            addView(ui.text(k, "Været er fra MET Norge og tidevannet fra Kartverket, målt fra sjøkartnull. Sola regnes ut på telefonen.", WaddleTokens.TEXT_SM, muted = true))
        })
    }
}
