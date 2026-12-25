package me.arnee.kamera

import android.app.AlertDialog
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler
import me.arnee.felles.R as F

class MainActivity : Side(), Direkte.Mottaker {
    private lateinit var skjerm: Skjerm
    private lateinit var status: TextView
    private lateinit var igjen: TextView
    private lateinit var beskjed: TextView
    private lateinit var hdKnapp: TextView
    private lateinit var direkteMerke: TextView
    private lateinit var fullKnapp: ImageView
    private lateinit var overlegg: FrameLayout
    private lateinit var topp: LinearLayout
    private lateinit var under: ScrollView
    private lateinit var knapper: LinearLayout
    private lateinit var styring: Styring
    private var direkte: Direkte? = null
    private var synlig = false
    private var linse = Linse.VID
    private var hoy = false
    private var punkter = emptyList<Punkt>()
    private var oppsett = 0
    private var grense: Grense? = null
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
        bygg()
        folgTelefonen()
        folgRotasjon()
    }

    private fun bygg() {
        val pad = Video.dp(this, WaddleTokens.SPACE_4)
        val mork = Video.mork(this)
        val lite = Video.dp(this, WaddleTokens.SPACE_2)
        skjerm = Skjerm(this, ::spill, ::stans)
        direkteMerke = Video.merke(mork, "● DIREKTE").apply {
            setTextColor(Video.farger(mork).accent)
            visibility = View.GONE
        }
        status = Video.tekst(mork, "").apply {
            gravity = Gravity.CENTER
            setBackgroundColor(Video.SLOR)
            setPadding(lite, lite, lite, lite)
        }
        igjen = Video.knapp(mork, "Prøv igjen", true) {
            Okt.api(this).provIgjen()
            koble()
        }
        fullKnapp = Video.ikon(mork, R.drawable.v_fullskjerm, "Fullskjerm", bunn = ColorDrawable(Video.SLOR)) { byttFull() }
        hdKnapp = Video.knapp(mork, "HD") { bytt(linse, !hoy) }.apply { contentDescription = "HD, skarpere bilde" }
        beskjed = Video.merke(mork, "").apply {
            visibility = View.GONE
        }
        overlegg = FrameLayout(this)
        val hel = FrameLayout.LayoutParams.MATCH_PARENT
        val passe = FrameLayout.LayoutParams.WRAP_CONTENT
        fun plass(hvor: Int) = FrameLayout.LayoutParams(passe, passe, hvor).apply { setMargins(lite, lite, lite, lite) }
        skjerm.addView(Video.kolonne(this, WaddleTokens.SPACE_2).apply {
            gravity = Gravity.CENTER
            setPadding(pad * 2, 0, pad * 2, 0)
            addView(status)
            addView(igjen)
        }, FrameLayout.LayoutParams(hel, passe, Gravity.CENTER))
        skjerm.addView(overlegg, FrameLayout.LayoutParams(hel, hel))
        skjerm.addView(direkteMerke, plass(Gravity.TOP or Gravity.START))
        skjerm.addView(beskjed, plass(Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        skjerm.addView(hdKnapp, plass(Gravity.TOP or Gravity.END))
        skjerm.addView(fullKnapp, plass(Gravity.BOTTOM or Gravity.END).apply {
            width = Video.dp(this@MainActivity, Video.KNAPP)
            height = width
        })
        topp = Deler.tittel(this, "Kamera", "gear", "Oppsett") { apneOppsett() }.apply { setPadding(pad, lite, lite / 2, lite) }
        knapper = Video.kolonne(this, WaddleTokens.SPACE_4).apply { setPadding(pad, pad, pad, pad) }
        under = ScrollView(this).apply { addView(knapper) }
        vis(Video.kolonne(this).apply {
            addView(topp, Video.bred())
            addView(skjerm, Video.bred())
            addView(under, LinearLayout.LayoutParams(hel, 0, 1f))
        })
    }

    override fun visFull(pa: Boolean) {
        styring.stopp()
        topp.visibility = if (pa) View.GONE else View.VISIBLE
        under.visibility = topp.visibility
        skjerm.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, if (pa) LinearLayout.LayoutParams.MATCH_PARENT else LinearLayout.LayoutParams.WRAP_CONTENT)
        fullKnapp.setImageResource(if (pa) R.drawable.v_liten else R.drawable.v_fullskjerm)
        fullKnapp.contentDescription = if (pa) "Ut av fullskjerm" else "Fullskjerm"
        overlegg.removeAllViews()
        val k = Okt.kamera
        if (pa && k != null) overlegg.addView(styrepanel(k), FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.BOTTOM).apply {
            val m = Video.dp(this@MainActivity, WaddleTokens.SPACE_6)
            setMargins(m, m, m, m)
        })
    }

    private fun apneOppsett() = startActivity(Intent(this, OppsettActivity::class.java))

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

    override fun onResume() {
        super.onResume()
        if (oppsett != Okt.oppsett) koble()
    }

    override fun onPause() {
        grense = null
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
        oppsett = Okt.oppsett
        stans()
        if (Okt.adresse(this) == null) {
            melding("Skriv inn adressen til kameraet, brukeren og passordet.")
            knapper.removeAllViews()
            knapper.addView(Video.knapp(this, "Sett opp", true) { apneOppsett() }, Video.bred())
            return
        }
        melding("Kobler til …")
        visKnapper()
        hent({
            val k = Okt.hentKamera(this)
            k to if (k.evner.punkter) runCatching { Okt.api(this).punkter() }.getOrDefault(emptyList()) else emptyList()
        }) { r ->
            if (denne != runde) return@hent
            r.onSuccess { (k, p) ->
                punkter = p
                if (linse !in k.linser()) linse = Linse.VID
                visKnapper()
                spill()
            }.onFailure(::visFeil)
        }
    }

    private fun spill() {
        val k = Okt.kamera ?: return
        val flate = skjerm.flate ?: return
        if (!synlig || direkte != null) return
        if (!k.rtspPa) return visFeil(Feil.annet("RTSP er av i kameraet. Slå det på i nettinnstillingene til kameraet for å se video."))
        melding("Henter video …")
        val adresse = Okt.adresse(this) ?: return
        val nokkel = "$linse$hoy"
        val kandidater = Okt.stier[nokkel]?.let(::listOf) ?: k.kandidater(linse, hoy)
        val denne = runde
        hent({ adresse.finn() }) { r ->
            if (denne != runde || direkte != null || skjerm.flate !== flate || nokkel != "$linse$hoy") return@hent
            r.onSuccess {
                direkte = Direkte(it, k.rtspPort, Okt.bruker(this), Okt.passord(this), kandidater, flate, this).apply { start() }
            }.onFailure(::visFeil)
        }
    }

    private fun stans() {
        direkte?.stopp()
        direkte = null
        direkteMerke.visibility = View.GONE
    }

    private fun bytt(nyLinse: Linse, nyHoy: Boolean) {
        if (linse != nyLinse) skjerm.tom()
        linse = nyLinse
        hoy = nyHoy
        stans()
        visKnapper()
        spill()
    }

    override fun spiller(d: Direkte, sti: String) = fra(d) {
        Okt.stier["$linse$hoy"] = sti
        melding("")
        direkteMerke.visibility = View.VISIBLE
    }

    override fun storrelse(d: Direkte, bredde: Int, hoyde: Int) = fra(d) { skjerm.forhold(bredde, hoyde) }

    override fun kobler(d: Direkte) = fra(d) {
        direkteMerke.visibility = View.GONE
        melding("Mistet bildet. Kobler til igjen …")
    }

    override fun feil(d: Direkte, e: Throwable) = fra(d) {
        direkte = null
        Okt.stier.remove("$linse$hoy")
        visFeil(e)
    }

    private fun fra(d: Direkte, gjor: () -> Unit) = runOnUiThread { if (d === direkte) gjor() }

    private fun melding(tekst: String) {
        status.text = tekst
        status.visibility = if (tekst.isEmpty()) View.GONE else View.VISIBLE
        igjen.visibility = View.GONE
    }

    private fun visFeil(e: Throwable) {
        direkteMerke.visibility = View.GONE
        melding(Feil.tekst(e))
        igjen.visibility = View.VISIBLE
    }

    private fun visKnapper() {
        knapper.removeAllViews()
        if (full) visFull(true)
        Video.merk(hdKnapp, hoy)
        hdKnapp.visibility = if (Okt.kamera == null) View.GONE else View.VISIBLE
        val k = Okt.kamera ?: return knapper.addView(Video.knapp(this, "Mine opptak") { apneHistorikk(true) }, Video.bred())
        if (k.linser().size > 1) knapper.addView(Video.valg(this, k.linser().map { it.navn }, linse.ordinal) { bytt(Linse.entries[it], hoy) }, Video.bred())
        knapper.addView(styrepanel(k), LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL })
        if (k.evner.punkter) knapper.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(Video.rad(context).apply {
                val luft = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = Video.dp(context, WaddleTokens.SPACE_2) }
                punkter.forEach { p -> addView(Video.knapp(context, p.navn.ifEmpty { "Posisjon ${p.id}" }) { gaTil(p) }, luft) }
                addView(Video.knapp(context, if (punkter.isEmpty()) "+ Lagre posisjon" else "+") { nyttPunkt() }.apply { contentDescription = "Lagre posisjon" }, luft)
            })
        }, Video.bred())
        knapper.addView(WaddleUi.row(this).apply {
            val halv = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            if (k.evner.opptak) addView(Video.knapp(context, "Se opptak", true) { apneHistorikk(false) }, halv)
            addView(Video.knapp(context, "Mine opptak") { apneHistorikk(true) }, halv)
        }, Video.bred())
    }

    private fun apneHistorikk(mine: Boolean) = startActivity(
        Intent(this, HistorikkActivity::class.java).putExtra("linse", linse.ordinal).putExtra("hoy", hoy).putExtra("mine", mine),
    )

    private fun styrepanel(k: Kamera) = FrameLayout(this).apply {
        val e = k.evner
        if (!e.dreie) return@apply
        val c = if (full) Video.mork(this@MainActivity) else this@MainActivity
        val p = Video.farger(c)
        val side = Video.dp(c, Video.KNAPP)
        fun pil(bilde: Int, navn: String, op: String, x: Int, y: Int) {
            val v = Video.ikon(c, bilde, navn, bunn = WaddleUi.outline(c, if (full) Video.SLOR else p.surface, p.border)) {}
            addView(hold(v, { drei(op) }, { slipp(op) }), FrameLayout.LayoutParams(side, side).apply {
                leftMargin = x * side
                topMargin = y * side
            })
        }
        val midt = if (e.vippe) 1 else 0
        if (e.vippe) pil(R.drawable.v_opp, "Opp", "Up", 1, 0)
        pil(F.drawable.ic_chevron_left, "Venstre", "Left", 0, midt)
        pil(F.drawable.ic_chevron_right, "Høyre", "Right", 2, midt)
        if (e.vippe) pil(R.drawable.v_ned, "Ned", "Down", 1, 2)
    }

    private fun drei(op: String) {
        styring.start(op)
        val g = Grense(op)
        grense = g
        if (Okt.kamera?.kjennerRetning == true) skjerm.postDelayed({ sjekkGrense(g) }, 800)
    }

    private fun slipp(op: String) {
        grense = null
        styring.slipp(op)
    }

    private fun sjekkGrense(g: Grense) {
        if (grense !== g) return
        hent({ Okt.api(this).retning() }, Okt.sjekk) { r ->
            if (grense !== g) return@hent
            if (r.getOrNull()?.let(g::naadd) == true) {
                grense = null
                skjerm.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                beskjed.text = g.tekst()
                beskjed.visibility = View.VISIBLE
                beskjed.removeCallbacks(skjulBeskjed)
                beskjed.postDelayed(skjulBeskjed, 2000)
            } else {
                skjerm.postDelayed({ sjekkGrense(g) }, 400)
            }
        }
    }

    private val skjulBeskjed = Runnable { beskjed.visibility = View.GONE }

    private fun gaTil(p: Punkt) = hent({ Okt.api(this).ptz("ToPos", punkt = p.id) }) { r -> r.onFailure { melding(Feil.tekst(it)) } }

    private fun nyttPunkt() {
        val felt = Video.felt(this, "Navn")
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
                        visKnapper()
                    }.onFailure { melding(Feil.tekst(it)) }
                }
            }
            .setNegativeButton("Avbryt", null)
            .show()
    }
}
