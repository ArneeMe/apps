package me.arnee.chat

import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class OppsettActivity : Side() {
    private lateinit var s: Samtale
    private val felter = mutableMapOf<String, EditText>()
    private var tracker = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        s = Lager.les(this, intent.getStringExtra("id").orEmpty()) ?: return finish()
        tracker = s.tracker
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
            bolk("Utgangspunkt", "Hvem du er, hvor du er og hva som skjer når det starter.", "storyOverview", s.felt("storyOverview"))
            bolk("Skrivestil", "Hvordan teksten skal skrives.", "storyWritingStyleCustomInput", s.felt("storyWritingStyleCustomInput"))
            bolk("Svarstil", "For eksempel kort, maks tre setninger.", "svarstil", s.svarstil)
            bolk("Hvor det skal gå", "Retningen videre over tid.", "storyArcInstruction", s.felt("storyArcInstruction"))
            bolk("Neste svar", "Hva som skal skje i neste svar. Tømmes ikke av seg selv.", "whatHappensNext", s.felt("whatHappensNext"))
            addView(ui.box(k).apply {
                addView(Deler.verdi(k, "Info å huske", if (tracker) "På" else "Av") {
                    tracker = !tracker
                    vis()
                })
            })
            if (tracker) bolk("Info", "Fakta modellen alltid skal ha med.", "currentTrackedInfo", s.felt("currentTrackedInfo"))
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
        if (tracker != s.tracker) s.settTracker(tracker)
        Lager.lagre(this, s)
        if (intent.getBooleanExtra("ny", false)) startActivity(Intent(this, SamtaleActivity::class.java).putExtra("id", s.id))
        finish()
    }
}
