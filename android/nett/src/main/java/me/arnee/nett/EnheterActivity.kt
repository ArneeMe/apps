package me.arnee.nett

import android.content.Intent
import android.os.Bundle
import android.view.View
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class EnheterActivity : Side() {
    private var n: Eget? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        oppdater()
    }

    override fun onResume() {
        Enheter.endret = { vis() }
        super.onResume()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) Enheter.stopp(this)
    }

    override fun oppdater() {
        n = Tilstand.eget(this)
        n?.let { eget -> Enheter.sok(this, eget) { drar = false } }
        if (n == null) drar = false
    }

    override fun innhold(): View {
        val ui = WaddleUi
        val k = this
        val alle = Enheter.alle()
        return ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Enheter"))
            if (n == null) {
                addView(tekst("Koble til et wifi-nett først."))
                return@apply
            }
            addView(tekst(if (Enheter.soker) "Søker, ${alle.size} funnet" else if (alle.size == 1) "Fant bare denne telefonen." else "${alle.size} enheter"))
            if (alle.isNotEmpty()) addView(ui.box(k).apply {
                alle.forEach { e ->
                    val (ikon, slag) = e.slag(n)
                    val navn = e.navn ?: slag.ifEmpty { "Ukjent enhet" }
                    addView(Deler.klikkbar(ui.listRow(k, navn, listOf(e.ip, slag).filter { it.isNotEmpty() && it != navn }.joinToString(", "), iconName = ikon)) {
                        startActivity(Intent(k, EnhetActivity::class.java).putExtra("ip", e.ip))
                    })
                }
            })
            if (!Enheter.soker) addView(ui.text(k, "Enheter som sover eller ikke svarer, vises ikke. Et gjestenett kan skjule alle andre. Android skjuler MAC-adressene for apper.", WaddleTokens.TEXT_SM, muted = true))
        }
    }
}
