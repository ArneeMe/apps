package me.arnee.chat

import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class NotaterActivity : Side() {
    private lateinit var s: Samtale
    private val felter = mutableMapOf<String, EditText>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        s = Lager.les(this, intent.getStringExtra("id").orEmpty()) ?: return finish()
        val ui = WaddleUi
        val k = this
        side(rulle(ui.column(k, WaddleTokens.SPACE_4).apply {
            addView(Deler.tittel(k, "Notater"))
            addView(ui.text(k, "Appen oppdaterer notatene hver ${Motor.NOTAT_HVER}. tur. Rett det som er feil. Linjer som starter med * endres aldri.", WaddleTokens.TEXT_SM, muted = true))
            Samtale.NOTATER.forEach { navn ->
                addView(ui.text(k, navn, bold = true))
                addView(Deler.felt(k, "Tomt", true).apply { setText(s.notat(navn)) }.also { felter[navn] = it })
            }
            addView(ui.button(k, "Lagre", primary = true) {
                felter.forEach { (navn, f) -> if (f.text.toString() != s.notat(navn)) s.settNotat(navn, f.text.toString()) }
                Lager.lagre(k, s)
                finish()
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }))
    }
}
