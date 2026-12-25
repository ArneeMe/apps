package me.arnee.kamera

import android.app.AlertDialog
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import me.arnee.design.WaddleTokens
import me.arnee.felles.Deler

class OppsettActivity : Side() {
    private lateinit var status: TextView
    private lateinit var kameraet: LinearLayout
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
        val side = Video.dp(this, WaddleTokens.SPACE_6)
        kameraet.addView(lastetegn(), LinearLayout.LayoutParams(side, side).apply { topMargin = side / 2 })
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

    private fun rad(v: Innstilling.Verdi, laster: Boolean = false): View = Video.rad(this).apply {
        val luft = Video.dp(context, WaddleTokens.SPACE_1)
        setPadding(0, luft, 0, luft)
        addView(Video.tekst(context, v.hvilken.navn), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (laster) addView(lastetegn(), LinearLayout.LayoutParams(Video.dp(context, WaddleTokens.SPACE_6), Video.dp(context, WaddleTokens.SPACE_6)).apply { marginEnd = 2 * luft })
        addView(Video.knapp(context, v.tekst, v.pa) { if (v.valg.size <= 3) sett(this, v, v.neste()) else velg(this, v) }.apply {
            gravity = Gravity.CENTER
            minWidth = Video.dp(context, Video.KNAPP + WaddleTokens.SPACE_6)
            contentDescription = "${v.hvilken.navn}: ${v.tekst}" + if (laster) ", lagrer" else ""
            isEnabled = !laster
            if (laster) alpha = 0.5f
        })
    }

    private fun lastetegn() = ProgressBar(this).apply {
        indeterminateTintList = ColorStateList.valueOf(Video.farger(context).accent)
    }

    private fun velg(rad: View, v: Innstilling.Verdi) {
        AlertDialog.Builder(this)
            .setTitle(v.hvilken.navn)
            .setSingleChoiceItems(v.valg.map { it.second }.toTypedArray(), v.valg.indexOfFirst { it.first == v.valgt }) { d, i ->
                d.dismiss()
                sett(rad, v, v.valg[i].first)
            }
            .setNegativeButton("Avbryt", null)
            .show()
    }

    private fun sett(rad: View, v: Innstilling.Verdi, ny: Any) {
        val onsket = v.med(ny)
        val venter = rad(onsket, laster = true)
        if (!bytt(rad, venter)) return
        hent({ Okt.api(this).sett(v.hvilken, ny) }) { r ->
            bytt(venter, rad(if (r.isSuccess) onsket else v))
            r.onFailure { Toast.makeText(this, Feil.tekst(it), Toast.LENGTH_LONG).show() }
        }
    }

    private fun bytt(gammel: View, ny: View): Boolean {
        val plass = kameraet.indexOfChild(gammel)
        if (plass < 0) return false
        kameraet.removeViewAt(plass)
        kameraet.addView(ny, plass, Video.bred())
        return true
    }
}
