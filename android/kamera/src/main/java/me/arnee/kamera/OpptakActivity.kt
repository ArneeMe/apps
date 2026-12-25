package me.arnee.kamera

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class OpptakActivity : Side() {
    private lateinit var innhold: LinearLayout
    private var maned = YearMonth.now()
    private var dag: LocalDate? = null
    private var dager = emptySet<LocalDate>()
    private var klipp: List<Klipp>? = null
    private var linse = Linse.VID
    private var hoy = false
    private var melding = ""
    private var runde = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        innhold = WaddleUi.column(this, WaddleTokens.SPACE_6)
        WaddleUi.screen(this, innhold)
        savedInstanceState?.let {
            maned = YearMonth.parse(it.getString("maned"))
            dag = it.getString("dag")?.let(LocalDate::parse)
            linse = Linse.entries[it.getInt("linse")]
            hoy = it.getBoolean("hoy")
        }
        sok()
    }

    override fun onSaveInstanceState(ut: Bundle) {
        super.onSaveInstanceState(ut)
        ut.putString("maned", maned.toString())
        ut.putString("dag", dag?.toString())
        ut.putInt("linse", linse.ordinal)
        ut.putBoolean("hoy", hoy)
    }

    private fun sok() {
        val denne = ++runde
        val m = maned
        val valgt = dag
        val l = linse
        val h = hoy
        dager = emptySet()
        klipp = null
        melding = "Søker …"
        vis()
        hent({
            Okt.hentKamera(this)
            val api = Okt.api(this)
            api.sjekkKort()
            val d = api.dager(m, l, h)
            val vis = valgt?.takeIf { it in d } ?: d.maxOrNull()
            Triple(d, vis, vis?.let { api.klipp(it, l, h) })
        }) { r ->
            if (denne != runde) return@hent
            r.onSuccess { (d, v, k) ->
                dager = d
                dag = v
                klipp = k
                melding = if (d.isEmpty()) "Ingen opptak denne måneden." else ""
            }.onFailure { melding = Feil.tekst(it) }
            vis()
        }
    }

    private fun velg(d: LocalDate) {
        val denne = ++runde
        val l = linse
        val h = hoy
        dag = d
        klipp = null
        melding = "Henter klipp …"
        vis()
        hent({ Okt.api(this).klipp(d, l, h) }) { r ->
            if (denne != runde) return@hent
            r.onSuccess {
                klipp = it
                melding = ""
            }.onFailure { melding = Feil.tekst(it) }
            vis()
        }
    }

    private fun vis() {
        val ui = WaddleUi
        val linser = Okt.kamera?.linser() ?: listOf(Linse.VID)
        innhold.removeAllViews()
        innhold.addView(Deler.tittel(this, "Opptak", "reload", "Søk igjen") { sok() })
        innhold.addView(ui.column(this).apply {
            if (linser.size > 1) addView(valg(linser.map { it.navn }, linse.ordinal) {
                linse = Linse.entries[it]
                sok()
            }, bred)
            addView(valg(listOf("Lav", "Høy"), if (hoy) 1 else 0) {
                hoy = it == 1
                sok()
            }, bred)
        }, bred)
        innhold.addView(kalender(), bred)
        if (melding.isNotEmpty()) innhold.addView(ui.text(this, melding, muted = true))
        val liste = klipp ?: return
        innhold.addView(ui.column(this, 0).apply {
            dag?.let { addView(ui.text(context, it.format(DateTimeFormatter.ofPattern("d. MMMM", NORSK)), WaddleTokens.TEXT_LG, bold = true)) }
            if (liste.isEmpty()) addView(ui.text(context, "Ingen klipp.", muted = true))
            liste.forEach { k -> addView(Deler.klikkbar(ui.listRow(context, k.fra.format(KLOKKE), detalj(k), "play")) { spill(k) }, bred) }
        }, bred)
    }

    private fun kalender() = WaddleUi.column(this, WaddleTokens.SPACE_1).apply {
        val ui = WaddleUi
        val k = this@OpptakActivity
        addView(ui.row(k).apply {
            addView(pil("chevron-left", "Forrige måned", -1))
            addView(ui.text(k, maned.format(DateTimeFormatter.ofPattern("LLLL yyyy", NORSK)), bold = true).apply { gravity = Gravity.CENTER }, fyll)
            addView(pil("chevron-right", "Neste måned", 1))
        }, bred)
        val tomme = maned.atDay(1).dayOfWeek.value - 1
        ((1 - tomme)..maned.lengthOfMonth()).chunked(7).forEach { uke ->
            addView(ui.row(k, WaddleTokens.SPACE_1).apply {
                (uke + List(7 - uke.size) { 0 }).forEach { nr ->
                    val d = if (nr > 0) maned.atDay(nr) else null
                    addView(if (d != null && d in dager) {
                        ui.button(k, "$nr", primary = d == dag) { velg(d) }.apply {
                            minWidth = 0
                            minimumWidth = 0
                            setPadding(0, 0, 0, 0)
                            contentDescription = d.format(DateTimeFormatter.ofPattern("d. MMMM", NORSK))
                        }
                    } else {
                        ui.text(k, if (d != null) "$nr" else "", muted = true).apply {
                            gravity = Gravity.CENTER
                            minHeight = ui.dp(k, WaddleTokens.SPACE_12)
                        }
                    }, fyll)
                }
            }, bred)
        }
    }

    private fun pil(ikon: String, navn: String, steg: Long) = WaddleUi.icon(this, ikon).apply {
        val side = WaddleUi.dp(context, WaddleTokens.SPACE_12)
        val pad = WaddleUi.dp(context, WaddleTokens.SPACE_3)
        layoutParams = LinearLayout.LayoutParams(side, side)
        setPadding(pad, pad, pad, pad)
        contentDescription = navn
        Deler.klikkbar(this) {
            maned = maned.plusMonths(steg)
            dag = null
            sok()
        }
    }

    private fun detalj(k: Klipp): String {
        val s = Duration.between(k.fra, k.til).seconds.coerceAtLeast(0)
        val varighet = if (s >= 60) "${s / 60} min ${s % 60} s" else "$s s"
        return if (k.storrelse > 0) "$varighet, ${megabyte(k.storrelse)}" else varighet
    }

    private fun spill(k: Klipp) = startActivity(
        Intent(this, SpillActivity::class.java).putExtra("navn", k.navn).putExtra("tittel", k.fra.format(KLOKKE)),
    )

    companion object {
        private val NORSK = Locale("nb", "NO")
        private val KLOKKE = DateTimeFormatter.ofPattern("HH:mm:ss")

        fun megabyte(b: Long) = String.format(NORSK, "%.1f MB", b / 1e6)
    }
}
