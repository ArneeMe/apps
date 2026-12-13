package me.arnee.chat

import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class OppsettActivity : Side() {
    private lateinit var s: Samtale
    private val felter = mutableMapOf<String, EditText>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        s = Lager.les(this, intent.getStringExtra("id").orEmpty()) ?: return finish()
        vis()
    }

    private fun felt(navn: String, verdi: String, hint: String, flerlinje: Boolean = true) =
        (felter[navn] ?: Deler.felt(this, hint, flerlinje).apply { setText(verdi) }.also { felter[navn] = it })
            .also { (it.parent as? LinearLayout)?.removeView(it) }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        side(rulle(ui.column(k, WaddleTokens.SPACE_4).apply {
            addView(Deler.tittel(k, "Oppsett"))
            fun bolk(tittel: String, forklaring: String, navn: String, verdi: String, flerlinje: Boolean = true) {
                addView(ui.text(k, tittel, bold = true))
                if (forklaring.isNotEmpty()) addView(ui.text(k, forklaring, WaddleTokens.TEXT_SM, muted = true))
                addView(felt(navn, verdi, tittel, flerlinje))
            }
            bolk("Navn", "", "title", s.felt("title"), false)
            bolk("Utgangspunkt", "Hvem du er, hvor du er og hva som skjer.", "storyOverview", s.felt("storyOverview"))
            bolk("Skrivestil", "Hvordan teksten skal skrives.", "storyWritingStyleCustomInput", s.felt("storyWritingStyleCustomInput"))
            bolk("Svarstil", "For eksempel kort, maks tre setninger.", "svarstil", s.svarstil)
            bolk("Neste svar", "Hva som skal skje i neste svar.", "whatHappensNext", s.felt("whatHappensNext"))
            addView(ui.button(k, "Lagre", primary = true) { lagre() }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }))
    }

    private fun lagre() {
        felter.forEach { (navn, f) ->
            val v = f.text.toString()
            if (navn == "svarstil") {
                if (v != s.svarstil) s.svarstil = v
            } else if (v != s.felt(navn)) {
                s.sett(navn, v)
            }
        }
        Lager.lagre(this, s)
        finish()
    }
}
