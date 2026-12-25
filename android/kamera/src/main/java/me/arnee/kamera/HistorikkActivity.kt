package me.arnee.kamera

import android.app.AlertDialog
import android.content.res.ColorStateList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.R as F

val NORSK: Locale = Locale.forLanguageTag("nb-NO")

class HistorikkActivity : Side(), Spiller.Hendelser {
    private lateinit var spiller: Spiller
    private lateinit var tidslinje: Tidslinje
    private lateinit var dagTekst: TextView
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
    private var henting: Henting? = null
    private var mine = false
    private var bareStjerner = false
    private var skalLagres: Pair<Klipp, Boolean>? = null
    private lateinit var handlinger: LinearLayout
    private lateinit var filter: LinearLayout
    private val filer = HashMap<String, File>()

    override fun kanRotere() = gjeldende != null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        cacheDir.listFiles { f -> f.name.startsWith("klipp") }?.forEach { it.delete() }
        linse = Linse.entries[savedInstanceState?.getInt("linse") ?: intent.getIntExtra("linse", 0)]
        hoy = savedInstanceState?.getBoolean("hoy") ?: intent.getBooleanExtra("hoy", false)
        mine = intent.getBooleanExtra("mine", false)
        savedInstanceState?.getString("dag")?.let {
            dag = LocalDate.parse(it)
            maned = YearMonth.from(dag)
            valgtDag = true
        }
        folgTelefonen()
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
        val pad = Video.dp(this, WaddleTokens.SPACE_4)
        spiller = Spiller(Video.mork(this), this)
        spiller.visHd(!mine)
        handlinger = WaddleUi.row(this).apply {
            setPadding(pad, pad / 2, pad, pad / 2)
            visibility = View.GONE
        }
        filter = Video.kolonne(this).apply { setPadding(pad, pad, pad, 0) }
        tidslinje = Tidslinje(this) { s -> Dagslinje.finn(dag, klipp, s)?.let { spill(it.klipp, it.inni * 1000, true) } }
        dagTekst = Video.tekst(this, "", fet = true).apply {
            gravity = Gravity.CENTER
            minHeight = Video.dp(context, Video.KNAPP)
            setOnClickListener { visKalender(kalenderRull.visibility != View.VISIBLE) }
        }
        melding = Video.tekst(this, "", svak = true).apply {
            setPadding(pad, pad, pad, pad)
            setTextIsSelectable(true)
        }
        liste = ListView(this).apply {
            adapter = rader
            divider = null
            setOnItemClickListener { _, _, i, _ -> spill(klipp[i], 0, true) }
        }
        kalender = Video.kolonne(this).apply { setPadding(pad, 0, pad, pad) }
        kalenderRull = ScrollView(this).apply {
            addView(kalender)
            setBackgroundColor(Video.farger(context).bg)
            visibility = View.GONE
        }
        under = Video.kolonne(this).apply {
            addView(handlinger, Video.bred())
            if (mine) addView(filter, Video.bred()) else addView(Video.rad(context).apply {
                addView(Video.ikon(context, F.drawable.ic_chevron_left, "Dagen før") { gaTil(dag.minusDays(1)) })
                addView(dagTekst, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(Video.ikon(context, F.drawable.ic_calendar, "Velg dato") { visKalender(kalenderRull.visibility != View.VISIBLE) })
                addView(Video.ikon(context, F.drawable.ic_chevron_right, "Dagen etter") { if (dag < LocalDate.now()) gaTil(dag.plusDays(1)) })
            }, Video.bred())
            if (!mine) addView(tidslinje, Video.bred())
            addView(FrameLayout(context).apply {
                addView(Video.kolonne(context).apply {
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
        spiller.tom(tomTekst())
    }

    private fun tomTekst() = if (mine) "Velg et opptak." else "Velg et klipp, eller dra i tidslinjen."

    override fun visFull(pa: Boolean) {
        under.visibility = if (pa) View.GONE else View.VISIBLE
        spiller.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, if (pa) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT)
        spiller.full(pa)
    }

    private fun visMine() {
        val denne = ++runde
        hent({ Mine.rydd(this) }, Okt.lagring) { r ->
            if (denne != runde) return@hent
            val alle = r.getOrDefault(emptyList())
            klipp = alle.filter { it.stjerne || !bareStjerner }.map { it.klipp }.sortedByDescending { it.fra }
            filter.removeAllViews()
            filter.addView(Video.valg(this, listOf("Alle", "Stjerner"), if (bareStjerner) 1 else 0) {
                bareStjerner = it == 1
                visMine()
            }, Video.bred())
            oppdater(when {
                klipp.isNotEmpty() -> ""
                alle.isEmpty() -> "Ingen opptak ennå. Åpne et opptak, og velg Last ned eller Stjerne."
                else -> "Ingen opptak med stjerne."
            })
        }
    }

    private fun sok(tilbakeTil: Int? = null) {
        if (mine) return visMine()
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
            finn(api, l, h, m, fast)
        }) { r ->
            if (denne != runde) return@hent
            r.onSuccess {
                linse = it.linse
                hoy = it.hoy
                dager = it.dager
                dag = it.dag
                maned = YearMonth.from(it.dag)
                klipp = it.klipp
                klipp.firstOrNull()?.let { k -> tidslinje.sett(Dagslinje.sekund(dag, k)) }
                oppdater(if (klipp.isEmpty()) "Ingen opptak denne dagen." else "")
                if (tilbakeTil != null) Dagslinje.finn(dag, klipp, tilbakeTil)?.let { t -> spill(t.klipp, t.inni * 1000, true) }
            }.onFailure { oppdater(Feil.tekst(it)) }
        }
    }

    private class Funn(val linse: Linse, val hoy: Boolean, val dager: Set<LocalDate>, val dag: LocalDate, val klipp: List<Klipp>)

    private fun finn(api: Api, l: Linse, h: Boolean, m: YearMonth, fast: LocalDate?): Funn {
        var feil: Feil? = null
        for ((lin, hd) in listOf(l to h, l to !h, Linse.VID to h, Linse.VID to !h).distinct()) {
            try {
                val d = api.dager(m, lin, hd).ifEmpty { if (fast == null) api.dager(m.minusMonths(1), lin, hd) else emptySet() }
                if (d.isEmpty()) continue
                val vis = fast ?: d.max()
                return Funn(lin, hd, d, vis, api.klipp(vis, lin, hd))
            } catch (e: Feil) {
                if (e.type == Feil.Type.PASSORD || e.type == Feil.Type.KONTAKT) throw e
                feil = e
            }
        }
        throw feil ?: Feil.annet("Fant ingen opptak på minnekortet.")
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
        folgTelefonen()
        spiller.tom(tomTekst())
        avbryt()
        visHandlinger()
    }

    private fun spill(k: Klipp, fra: Int, start: Boolean) {
        if (k == gjeldende && start && henting?.avbrutt == false) {
            spiller.spol(fra)
            return
        }
        avbryt()
        gjeldende = k
        folgTelefonen()
        posisjon = fra
        rader.notifyDataSetChanged()
        visHandlinger()
        val denne = Henting()
        henting = denne
        spiller.apne(k, fra, start, denne::framdrift)
        val hentet = filer[k.navn]
        val lagret = Mine.finn(this, k.navn)
        when {
            hentet != null -> spiller.klar { it.setDataSource(hentet.path) }
            lagret != null -> spiller.klar { it.setDataSource(this, Uri.parse(lagret.sted)) }
            else -> last(k, denne)
        }
    }

    private fun last(k: Klipp, denne: Henting) {
        val fil = File.createTempFile("klipp", ".mp4", cacheDir)
        val l = linse
        val h = hoy
        hent({ Okt.api(this).hent(k, l, h, fil, denne) }, Okt.nedlasting) { r ->
            if (r.isFailure || denne.avbrutt) fil.delete() else husk(k.navn, fil)
            if (henting !== denne) return@hent
            r.onSuccess {
                spiller.klar { it.setDataSource(fil.path) }
                skalLagres?.let { (klipp, stjerne) -> if (klipp == k) lagre(k, stjerne) }
            }.onFailure { visFeil(Feil.tekst(it), "") }
        }
    }

    private fun husk(navn: String, fil: File) {
        filer[navn] = fil
        if (filer.size > 10) filer.keys.first { it != gjeldende?.navn }.let { filer.remove(it)?.delete() }
    }

    private fun avbryt() {
        henting?.avbryt()
        henting = null
        if (skalLagres != null) Toast.makeText(this, "Opptaket ble ikke lagret på telefonen. Prøv igjen, og vent til det er hentet.", Toast.LENGTH_LONG).show()
        skalLagres = null
    }

    private fun visHandlinger(venter: Boolean = false) {
        handlinger.removeAllViews()
        val k = gjeldende
        handlinger.visibility = if (k == null) View.GONE else View.VISIBLE
        if (k == null) return
        val halv = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        val l = Mine.finn(this, k.navn)
        if (venter) {
            handlinger.addView(Video.tekst(this, "Lagrer på telefonen …", svak = true).apply {
                gravity = Gravity.CENTER_VERTICAL
                minHeight = Video.dp(context, Video.KNAPP)
            }, halv)
            return
        }
        handlinger.addView(Video.ikonknapp(this, F.drawable.ic_star, "Stjerne", l?.stjerne == true) {
            if (l == null) return@ikonknapp lagre(k, true)
            endre { Mine.stjerne(this, k.navn, !l.stjerne) }
        }, halv)
        handlinger.addView(if (l == null) {
            Video.ikonknapp(this, F.drawable.ic_download, "Last ned", false) { lagre(k, false) }
        } else {
            Video.ikonknapp(this, F.drawable.ic_trash, "Slett", false) { sporSlett(k) }
        }, halv)
    }

    private fun lagre(k: Klipp, stjerne: Boolean) {
        val fil = filer[k.navn]
        if (fil == null) {
            if (henting?.avbrutt != false) spill(k, 0, true)
            skalLagres = k to stjerne
            return visHandlinger(true)
        }
        skalLagres = null
        visHandlinger(true)
        endre { Mine.lagre(this, k, fil, stjerne) }
    }

    private fun endre(gjor: () -> Unit) = hent(gjor, Okt.lagring) { r ->
        r.onFailure { Toast.makeText(this, Feil.tekst(it), Toast.LENGTH_LONG).show() }
        visHandlinger()
        if (mine) visMine() else rader.notifyDataSetChanged()
    }

    private fun sporSlett(k: Klipp) {
        AlertDialog.Builder(this)
            .setMessage("Slette opptaket fra telefonen? Det blir ikke slettet fra kameraet.")
            .setPositiveButton("Slett") { _, _ ->
                if (mine) slutt()
                endre { Mine.slett(this, k.navn) }
            }
            .setNegativeButton("Avbryt", null)
            .show()
    }

    override fun nabo(steg: Int) {
        Dagslinje.nabo(klipp, gjeldende, steg)?.let { spill(it, 0, true) }
    }

    override fun fullskjerm() = byttFull()

    override fun hd() {
        val k = gjeldende ?: return
        val naa = Dagslinje.sekund(dag, k) + spiller.stopp() / 1000
        valgtDag = true
        hoy = !hoy
        slutt()
        sok(naa)
    }

    override fun provIgjen() {
        gjeldende?.let { spill(it, posisjon, true) }
    }

    @Suppress("DEPRECATION")
    override fun lukk() = onBackPressed()

    override fun posisjon(ms: Int) {
        if (!mine) gjeldende?.let { tidslinje.sett(Dagslinje.sekund(dag, it) + ms / 1000) }
    }

    override fun feil(detalj: String) {
        val k = gjeldende ?: return
        val spor = filer[k.navn]?.let(::spor).orEmpty()
        visFeil("Telefonen fikk ikke vist klippet. Du kan fortsatt laste det ned.", listOf(spor, detalj).filter { it.isNotEmpty() }.joinToString("\n"))
    }

    private fun visFeil(tekst: String, mer: String) {
        val detaljer = listOf(henting?.detaljer().orEmpty(), mer).filter { it.isNotEmpty() }.joinToString("\n")
        avbryt()
        spiller.visFeil(tekst)
        visHandlinger()
        oppdater(if (detaljer.isEmpty()) "" else "Detaljer om feilen:\n$detaljer")
    }

    private fun spor(fil: File): String {
        val x = MediaExtractor()
        return try {
            x.setDataSource(fil.path)
            (0 until x.trackCount).joinToString("\n") { i ->
                val f = x.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) "Spor: $mime ${f.getInteger(MediaFormat.KEY_WIDTH)} × ${f.getInteger(MediaFormat.KEY_HEIGHT)}" else "Spor: $mime"
            }.ifEmpty { "Spor: ingen" }
        } catch (e: Exception) {
            "Spor: kan ikke leses"
        } finally {
            x.release()
        }
    }

    private fun oppdater(tekst: String) {
        dagTekst.text = dag.format(DateTimeFormatter.ofPattern("EEEE d. MMMM", NORSK)).replaceFirstChar { it.uppercase(NORSK) }
        melding.text = tekst
        melding.visibility = if (tekst.isEmpty()) View.GONE else View.VISIBLE
        tidslinje.vis(dag, klipp)
        spiller.hd(hoy)
        rader.notifyDataSetChanged()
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
            addView(Video.ikon(context, F.drawable.ic_chevron_left, "Forrige måned") { byttManed(maned.minusMonths(1)) })
            addView(Video.tekst(context, maned.format(DateTimeFormatter.ofPattern("LLLL yyyy", NORSK)), fet = true).apply { gravity = Gravity.CENTER }, fyll)
            addView(Video.ikon(context, F.drawable.ic_chevron_right, "Neste måned") { byttManed(maned.plusMonths(1)) })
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
                            minHeight = Video.dp(context, Video.KNAPP)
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
                val pad = Video.dp(context, WaddleTokens.SPACE_4)
                setPadding(pad, 0, pad, 0)
                minimumHeight = Video.dp(context, 56)
                addView(Video.tekst(context, "", fet = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(Video.tekst(context, "", WaddleTokens.TEXT_SM, svak = true))
                val side = Video.dp(context, WaddleTokens.SPACE_4)
                addView(ImageView(context), LinearLayout.LayoutParams(side, side).apply { marginStart = pad / 2 })
            }
            val k = klipp[i]
            val valgt = k == gjeldende
            val farger = Video.farger(rad.context)
            (rad.getChildAt(0) as TextView).run {
                text = k.fra.format(if (mine) DATO else KLOKKE)
                setTextColor(if (valgt) farger.accent else farger.text)
            }
            (rad.getChildAt(1) as TextView).text = detalj(k)
            val l = Mine.finn(this@HistorikkActivity, k.navn)
            (rad.getChildAt(2) as ImageView).run {
                visibility = if (l == null || mine && !l.stjerne) View.INVISIBLE else View.VISIBLE
                setImageResource(if (l?.stjerne == true) F.drawable.ic_star else F.drawable.ic_check)
                imageTintList = ColorStateList.valueOf(farger.accent)
                contentDescription = if (l?.stjerne == true) "Har stjerne" else "Lastet ned"
            }
            rad.setBackgroundColor(if (valgt) farger.surface else farger.bg)
            return rad
        }
    }

    private fun detalj(k: Klipp): String {
        val varighet = Dagslinje.tid(Dagslinje.lengde(k) * 1000)
        return if (k.storrelse > 0) "$varighet  ·  " + String.format(NORSK, "%.1f MB", k.storrelse / 1e6) else varighet
    }

    private companion object {
        val KLOKKE: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
        val DATO: DateTimeFormatter = DateTimeFormatter.ofPattern("d. MMM HH:mm", NORSK)
    }
}
