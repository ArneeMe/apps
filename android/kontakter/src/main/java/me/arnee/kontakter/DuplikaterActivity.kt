package me.arnee.kontakter

import android.content.Intent
import me.arnee.design.WaddleTokens
import me.arnee.felles.Deler

class DuplikaterActivity : Grunn() {
    private var grupper: List<List<Kort>>? = null
    private var startet = false

    override fun erStartet() = startet

    override fun start() {
        startet = true
        vis()
    }

    override fun onResume() {
        super.onResume()
        if (startet) hent()
    }

    private fun hent() = bak({ Duplikater.finn(lager.kort(), lager.ikkeLike) }) { r ->
        grupper = r.getOrDefault(emptyList())
        vis()
    }

    private fun vis() {
        val k = this
        val l = grupper
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_4).apply {
            addView(hode("Duplikater", knapp("close", "Lukk") { finish() }))
            addView(ui.text(k, if (l == null) "Leter …" else if (l.isEmpty()) "Ingen duplikater." else "Samme nummer, e-post eller navn. Når du slår dem sammen, vises de som én kontakt. Ingenting slettes, og du kan skille dem igjen fra kontakten.", muted = true))
            l?.forEach { g ->
                addView(ui.box(k).apply {
                    g.forEach { c -> addView(Deler.klikkbar(ui.listRow(k, c.navn, (c.numre.map { Nummer.pent(it) } + c.eposter).joinToString("\n").ifEmpty { null }, "user")) { startActivity(Intent(k, KontaktActivity::class.java).setAction(Intent.ACTION_VIEW).setData(lager.uri(c.id, c.nokkel))) }) }
                    addView(ui.button(k, "Slå sammen", primary = true) {
                        bak({ lager.koble(g.flatMap { c -> lager.raw(c.id).map { it.id } }, true) }) { r ->
                            if (r.isFailure) si("Fikk ikke slått dem sammen.")
                            hent()
                        }
                    })
                    addView(ui.button(k, "Ikke den samme") {
                        lager.ikkeLike = lager.ikkeLike + Duplikater.merke(g)
                        hent()
                    })
                })
            }
        })
    }
}
