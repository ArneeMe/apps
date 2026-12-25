package me.arnee.kamera

import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import me.arnee.design.WaddleTokens
import me.arnee.felles.Deler

class OppsettActivity : Side() {
    private lateinit var status: TextView
    private lateinit var snu: TextView
    private var runde = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val harPassord = Okt.passord(this).isNotEmpty()
        val adresse = Video.felt(this, "192.168.1.60", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI).apply {
            setText(Okt.adresse(context)?.toString().orEmpty())
        }
        val bruker = Video.felt(this, "Bruker", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS).apply {
            setText(Okt.bruker(context))
        }
        val passord = Video.felt(this, if (harPassord) "Lagret, skriv for å bytte" else "Passord", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        status = Video.tekst(this, "", svak = true)
        snu = Video.knapp(this, "Snu bildet") { snuBildet() }.apply { visibility = View.GONE }
        val pad = Video.dp(this, WaddleTokens.SPACE_4)
        vis(ScrollView(this).apply {
            addView(Video.kolonne(context, WaddleTokens.SPACE_2).apply {
                setPadding(pad, 0, pad, pad)
                addView(Deler.tittel(this@OppsettActivity, "Oppsett", "close", "Lukk") { finish() }.apply { setPadding(0, pad / 2, 0, 0) })
                addView(Video.tekst(context, "Utenfra må VPN være på. HTTP og RTSP må være på i kameraet, men aldri åpne mot internett.", svak = true))
                listOf("Lokal adresse" to adresse, "Bruker" to bruker, "Passord" to passord).forEach { (navn, felt) ->
                    addView(Video.tekst(context, navn, WaddleTokens.TEXT_SM, svak = true).apply { setPadding(0, pad / 2, 0, 0) })
                    addView(felt, Video.bred())
                }
                addView(Video.tekst(context, "Passordet lagres bare i appen på denne telefonen. Det sendes ukryptert på det lokale nettet.", WaddleTokens.TEXT_SM, svak = true).apply { setPadding(0, 0, 0, pad) })
                addView(Video.knapp(context, "Lagre", true) {
                    lagre(adresse.text.toString(), bruker.text.toString().trim(), passord.text.toString())
                }, Video.bred())
                addView(status)
                addView(snu, Video.bred())
            })
        })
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
            if (denne == runde) r.onSuccess { finish() }.onFailure { status.text = Feil.tekst(it) }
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
