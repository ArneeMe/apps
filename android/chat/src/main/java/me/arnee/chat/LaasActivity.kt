package me.arnee.chat

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class LaasActivity : Side() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var info: TextView
    private lateinit var felt: EditText
    private var forste: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = WaddleUi
        val k = this
        val ny = !Lager.harKode(k)
        info = ui.text(k, if (ny) "Velg en kode for å låse appen." else "Skriv koden.", muted = true)
        felt = Deler.felt(k, "Kode").apply { inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD }
        side(rulle(ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Chat"))
            addView(info)
            addView(felt)
            addView(ui.button(k, if (ny) "Lagre" else "Lås opp", primary = true) { prov() }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }))
        felt.setOnEditorActionListener { _, _, _ ->
            prov()
            true
        }
        felt.requestFocus()
    }

    @Deprecated("Activity API")
    override fun onBackPressed() = finishAffinity()

    private fun prov() {
        val kode = felt.text.toString()
        felt.setText("")
        if (!Lager.harKode(this)) {
            val f = forste
            when {
                kode.length < 4 -> info.text = "Koden må ha minst fire sifre."
                f == null -> {
                    forste = kode
                    info.text = "Skriv koden en gang til."
                }
                f != kode -> {
                    forste = null
                    info.text = "Kodene var ikke like. Velg en kode på nytt."
                }
                else -> {
                    Lager.settKode(this, kode)
                    Laas.lasOpp()
                    finish()
                }
            }
            return
        }
        val vent = Lager.vent(this)
        if (vent > 0) {
            info.text = "For mange feil. Vent ${vent / 1000 + 1} sekunder."
            return
        }
        Thread {
            val riktig = Lager.sjekk(this, kode)
            handler.post {
                if (riktig) {
                    Laas.lasOpp()
                    finish()
                } else {
                    info.text = "Feil kode."
                }
            }
        }.start()
    }
}
