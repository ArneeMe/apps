package me.arnee.avganger

import android.app.Activity
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class LeggTilActivity : Activity() {
    private lateinit var liste: LinearLayout
    private var nr = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = WaddleUi
        val k = this
        Data.start(k)
        liste = ui.column(k)
        val felt = Deler.felt(k, "Navn på stopp").apply {
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, _, _ ->
                sok(text.toString().trim())
                true
            }
        }
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Legg til stopp"))
            addView(felt)
            addView(ui.button(k, "Søk", primary = true) { sok(felt.text.toString().trim()) })
            addView(liste)
        })
        Deler.tastatur(k)
        felt.requestFocus()
    }

    private fun melding(tekst: String) {
        liste.removeAllViews()
        liste.addView(WaddleUi.text(this, tekst, muted = true))
    }

    private fun sok(tekst: String) {
        if (tekst.isEmpty()) return
        val mitt = ++nr
        melding("Søker …")
        Thread {
            val resultat = runCatching { Entur.sok(tekst) }
            runOnUiThread {
                if (mitt != nr || isDestroyed) return@runOnUiThread
                val treff = resultat.getOrDefault(emptyList())
                when {
                    resultat.isFailure -> melding("Fikk ikke søkt. Sjekk nettet og prøv igjen.")
                    treff.isEmpty() -> melding("Fant ingen stopp som heter det. Prøv et kortere navn.")
                    else -> {
                        liste.removeAllViews()
                        treff.forEach { t ->
                            liste.addView(Deler.klikkbar(WaddleUi.listRow(this, t.navn, null, iconName = "map-pin")) {
                                if (Data.stopp().none { it.id == t.id }) Data.lagre(Data.stopp() + t)
                                finish()
                            })
                        }
                    }
                }
            }
        }.start()
    }
}
