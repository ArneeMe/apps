package me.arnee.kamera

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Side(), Direkte.Mottaker {
    private lateinit var skjerm: Skjerm
    private lateinit var status: TextView
    private lateinit var knapper: LinearLayout
    private lateinit var styring: Styring
    private var direkte: Direkte? = null
    private var synlig = false
    private var linse = Linse.VID
    private var hoy = false
    private var punkter = emptyList<Punkt>()
    private var zoom = 0
    private var runde = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        linse = Linse.entries[savedInstanceState?.getInt("linse") ?: 0]
        hoy = savedInstanceState?.getBoolean("hoy") ?: false
        styring = Styring(
            Okt.ko,
            { op ->
                val fart = Okt.kamera?.evner?.hastighet == true && op != "Stop"
                Okt.api(this).ptz(op, if (fart) 32 else null)
            },
            { e -> runOnUiThread { melding(Feil.tekst(e)) } },
        )
        skjerm = Skjerm(this, ::spill, ::stans)
        status = WaddleUi.text(this, "", muted = true)
        knapper = WaddleUi.column(this, WaddleTokens.SPACE_6)
        WaddleUi.screen(this, WaddleUi.column(this, WaddleTokens.SPACE_4).apply {
            addView(Deler.tittel(this@MainActivity, "Kamera", "gear", "Sett opp") { startActivity(Intent(this@MainActivity, OppsettActivity::class.java)) })
            addView(skjerm, bred.apply { gravity = Gravity.CENTER_HORIZONTAL })
            addView(status)
            addView(knapper, bred)
        })
    }

    override fun onSaveInstanceState(ut: Bundle) {
        super.onSaveInstanceState(ut)
        ut.putInt("linse", linse.ordinal)
        ut.putBoolean("hoy", hoy)
    }

    override fun onStart() {
        super.onStart()
        synlig = true
        koble()
    }

    override fun onPause() {
        styring.stopp()
        super.onPause()
    }

    override fun onStop() {
        synlig = false
        runde++
        stans()
        super.onStop()
    }

    private fun koble() {
        val denne = ++runde
        stans()
        if (Okt.adresse(this) == null) {
            skjerm.visibility = View.GONE
            melding("Skriv inn adressen til kameraet, brukeren og passordet.")
            knapper.removeAllViews()
            knapper.addView(WaddleUi.button(this, "Sett opp", primary = true) { startActivity(Intent(this, OppsettActivity::class.java)) }, bred)
            return
        }
        skjerm.visibility = View.VISIBLE
        melding("Kobler til …")
        vis()
        hent({
            val k = Okt.hentKamera(this)
            k to if (k.evner.punkter) runCatching { Okt.api(this).punkter() }.getOrDefault(emptyList()) else emptyList()
        }) { r ->
            if (denne != runde) return@hent
            r.onSuccess { (k, p) ->
                punkter = p
                zoom = k.zoom?.naa ?: 0
                if (linse !in k.linser()) linse = Linse.VID
                vis()
                spill()
            }.onFailure(::visFeil)
        }
    }

    private fun spill() {
        val k = Okt.kamera ?: return
        val flate = skjerm.holder?.surface ?: return
        if (!synlig || direkte != null) return
        if (!k.rtspPa) return visFeil(Feil.annet("RTSP er av i kameraet. Slå det på i nettinnstillingene til kameraet for å se video."))
        melding("Henter video …")
        val adresse = Okt.adresse(this) ?: return
        val nokkel = "$linse$hoy"
        val kandidater = Okt.stier[nokkel]?.let(::listOf) ?: k.kandidater(linse, hoy)
        val denne = runde
        hent({ adresse.finn() }) { r ->
            if (denne != runde || direkte != null || skjerm.holder?.surface !== flate || nokkel != "$linse$hoy") return@hent
            r.onSuccess {
                direkte = Direkte(it, k.rtspPort, Okt.bruker(this), Okt.passord(this), kandidater, flate, this).apply { start() }
            }.onFailure(::visFeil)
        }
    }

    private fun stans() {
        direkte?.stopp()
        direkte = null
    }

    private fun bytt(nyLinse: Linse, nyHoy: Boolean) {
        linse = nyLinse
        hoy = nyHoy
        stans()
        vis()
        spill()
    }

    override fun spiller(d: Direkte, sti: String) = fra(d) {
        Okt.stier["$linse$hoy"] = sti
        melding("")
    }

    override fun storrelse(d: Direkte, bredde: Int, hoyde: Int) = fra(d) { skjerm.forhold(bredde, hoyde) }

    override fun kobler(d: Direkte) = fra(d) { melding("Mistet bildet. Kobler til igjen …") }

    override fun feil(d: Direkte, e: Throwable) = fra(d) {
        direkte = null
        Okt.stier.remove("$linse$hoy")
        visFeil(e)
    }

    private fun fra(d: Direkte, gjor: () -> Unit) = runOnUiThread { if (d === direkte) gjor() }

    private fun melding(tekst: String) {
        status.text = tekst
        status.visibility = if (tekst.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun visFeil(e: Throwable) {
        melding(Feil.tekst(e))
        vis(true)
    }

    private fun vis(feilet: Boolean = false) {
        val ui = WaddleUi
        knapper.removeAllViews()
        if (feilet) knapper.addView(ui.button(this, "Prøv igjen", primary = true) {
            Okt.api(this).provIgjen()
            koble()
        }, bred)
        val k = Okt.kamera ?: return
        val e = k.evner
        knapper.addView(ui.column(this).apply {
            if (k.linser().size > 1) addView(valg(k.linser().map { it.navn }, linse.ordinal) { bytt(Linse.entries[it], hoy) }, bred)
            addView(valg(listOf("Lav", "Høy"), if (hoy) 1 else 0) { bytt(linse, it == 1) }, bred)
        }, bred)
        if (e.dreie) knapper.addView(ui.column(this).apply {
            if (e.vippe) addView(styr("Opp", "Up"), bred)
            addView(ui.row(this@MainActivity).apply {
                addView(styr("Venstre", "Left"), fyll)
                addView(styr("Høyre", "Right"), fyll)
            }, bred)
            if (e.vippe) addView(styr("Ned", "Down"), bred)
        }, bred)
        val omrade = k.zoom
        if (e.zoomKnapp || omrade != null) knapper.addView(ui.row(this).apply {
            if (e.zoomKnapp) {
                addView(styr("Zoom ut", "ZoomDec"), fyll)
                addView(styr("Zoom inn", "ZoomInc"), fyll)
            } else if (omrade != null) {
                addView(ui.button(this@MainActivity, "Zoom ut") { zoom(omrade, -1) }, fyll)
                addView(ui.button(this@MainActivity, "Zoom inn") { zoom(omrade, 1) }, fyll)
            }
        }, bred)
        if (e.punkter) knapper.addView(ui.column(this).apply {
            addView(ui.text(this@MainActivity, "Posisjoner", WaddleTokens.TEXT_LG, bold = true))
            punkter.forEach { p -> addView(ui.button(this@MainActivity, p.navn.ifEmpty { "Posisjon ${p.id}" }) { gaTil(p) }, bred) }
            addView(ui.button(this@MainActivity, "Lagre posisjon") { nyttPunkt() }, bred)
        }, bred)
        if (e.opptak) knapper.addView(ui.button(this, "Se opptak") { startActivity(Intent(this, OpptakActivity::class.java)) }, bred)
    }

    private fun styr(navn: String, op: String) = hold(navn, { styring.start(op) }, { styring.slipp(op) })

    private fun zoom(omrade: Zoom, retning: Int) {
        zoom = (zoom + retning * maxOf(1, (omrade.maks - omrade.min) / 10)).coerceIn(omrade.min, omrade.maks)
        val pos = zoom
        hent({ Okt.api(this).zoomTil(pos) }) { r -> r.onFailure { melding(Feil.tekst(it)) } }
    }

    private fun gaTil(p: Punkt) = hent({ Okt.api(this).ptz("ToPos", punkt = p.id) }) { r -> r.onFailure { melding(Feil.tekst(it)) } }

    private fun nyttPunkt() {
        val felt = Deler.felt(this, "Navn")
        AlertDialog.Builder(this)
            .setTitle("Lagre posisjon")
            .setView(felt)
            .setPositiveButton("Lagre") { _, _ ->
                val navn = felt.text.toString().trim().ifEmpty { return@setPositiveButton }
                hent({
                    Okt.api(this).lagrePunkt(navn)
                    Okt.api(this).punkter()
                }) { r ->
                    r.onSuccess {
                        punkter = it
                        vis()
                    }.onFailure { melding(Feil.tekst(it)) }
                }
            }
            .setNegativeButton("Avbryt", null)
            .show()
    }
}
