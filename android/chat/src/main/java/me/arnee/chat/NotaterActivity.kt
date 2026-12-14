package me.arnee.chat

import android.app.AlertDialog
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class NotaterActivity : Side() {
    private var s: Samtale? = null
    private val felter = mutableListOf<Triple<J.Obj, EditText, EditText>>()
    private lateinit var innhold: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        innhold = WaddleUi.column(this, WaddleTokens.SPACE_4)
        innhold.addView(WaddleUi.text(this, "Henter notatene", muted = true))
        side(rulle(innhold))
        val id = intent.getStringExtra("id").orEmpty()
        Thread {
            val lest = Lager.les(this, id)
            runOnUiThread {
                if (lest == null) return@runOnUiThread finish()
                s = lest
                vis()
            }
        }.start()
    }

    private fun ta() {
        val n = s ?: return
        felter.forEach { (fane, tittel, tekst) ->
            val navn = tittel.text.toString().trim().ifEmpty { "Uten navn" }
            n.settInnhold(fane, navn, n.festNye(navn, fane.tekst("content"), tekst.text.toString()))
        }
    }

    private fun vis() {
        val n = s ?: return
        val ui = WaddleUi
        val k = this
        val storrelse = Lager.tekst(k)
        val bred = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        felter.clear()
        innhold.removeAllViews()
        innhold.addView(Deler.tittel(k, "Notater"))
        innhold.addView(ui.text(k, "Alle fanene i notatboka til samtalen. Modellen leser dine egne notater med hver tur. ${Samtale.NOTATER.joinToString(", ")} fører appen selv. Det du skriver eller endrer der, får * foran og blir aldri endret eller slettet av appen.", WaddleTokens.TEXT_SM, muted = true))
        n.faner().forEach { fane ->
            val auto = fane.tekst("title") in Samtale.AUTO
            val tittel = Deler.felt(k, "Navn på fanen").apply {
                setText(fane.tekst("title"))
                isEnabled = !auto
            }
            val tekst = Deler.felt(k, if (auto) "Fylles inn av appen" else "Skriv notater her", true).apply {
                setText(fane.tekst("content"))
                minLines = 3
                textSize = storrelse
            }
            felter.add(Triple(fane, tittel, tekst))
            innhold.addView(ui.box(k).apply {
                addView(tittel)
                addView(tekst)
                if (!auto) addView(ui.button(k, "Slett fanen") {
                    AlertDialog.Builder(k)
                        .setMessage("Slette «${fane.tekst("title")}»?")
                        .setPositiveButton("Slett") { _, _ ->
                            ta()
                            n.slettFane(fane)
                            vis()
                        }
                        .setNegativeButton("Avbryt", null)
                        .show()
                })
            })
        }
        innhold.addView(ui.button(k, "Ny fane") {
            ta()
            n.nyFane("Notater")
            vis()
        }, bred)
        innhold.addView(ui.button(k, "Oppsummer historien", primary = true) {
            ta()
            n.settNotat(Samtale.STATUS, " ")
            Lager.settOppsummert(k, n, 0)
            Lager.lagre(k, n)
            finish()
        }, bred)
        innhold.addView(ui.text(k, "Oppsummer historien leser alt og skriver en status med det viktigste: hva som har skjedd, hvor du er nå, hvem som betyr noe og hva som står på spill. Modellen leser statusen først hver tur. Det skjer i bakgrunnen mens samtalen er åpen.", WaddleTokens.TEXT_SM, muted = true))
        innhold.addView(ui.button(k, "Lag notater på nytt") {
            AlertDialog.Builder(k)
                .setMessage("Lage ${Samtale.NOTATER.joinToString(", ")} på nytt fra hele historien? Linjene du har skrevet selv, med * foran, blir stående. Det skjer i bakgrunnen mens samtalen er åpen.")
                .setPositiveButton("Lag på nytt") { _, _ ->
                    ta()
                    Samtale.NOTATER.forEach { navn -> n.settNotat(navn, n.notat(navn).lines().filter { it.trim().startsWith("* ") }.joinToString("\n")) }
                    Lager.settNotert(k, n, 0)
                    Lager.settBygg(k, n, true)
                    Lager.lagre(k, n)
                    finish()
                }
                .setNegativeButton("Avbryt", null)
                .show()
        }, bred)
        innhold.addView(ui.button(k, "Lagre", primary = true) {
            ta()
            Lager.lagre(k, n)
            finish()
        }, bred)
    }
}
