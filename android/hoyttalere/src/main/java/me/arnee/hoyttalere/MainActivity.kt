package me.arnee.hoyttalere

import android.app.AlertDialog
import android.content.Intent
import android.text.InputType
import android.view.View
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Side() {

    override fun modell() = listOf(Okt.soker, Okt.melding) + Okt.alle().map { s ->
        listOf(s.adresse, s.navn, s.volum, s.dempet, s.synk?.leder, s.status?.spiller, s.status?.linjer)
    }

    override fun innhold(): View {
        val ui = WaddleUi
        val k = this
        val alle = Okt.alle()
        return ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Høyttalere", "reload", "Søk på nytt") { Okt.sok() })
            if (Okt.melding.isNotEmpty()) addView(ui.text(k, Okt.melding))
            alle.forEach { addView(boks(it)) }
            if (Okt.soker) addView(ui.text(k, "Søker …", muted = true))
            if (!Okt.soker && alle.isEmpty()) addView(ui.text(k, "Fant ingen høyttalere fra Bluesound eller Sonos. Telefonen må være på samme nett som dem.", muted = true))
            if (!Okt.soker) addView(ui.button(k, "Skriv inn adresse") { adresse() })
        }
    }

    private fun boks(s: Spiller) = WaddleUi.box(this).apply {
        val ui = WaddleUi
        val k = this@MainActivity
        val leder = s.synk?.leder
        val status = s.status
        addView(ui.row(k).apply {
            val rad = ui.listRow(k, s.navn, when {
                leder != null -> "Følger ${Okt.spiller(leder)?.navn ?: "en gruppe"}"
                status == null || status.linjer.isEmpty() -> "Spiller ikke"
                else -> status.linjer.take(2).joinToString(" – ")
            }, "volume-3")
            addView(Deler.klikkbar(rad) {
                startActivity(Intent(k, SpillerActivity::class.java).putExtra("adresse", s.adresse))
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            if (leder == null && status != null) {
                addView(knapp(k, if (status.spiller) "pause" else "play", if (status.spiller) "Pause ${s.navn}" else "Spill på ${s.navn}") {
                    Okt.gjor(s) { if (status.spiller) s.merke.pause(s.adresse) else s.merke.spill(s.adresse) }
                })
            }
        })
        if (s.volum >= 0) addView(volum(s))
    }

    private fun adresse() {
        val felt = Deler.felt(this, "192.168.1.50").apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI }
        AlertDialog.Builder(this)
            .setTitle("Adressen til høyttaleren")
            .setMessage("Den står i BluOS-appen under Hjelp og diagnostikk, eller i Sonos-appen under Om systemet.")
            .setView(felt)
            .setPositiveButton("Legg til") { _, _ ->
                val tekst = felt.text.toString().trim().trimEnd('/')
                val a = Merke.ALLE.mapNotNull { Bluos.adresse(if (Regex(":\\d+$").containsMatchIn(tekst)) tekst else "$tekst:${it.port}") }.distinct()
                if (a.isEmpty()) {
                    Okt.melding = "Skriv en adresse i hjemmenettet, for eksempel 192.168.1.50."
                    vis()
                } else {
                    Okt.melding = "Kobler til …"
                    vis()
                    var igjen = a.size
                    var fant = false
                    a.forEach { adresse ->
                        Okt.leggTil(adresse) { ok ->
                            fant = fant || ok
                            igjen--
                            Okt.melding = if (fant) "" else if (igjen > 0) "Kobler til …" else "Fant ingen høyttaler på $tekst."
                            vis()
                        }
                    }
                }
            }
            .setNegativeButton("Avbryt", null)
            .show()
    }
}
