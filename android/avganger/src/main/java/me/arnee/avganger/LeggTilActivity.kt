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
        val felt = Deler.felt(k, "Stopp eller bysykkelstasjon").apply {
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, _, _ ->
                sok(text.toString().trim())
                true
            }
        }
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Legg til"))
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
            var stopp: Result<List<Stopp>> = Result.success(emptyList())
            val sok = Thread { stopp = runCatching { Entur.sok(tekst) } }.apply { start() }
            val sykler = runCatching { Bysykkel.treff(stasjoner ?: Entur.alleStasjoner().also { stasjoner = it }, tekst) }
            sok.join()
            runOnUiThread {
                if (mitt != nr || isDestroyed) return@runOnUiThread
                val treff = stopp.getOrDefault(emptyList()).let { it.take(3) + sykler.getOrDefault(emptyList()) + it.drop(3) }
                when {
                    treff.isEmpty() && (stopp.isFailure || sykler.isFailure) -> melding("Fikk ikke søkt. Sjekk nettet og prøv igjen.")
                    treff.isEmpty() -> melding("Fant ingenting som heter det. Prøv et kortere navn.")
                    else -> {
                        liste.removeAllViews()
                        treff.forEach { t ->
                            liste.addView(Deler.klikkbar(WaddleUi.listRow(this, t.navn.substringBefore(","), t.navn.substringAfter(", ", "").ifEmpty { null }, iconName = if (t.sykkel) "bike" else "map-pin")) {
                                if (Data.stopp().none { it.id == t.id }) Data.lagre(Data.stopp() + t)
                                finish()
                            })
                        }
                    }
                }
            }
        }.start()
    }

    private companion object {
        @Volatile var stasjoner: List<Stopp>? = null
    }
}
