package me.arnee.kamera

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

val NORSK: Locale = Locale.forLanguageTag("nb-NO")

class HistorikkActivity : Side(), Spiller.Hendelser {
    private lateinit var spiller: Spiller
    private lateinit var tidslinje: Tidslinje
    private lateinit var dagTekst: TextView
    private lateinit var valgene: LinearLayout
    private lateinit var melding: TextView
    private lateinit var liste: ListView
    private lateinit var kalender: LinearLayout
    private lateinit var kalenderRull: ScrollView
    private lateinit var under: LinearLayout
    private var dag = LocalDate.now()
    private var valgtDag = false
    private var maned = YearMonth.now()
    private var dager = emptySet<LocalDate>()
    private var klipp = emptyList<Klipp>()
    private var linse = Linse.VID
    private var hoy = false
    private var runde = 0
    private var manedRunde = 0
    private var gjeldende: Klipp? = null
    private var posisjon = 0
    private var henting: Kilde? = null
    private val filer = HashMap<String, File>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        cacheDir.listFiles { f -> f.name.startsWith("klipp") }?.forEach { it.delete() }
        linse = Linse.entries[savedInstanceState?.getInt("linse") ?: intent.getIntExtra("linse", 0)]
        hoy = savedInstanceState?.getBoolean("hoy") ?: false
        savedInstanceState?.getString("dag")?.let {
            dag = LocalDate.parse(it)
            maned = YearMonth.from(dag)
            valgtDag = true
        }
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        bygg()
        sok()
    }

    override fun onSaveInstanceState(ut: Bundle) {
        super.onSaveInstanceState(ut)
        if (valgtDag) ut.putString("dag", dag.toString())
        ut.putInt("linse", linse.ordinal)
        ut.putBoolean("hoy", hoy)
    }

    override fun onStart() {
        super.onStart()
        gjeldende?.let { spill(it, posisjon, false) }
    }

    override fun onStop() {
        posisjon = spiller.stopp()
        avbryt()
        super.onStop()
    }

    override fun onDestroy() {
        filer.values.forEach { it.delete() }
        super.onDestroy()
    }

    private fun bygg() {
        val pad = Video.dp(this, VideoTokens.VANLIG)
        spiller = Spiller(this, this)
        tidslinje = Tidslinje(this) { s -> Dagslinje.finn(dag, klipp, s)?.let { spill(it.klipp, it.inni * 1000, true) } }
        dagTekst = Video.tekst(this, "", fet = true).apply {
            gravity = Gravity.CENTER
            minHeight = Video.dp(context, VideoTokens.KNAPP)
            setOnClickListener { visKalender(kalenderRull.visibility != View.VISIBLE) }
        }
        valgene = Video.rad(this).apply { setPadding(pad, pad, pad, pad / 2) }
        melding = Video.tekst(this, "", svak = true).apply { setPadding(pad, pad, pad, pad) }
        liste = ListView(this).apply {
            adapter = rader
            divider = null
            setOnItemClickListener { _, _, i, _ -> spill(klipp[i], 0, true) }
        }
        kalender = Video.kolonne(this).apply { setPadding(pad, 0, pad, pad) }
        kalenderRull = ScrollView(this).apply {
            addView(kalender)
            setBackgroundColor(VideoTokens.BAK)
            visibility = View.GONE
        }
        under = Video.kolonne(this).apply {
            addView(Video.rad(context).apply {
                addView(Video.ikon(context, R.drawable.v_venstre, "Dagen før") { gaTil(dag.minusDays(1)) })
                addView(dagTekst, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(Video.ikon(context, R.drawable.v_kalender, "Velg dato") { visKalender(kalenderRull.visibility != View.VISIBLE) })
                addView(Video.ikon(context, R.drawable.v_hoyre, "Dagen etter") { if (dag < LocalDate.now()) gaTil(dag.plusDays(1)) })
            }, Video.bred())
            addView(tidslinje, Video.bred())
            addView(FrameLayout(context).apply {
                addView(Video.kolonne(context).apply {
                    addView(valgene, Video.bred())
                    addView(melding, Video.bred())
                    addView(liste, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
                })
                addView(kalenderRull)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        vis(Video.kolonne(this).apply {
            addView(spiller, Video.bred())
            addView(under, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        })
        spiller.tom("Velg et klipp, eller dra i tidslinjen.")
    }

    override fun visFull(pa: Boolean) {
        under.visibility = if (pa) View.GONE else View.VISIBLE
        spiller.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, if (pa) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT)
        spiller.full(pa)
    }

    private fun sok() {
        val denne = ++runde
        manedRunde++
        val m = maned
        val fast = dag.takeIf { valgtDag }
        val l = linse
        val h = hoy
        klipp = emptyList()
        oppdater("Søker …")
        hent({
            Okt.hentKamera(this)
            val api = Okt.api(this)
            api.sjekkKort()
            var mnd = m
            var d = api.dager(mnd, l, h)
            if (d.isEmpty() && fast == null) {
                mnd = m.minusMonths(1)
                d = api.dager(mnd, l, h)
            }
            val vis = fast ?: d.maxOrNull() ?: LocalDate.now()
            Triple(d, vis, api.klipp(vis, l, h))
        }) { r ->
            if (denne != runde) return@hent
            r.onSuccess { (d, v, k) ->
                dager = d
                dag = v
                maned = YearMonth.from(v)
                klipp = k
                k.firstOrNull()?.let { tidslinje.sett(Dagslinje.sekund(v, it)) }
                oppdater(if (k.isEmpty()) "Ingen opptak denne dagen." else "")
            }.onFailure { oppdater(Feil.tekst(it)) }
        }
    }

    private fun gaTil(d: LocalDate) {
        val denne = ++runde
        val l = linse
        val h = hoy
        dag = d
        valgtDag = true
        klipp = emptyList()
        visKalender(false)
        slutt()
        oppdater("Henter klipp …")
        hent({ Okt.api(this).klipp(d, l, h) }) { r ->
            if (denne != runde) return@hent
            r.onSuccess { k ->
                klipp = k
                k.firstOrNull()?.let { tidslinje.sett(Dagslinje.sekund(d, it)) }
                oppdater(if (k.isEmpty()) "Ingen opptak denne dagen." else "")
            }.onFailure { oppdater(Feil.tekst(it)) }
        }
    }

    private fun slutt() {
        gjeldende = null
        spiller.tom("Velg et klipp, eller dra i tidslinjen.")
        avbryt()
    }

    private fun spill(k: Klipp, fra: Int, start: Boolean) {
        if (k == gjeldende && start && henting?.lukket == false) {
            spiller.spol(fra)
            return
        }
        avbryt()
        gjeldende = k
        posisjon = fra
        rader.notifyDataSetChanged()
        val ferdig = filer[k.navn]
        val fil = ferdig ?: File.createTempFile("klipp", ".mp4", cacheDir)
        val kilde = Kilde(fil)
        henting = kilde
        if (ferdig != null) kilde.slutt(null)
        spiller.apne(k, kilde, fra, start)
        if (ferdig != null) return
        hent({
            try {
                Okt.api(this).hent(k.navn, fil, { kilde.lukket }, kilde::framdrift)
                if (!kilde.lukket) kilde.slutt(null)
            } catch (e: Throwable) {
                kilde.slutt(e)
                throw e
            }
        }, Okt.nedlasting) { r ->
            if (kilde.ferdig) husk(k.navn, fil) else fil.delete()
            if (henting === kilde) r.onFailure(::feil)
        }
    }

    private fun husk(navn: String, fil: File) {
        filer[navn] = fil
        if (filer.size > 10) filer.keys.first { it != gjeldende?.navn }.let { filer.remove(it)?.delete() }
    }

    private fun avbryt() {
        henting?.close()
        henting = null
    }

    override fun nabo(steg: Int) {
        Dagslinje.nabo(klipp, gjeldende, steg)?.let { spill(it, 0, true) }
    }

    override fun fullskjerm() = byttFull()

    @Suppress("DEPRECATION")
    override fun lukk() = onBackPressed()

    override fun posisjon(ms: Int) {
        gjeldende?.let { tidslinje.sett(Dagslinje.sekund(dag, it) + ms / 1000) }
    }

    override fun feil(e: Throwable?) {
        avbryt()
        spiller.visFeil(e?.let(Feil::tekst) ?: "Telefonen klarte ikke å spille av klippet. Prøv lav oppløsning.")
    }

    private fun oppdater(tekst: String) {
        dagTekst.text = dag.format(DateTimeFormatter.ofPattern("EEEE d. MMMM", NORSK)).replaceFirstChar { it.uppercase(NORSK) }
        melding.text = tekst
        melding.visibility = if (tekst.isEmpty()) View.GONE else View.VISIBLE
        tidslinje.vis(dag, klipp)
        rader.notifyDataSetChanged()
        val linser = Okt.kamera?.linser().orEmpty()
        val halv = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = Video.dp(this@HistorikkActivity, VideoTokens.LITE) }
        valgene.removeAllViews()
        if (linser.size > 1) valgene.addView(Video.valg(this, linser.map { it.navn }, linse.ordinal) {
            linse = Linse.entries[it]
            slutt()
            sok()
        }, halv)
        valgene.addView(Video.valg(this, listOf("Lav", "Høy"), if (hoy) 1 else 0) {
            hoy = it == 1
            slutt()
            sok()
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    }

    private fun visKalender(pa: Boolean) {
        kalenderRull.visibility = if (pa) View.VISIBLE else View.GONE
        if (!pa) return
        if (maned != YearMonth.from(dag)) return byttManed(YearMonth.from(dag))
        tegnKalender()
    }

    private fun byttManed(m: YearMonth) {
        val denne = ++manedRunde
        val l = linse
        val h = hoy
        maned = m
        dager = emptySet()
        tegnKalender("Søker …")
        hent({ Okt.api(this).dager(m, l, h) }) { r ->
            if (denne != manedRunde) return@hent
            r.onSuccess {
                dager = it
                tegnKalender(if (it.isEmpty()) "Ingen opptak denne måneden." else "")
            }.onFailure { tegnKalender(Feil.tekst(it)) }
        }
    }

    private fun tegnKalender(tekst: String = "") {
        val fyll = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        kalender.removeAllViews()
        kalender.addView(Video.rad(this).apply {
            addView(Video.ikon(context, R.drawable.v_venstre, "Forrige måned") { byttManed(maned.minusMonths(1)) })
            addView(Video.tekst(context, maned.format(DateTimeFormatter.ofPattern("LLLL yyyy", NORSK)), fet = true).apply { gravity = Gravity.CENTER }, fyll)
            addView(Video.ikon(context, R.drawable.v_hoyre, "Neste måned") { byttManed(maned.plusMonths(1)) })
        }, Video.bred())
        val tomme = maned.atDay(1).dayOfWeek.value - 1
        ((1 - tomme)..maned.lengthOfMonth()).chunked(7).forEach { uke ->
            kalender.addView(Video.rad(this).apply {
                (uke + List(7 - uke.size) { 0 }).forEach { nr ->
                    val d = if (nr > 0) maned.atDay(nr) else null
                    addView(if (d != null && d in dager) {
                        Video.knapp(context, "$nr", d == dag) { gaTil(d) }.apply {
                            setPadding(0, 0, 0, 0)
                            contentDescription = d.format(DateTimeFormatter.ofPattern("d. MMMM", NORSK))
                        }
                    } else {
                        Video.tekst(context, if (d != null) "$nr" else "", svak = true).apply {
                            gravity = Gravity.CENTER
                            minHeight = Video.dp(context, VideoTokens.KNAPP)
                        }
                    }, LinearLayout.LayoutParams(fyll).apply {
                        val luft = Video.dp(this@HistorikkActivity, 2)
                        setMargins(luft, luft, luft, luft)
                    })
                }
            }, Video.bred())
        }
        if (tekst.isNotEmpty()) kalender.addView(Video.tekst(this, tekst, svak = true))
    }

    private val rader = object : BaseAdapter() {
        override fun getCount() = klipp.size

        override fun getItem(i: Int) = klipp[i]

        override fun getItemId(i: Int) = i.toLong()

        override fun getView(i: Int, gammel: View?, forelder: ViewGroup): View {
            val rad = gammel as? LinearLayout ?: Video.rad(this@HistorikkActivity).apply {
                val pad = Video.dp(context, VideoTokens.VANLIG)
                setPadding(pad, 0, pad, 0)
                minimumHeight = Video.dp(context, 56)
                addView(Video.tekst(context, "", fet = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(Video.tekst(context, "", VideoTokens.LITEN_TEKST, svak = true))
            }
            val k = klipp[i]
            val valgt = k == gjeldende
            (rad.getChildAt(0) as TextView).run {
                text = k.fra.format(KLOKKE)
                setTextColor(if (valgt) VideoTokens.AKSENT else VideoTokens.TEKST)
            }
            (rad.getChildAt(1) as TextView).text = detalj(k)
            rad.setBackgroundColor(if (valgt) VideoTokens.FLATE else VideoTokens.BAK)
            return rad
        }
    }

    private fun detalj(k: Klipp): String {
        val varighet = Dagslinje.tid(Dagslinje.lengde(k) * 1000)
        return if (k.storrelse > 0) "$varighet  ·  " + String.format(NORSK, "%.1f MB", k.storrelse / 1e6) else varighet
    }

    private companion object {
        val KLOKKE: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
    }
}
