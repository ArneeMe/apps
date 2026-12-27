package me.arnee.avganger

import android.content.Intent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Side() {
    private var redigerer = false

    override fun ider() = Data.stopp().map { it.id }

    override fun innhold(): View {
        val ui = WaddleUi
        val k = this
        val alle = Data.stopp()
        if (alle.isEmpty()) redigerer = false
        return ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Avganger"))
            if (alle.isEmpty()) addView(ui.text(k, "Legg til stopp og bysykkelstasjoner du bruker, så ser du dem her.", muted = true))
            alle.forEachIndexed { i, s -> addView(boks(s, i, alle.size)) }
            addView(ui.row(k).apply {
                addView(ui.button(k, "Legg til", primary = alle.isEmpty()) { startActivity(Intent(k, LeggTilActivity::class.java)) }, fyll())
                if (alle.isNotEmpty()) {
                    val side = ui.dp(k, WaddleTokens.SPACE_12)
                    val pad = ui.dp(k, WaddleTokens.SPACE_3)
                    addView(ui.icon(k, if (redigerer) "check" else "pencil").apply {
                        layoutParams = LinearLayout.LayoutParams(side, side)
                        setPadding(pad, pad, pad, pad)
                        contentDescription = if (redigerer) "Ferdig" else "Endre lista"
                        Deler.klikkbar(this) {
                            redigerer = !redigerer
                            vis()
                        }
                    })
                }
            })
        }
    }

    private fun pil(ned: Boolean, s: Stopp, kan: Boolean) = WaddleUi.icon(this, "chevron-left", color = WaddleUi.palette(this).let { if (kan) it.text else it.border }).apply {
        val side = WaddleUi.dp(context, WaddleTokens.SPACE_12)
        val pad = WaddleUi.dp(context, WaddleTokens.SPACE_3)
        layoutParams = LinearLayout.LayoutParams(side, side)
        setPadding(pad, pad, pad, pad)
        rotation = if (ned) -90f else 90f
        contentDescription = "Flytt ${s.navn.substringBefore(",")} ${if (ned) "ned" else "opp"}"
        isEnabled = kan
        if (kan) Deler.klikkbar(this) {
            Data.flytt(s.id, if (ned) 1 else -1)
            vis()
        }
    }

    private fun boks(s: Stopp, plass: Int, antall: Int) = WaddleUi.box(this).apply {
        val ui = WaddleUi
        val k = this@MainActivity
        addView(ui.row(k).apply {
            addView(ui.text(k, if (s.sykkel) s.navn.substringBeforeLast(", ") else s.navn, WaddleTokens.TEXT_LG, bold = true), fyll())
            when {
                redigerer -> {
                    addView(pil(false, s, plass > 0))
                    addView(pil(true, s, plass < antall - 1))
                }
                s.sykkel -> addView(ui.icon(k, "bike", color = ui.palette(k).muted))
                else -> addView(ui.icon(k, "chevron-right", color = ui.palette(k).muted))
            }
        })
        if (redigerer) {
            addView(ui.button(k, "Fjern") {
                Data.lagre(Data.stopp().filter { it.id != s.id })
                vis()
            })
            return@apply
        }
        if (s.sykkel) {
            val stasjon = Data.stasjoner[s.id]
            if (stasjon == null) {
                addView(ui.text(k, if (s.id in Data.feil) "Fikk ikke hentet stasjonen. Dra ned for å prøve igjen." else "Henter", muted = true))
                return@apply
            }
            addView(ui.text(k, antall(stasjon), bold = stasjon.sykler > 0, muted = stasjon.sykler == 0))
            plasser(stasjon)
            Deler.klikkbar(this) { apneKart(stasjon) }
            return@apply
        }
        val liste = Data.avganger(s.id)?.filter { !it.innstilt }
        when {
            liste.isNullOrEmpty() && s.id in Data.feil -> addView(ui.text(k, "Fikk ikke hentet avganger. Sjekk nettet, og dra ned for å prøve igjen.", muted = true))
            liste == null -> addView(ui.text(k, "Henter", muted = true))
            liste.isEmpty() -> addView(ui.text(k, "Ingen avganger nå.", muted = true))
            else -> liste.take(3).forEach { a ->
                addView(ui.row(k, WaddleTokens.SPACE_3).apply {
                    addView(linje(a.linje), linjebredde())
                    addView(ui.text(k, a.mot), fyll())
                    addView(ui.text(k, tid(a.minutter), muted = !a.sanntid))
                })
            }
        }
        if (Data.harSykler(s.id)) addView(sykler(s.id))
        Deler.klikkbar(this) {
            startActivity(Intent(k, StoppActivity::class.java).putExtra("id", s.id).putExtra("navn", s.navn))
        }
    }

    private fun sykler(id: String): TextView {
        val liste = Data.sykler[id]
        val s = liste?.firstOrNull { it.sykler > 0 }
        return WaddleUi.text(this, when {
            liste == null -> if (id in Data.sykkelfeil) "Fikk ikke hentet bysykler." else "Henter bysykler"
            s == null -> "Ingen ledige bysykler innen ${Bysykkel.RADIUS} m."
            else -> "${if (s.sykler == 1) "1 bysykkel" else "${s.sykler} bysykler"} på ${s.navn}, ${s.meter} m"
        }, WaddleTokens.TEXT_SM, muted = s == null)
    }
}
