package me.arnee.kamera

import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.TextView
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class OppsettActivity : Side() {
    private lateinit var status: TextView
    private lateinit var snu: Button
    private var runde = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = WaddleUi
        val harPassord = Okt.passord(this).isNotEmpty()
        val adresse = Deler.felt(this, "192.168.1.60").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(Okt.adresse(context)?.toString().orEmpty())
        }
        val bruker = Deler.felt(this, "Bruker").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setText(Okt.bruker(context))
        }
        val passord = Deler.felt(this, if (harPassord) "Passord lagret, skriv for å bytte" else "Passord").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        status = ui.text(this, "", muted = true)
        snu = ui.button(this, "Snu bildet") { snuBildet() }.apply { visibility = View.GONE }
        ui.screen(this, ui.column(this, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(this@OppsettActivity, "Oppsett"))
            addView(ui.text(context, "Den lokale adressen til kameraet. Utenfra må VPN være på. HTTP og RTSP må være på i kameraet, men aldri åpne mot internett.", muted = true))
            addView(adresse, bred)
            addView(bruker, bred)
            addView(passord, bred)
            addView(ui.text(context, "Passordet lagres bare i appen på denne telefonen. Det sendes ukryptert på det lokale nettet.", muted = true))
            addView(ui.button(context, "Lagre", primary = true) {
                lagre(adresse.text.toString(), bruker.text.toString().trim(), passord.text.toString())
            }, bred)
            addView(status)
            addView(snu, bred)
        })
        Deler.tastatur(this)
        Okt.kamera?.let(::visKamera)
    }

    private fun lagre(tekst: String, bruker: String, passord: String) {
        val adresse = Adresse.les(tekst)
        if (adresse == null || bruker.isEmpty()) {
            status.text = "Skriv en adresse som 192.168.1.60, og en bruker."
            return
        }
        Okt.lagre(this, adresse, bruker, passord.ifEmpty { null })
        status.text = "Kobler til …"
        snu.visibility = View.GONE
        val denne = ++runde
        hent({ Okt.hentKamera(this) }) { r ->
            if (denne == runde) r.onSuccess(::visKamera).onFailure { status.text = Feil.tekst(it) }
        }
    }

    private fun snuBildet() {
        snu.isEnabled = false
        status.text = "Snur bildet …"
        hent({ Okt.api(this).snu() }) { r ->
            snu.isEnabled = true
            status.text = r.exceptionOrNull()?.let(Feil::tekst) ?: "Bildet er snudd i kameraet. Det gjelder også nye opptak."
        }
    }

    private fun visKamera(k: Kamera) {
        status.text = listOf("Koblet til ${k.modell}", k.fastvare).filter { it.isNotEmpty() }.joinToString("\n")
        snu.visibility = View.VISIBLE
    }
}
