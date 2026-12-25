package me.arnee.kamera

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Side(), Direkte.Mottaker {
    private lateinit var skjerm: Skjerm
    private lateinit var status: TextView
    private lateinit var igjen: TextView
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
        bygg()
        folgRotasjon()
    }

    private fun bygg() {
        val pad = Video.dp(this, VideoTokens.VANLIG)
        val lite = Video.dp(this, VideoTokens.LITE)
        skjerm = Skjerm(this, ::spill, ::stans)
        direkteMerke = Video.tekst(this, "● DIREKTE", VideoTokens.LITEN_TEKST, fet = true).apply {
            setTextColor(VideoTokens.DIREKTE)
            background = Video.flate(context, VideoTokens.SLOR, VideoTokens.LITE)
            setPadding(lite, lite / 2, lite, lite / 2)
            visibility = View.GONE
        }
        status = Video.tekst(this, "").apply { gravity = Gravity.CENTER }
        igjen = Video.knapp(this, "Prøv igjen", true) {
            Okt.api(this).provIgjen()
            koble()
        }
        fullKnapp = Video.ikon(this, R.drawable.v_fullskjerm, "Fullskjerm", bunn = VideoTokens.SLOR) { byttFull() }
        overlegg = FrameLayout(this)
        val hel = FrameLayout.LayoutParams.MATCH_PARENT
        val passe = FrameLayout.LayoutParams.WRAP_CONTENT
        fun plass(hvor: Int) = FrameLayout.LayoutParams(passe, passe, hvor).apply { setMargins(lite, lite, lite, lite) }
        skjerm.addView(Video.kolonne(this, VideoTokens.LITE).apply {
            gravity = Gravity.CENTER
            setPadding(pad * 2, 0, pad * 2, 0)
            addView(status)
            addView(igjen)
        }, FrameLayout.LayoutParams(hel, passe, Gravity.CENTER))
        skjerm.addView(overlegg, FrameLayout.LayoutParams(hel, hel))
        skjerm.addView(direkteMerke, plass(Gravity.TOP or Gravity.START))
        skjerm.addView(fullKnapp, plass(Gravity.BOTTOM or Gravity.END).apply {
            width = Video.dp(this@MainActivity, VideoTokens.KNAPP)
            height = width
        })
        topp = Video.rad(this).apply {
            setPadding(pad, 0, lite / 2, 0)
            addView(Video.tekst(context, "Kamera", VideoTokens.STOR_TEKST, fet = true), LinearLayout.LayoutParams(0, passe, 1f))
            addView(Video.ikon(context, R.drawable.v_oppsett, "Oppsett") { apneOppsett() })
        }
        knapper = Video.kolonne(this, VideoTokens.VANLIG).apply { setPadding(pad, pad, pad, pad) }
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
            val m = Video.dp(this@MainActivity, VideoTokens.STOR)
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
                zoom = k.zoom?.naa ?: 0
                if (linse !in k.linser()) linse = Linse.VID
                visKnapper()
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
        direkteMerke.visibility = View.GONE
    }

    private fun bytt(nyLinse: Linse, nyHoy: Boolean) {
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
        val k = Okt.kamera ?: return
        if (k.evner.opptak) knapper.addView(Video.knapp(this, "Historikk", true) {
            startActivity(Intent(this, HistorikkActivity::class.java).putExtra("linse", linse.ordinal))
        }, Video.bred())
        if (k.linser().size > 1) knapper.addView(Video.valg(this, k.linser().map { it.navn }, linse.ordinal) { bytt(Linse.entries[it], hoy) }, Video.bred())
        knapper.addView(Video.valg(this, listOf("Lav", "Høy"), if (hoy) 1 else 0) { bytt(linse, it == 1) }, Video.bred())
        knapper.addView(styrepanel(k), LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL })
        if (!k.evner.punkter) return
        knapper.addView(Video.tekst(this, "Posisjoner", fet = true))
        knapper.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(Video.rad(context).apply {
                val luft = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = Video.dp(context, VideoTokens.LITE) }
                punkter.forEach { p -> addView(Video.knapp(context, p.navn.ifEmpty { "Posisjon ${p.id}" }) { gaTil(p) }, luft) }
                addView(Video.knapp(context, "Lagre posisjon") { nyttPunkt() }, luft)
            })
        }, Video.bred())
    }

    private fun styrepanel(k: Kamera) = Video.rad(this).apply {
        val e = k.evner
        val bunn = if (full) VideoTokens.SLOR else VideoTokens.FLATE
        val side = Video.dp(context, VideoTokens.KNAPP + VideoTokens.LITE)
        if (e.dreie) addView(FrameLayout(context).apply {
            background = Video.flate(context, bunn, 3 * VideoTokens.KNAPP)
            fun pil(bilde: Int, navn: String, op: String, hvor: Int) =
                addView(hold(Video.ikon(context, bilde, navn, VideoTokens.KNAPP + VideoTokens.LITE) {}, { styring.start(op) }, { styring.slipp(op) }), FrameLayout.LayoutParams(side, side, hvor))
            if (e.vippe) pil(R.drawable.v_opp, "Opp", "Up", Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            pil(R.drawable.v_venstre, "Venstre", "Left", Gravity.START or Gravity.CENTER_VERTICAL)
            pil(R.drawable.v_hoyre, "Høyre", "Right", Gravity.END or Gravity.CENTER_VERTICAL)
            if (e.vippe) pil(R.drawable.v_ned, "Ned", "Down", Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        }, LinearLayout.LayoutParams(side * 3, side * 3))
        val omrade = k.zoom
        if (e.zoomKnapp || omrade != null) addView(Video.kolonne(context).apply {
            background = Video.flate(context, bunn, VideoTokens.KNAPP)
            listOf(Triple(R.drawable.v_pluss, "Zoom inn", 1), Triple(R.drawable.v_minus, "Zoom ut", -1)).forEach { (bilde, navn, retning) ->
                val v = Video.ikon(context, bilde, navn, VideoTokens.KNAPP + VideoTokens.LITE) { if (omrade != null) zoom(omrade, retning) }
                val op = if (retning > 0) "ZoomInc" else "ZoomDec"
                addView(if (e.zoomKnapp) hold(v, { styring.start(op) }, { styring.slipp(op) }) else v)
            }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = Video.dp(context, VideoTokens.STOR) })
    }

    private fun zoom(omrade: Zoom, retning: Int) {
        zoom = (zoom + retning * maxOf(1, (omrade.maks - omrade.min) / 10)).coerceIn(omrade.min, omrade.maks)
        val pos = zoom
        hent({ Okt.api(this).zoomTil(pos) }) { r -> r.onFailure { melding(Feil.tekst(it)) } }
    }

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
