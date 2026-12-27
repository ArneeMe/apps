package me.arnee.avganger

import android.content.Intent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Side() {
    private var fjerner = false

    override fun ider() = Data.stopp().map { it.id }

    override fun innhold(): View {
        val ui = WaddleUi
        val k = this
        val alle = Data.stopp()
        if (alle.isEmpty()) fjerner = false
        return ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Avganger"))
            if (alle.isEmpty()) addView(ui.text(k, "Legg til stoppene du bruker, så ser du de neste avgangene her.", muted = true))
            alle.forEach { addView(boks(it)) }
            addView(ui.row(k).apply {
                addView(ui.button(k, "Legg til stopp", primary = alle.isEmpty()) { startActivity(Intent(k, LeggTilActivity::class.java)) }, fyll())
                if (alle.isNotEmpty()) {
                    val side = ui.dp(k, WaddleTokens.SPACE_12)
                    val pad = ui.dp(k, WaddleTokens.SPACE_3)
                    addView(ui.icon(k, if (fjerner) "check" else "pencil").apply {
                        layoutParams = LinearLayout.LayoutParams(side, side)
                        setPadding(pad, pad, pad, pad)
                        contentDescription = if (fjerner) "Ferdig" else "Fjern stopp"
                        Deler.klikkbar(this) {
                            fjerner = !fjerner
                            vis()
                        }
                    })
                }
            })
        }
    }

    private fun boks(s: Stopp) = WaddleUi.box(this).apply {
        val ui = WaddleUi
        val k = this@MainActivity
        addView(ui.row(k).apply {
            addView(ui.text(k, s.navn, WaddleTokens.TEXT_LG, bold = true), fyll())
            if (!fjerner) addView(ui.icon(k, "chevron-right", color = ui.palette(k).muted))
        })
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
        if (fjerner) addView(ui.button(k, "Fjern ${s.navn.substringBefore(",")}") {
            Data.lagre(Data.stopp().filter { it.id != s.id })
            vis()
        }) else Deler.klikkbar(this) {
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
