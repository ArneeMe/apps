package me.arnee.logg

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class LaasActivity : Side() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var info: TextView
    private lateinit var prikker: TextView
    private var kode = ""
    private var forste: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = WaddleUi
        val k = this
        val ny = !Lager.harKode(k)
        info = ui.text(k, if (ny) "Velg en kode på fire sifre for å låse appen." else "Skriv koden.", muted = true).apply { gravity = Gravity.CENTER_HORIZONTAL }
        prikker = ui.text(k, "", WaddleTokens.TEXT_XL, bold = true).apply { gravity = Gravity.CENTER_HORIZONTAL }
        val tall = GridLayout(k).apply {
            columnCount = 3
            val mellom = ui.dp(k, WaddleTokens.SPACE_2)
            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫").forEach { t ->
                val knapp = ui.button(k, t) {
                    when (t) {
                        "" -> {}
                        "⌫" -> kode = kode.dropLast(1)
                        else -> if (kode.length < 4) kode += t
                    }
                    vis()
                    if (kode.length == 4) handler.postDelayed({ prov() }, 120)
                }.apply {
                    textSize = WaddleTokens.TEXT_XL
                    minHeight = ui.dp(k, WaddleTokens.SPACE_12 + WaddleTokens.SPACE_6)
                    if (t.isEmpty()) visibility = View.INVISIBLE
                }
                addView(knapp, GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply {
                    width = 0
                    setMargins(mellom, mellom, mellom, mellom)
                })
            }
        }
        side(rulle(ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Logg"))
            addView(info)
            addView(prikker)
            addView(tall, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }))
        vis()
    }

    private fun vis() {
        prikker.text = (0 until 4).joinToString(" ") { if (it < kode.length) "●" else "○" }
    }

    @Deprecated("Activity API")
    override fun onBackPressed() = finishAffinity()

    private fun prov() {
        val kode = this.kode
        if (kode.length != 4) return
        this.kode = ""
        vis()
        if (!Lager.harKode(this)) {
            val f = forste
            when {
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
