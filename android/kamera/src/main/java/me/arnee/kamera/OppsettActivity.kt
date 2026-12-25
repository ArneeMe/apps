package me.arnee.kamera

import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import me.arnee.design.WaddleTokens
import me.arnee.felles.Deler

class OppsettActivity : Side() {
    private lateinit var status: TextView
    private lateinit var kameraet: LinearLayout
    private var runde = 0
    private var lagrer = false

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
        kameraet = Video.kolonne(this)
        val pad = Video.dp(this, WaddleTokens.SPACE_4)
        vis(ScrollView(this).apply {
            addView(Video.kolonne(context, WaddleTokens.SPACE_2).apply {
                setPadding(pad, 0, pad, pad)
                isFocusableInTouchMode = true
                addView(Deler.tittel(this@OppsettActivity, "Oppsett", "close", "Lukk") { finish() }.apply { setPadding(0, pad / 2, 0, 0) })
                addView(kameraet, Video.bred())
                addView(Video.tekst(context, "Tilkobling", WaddleTokens.TEXT_LG, fet = true).apply { setPadding(0, pad, 0, 0) })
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
        kameraet.removeAllViews()
        val denne = ++runde
        hent({ Okt.hentKamera(this) }) { r ->
            if (denne == runde) r.onSuccess { finish() }.onFailure { status.text = Feil.tekst(it) }
        }
    }

    private fun visKamera(k: Kamera) {
        status.text = listOf("Koblet til ${k.modell}", k.fastvare).filter { it.isNotEmpty() }.joinToString("\n")
        melding("Henter innstillingene i kameraet …")
        hentInnstillinger()
    }

    private fun hentInnstillinger() = hent({ Okt.api(this).innstillinger() }) { r ->
        r.onSuccess(::visInnstillinger).onFailure { melding(Feil.tekst(it)) }
    }

    private fun melding(tekst: String) {
        kameraet.removeAllViews()
        kameraet.addView(Video.tekst(this, tekst, svak = true))
    }

    private fun visInnstillinger(alle: List<Innstilling.Verdi>) {
        kameraet.removeAllViews()
        alle.groupBy { it.hvilken.gruppe }.forEach { (gruppe, verdier) ->
            kameraet.addView(Video.tekst(this, gruppe, WaddleTokens.TEXT_LG, fet = true).apply {
                setPadding(0, Video.dp(context, WaddleTokens.SPACE_4), 0, Video.dp(context, WaddleTokens.SPACE_1))
            })
            verdier.forEach { kameraet.addView(rad(it), Video.bred()) }
        }
    }

    private fun rad(v: Innstilling.Verdi) = Video.rad(this).apply {
        val luft = Video.dp(context, WaddleTokens.SPACE_1)
        setPadding(0, luft, 0, luft)
        addView(Video.tekst(context, v.hvilken.navn), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(Video.knapp(context, v.tekst, v.pa) { if (v.bryter) sett(v, v.valg.first { it.first != v.valgt }.first) else velg(v) }.apply {
            gravity = Gravity.CENTER
            minWidth = Video.dp(context, Video.KNAPP + WaddleTokens.SPACE_6)
            contentDescription = "${v.hvilken.navn}: ${v.tekst}"
        })
    }

    private fun velg(v: Innstilling.Verdi) {
        AlertDialog.Builder(this)
            .setTitle(v.hvilken.navn)
            .setSingleChoiceItems(v.valg.map { it.second }.toTypedArray(), v.valg.indexOfFirst { it.first == v.valgt }) { d, i ->
                d.dismiss()
                sett(v, v.valg[i].first)
            }
            .setNegativeButton("Avbryt", null)
            .show()
    }

    private fun sett(v: Innstilling.Verdi, ny: Any) {
        if (lagrer) return
        lagrer = true
        kameraet.alpha = 0.5f
        val api = Okt.api(this)
        hent({
            val feil = runCatching { api.sett(v.hvilken, ny) }.exceptionOrNull()
            feil to api.innstillinger()
        }) { r ->
            lagrer = false
            kameraet.alpha = 1f
            val feil = r.fold({ (f, alle) ->
                visInnstillinger(alle)
                f
            }, { it })
            if (feil != null) Toast.makeText(this, Feil.tekst(feil), Toast.LENGTH_LONG).show()
        }
    }
}
