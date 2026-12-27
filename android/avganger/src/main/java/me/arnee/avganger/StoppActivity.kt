package me.arnee.avganger

import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class StoppActivity : Side() {
    private val stopp by lazy { intent.getStringExtra("id").orEmpty() }

    override fun ider() = listOf(stopp)

    override fun innhold(): View {
        val ui = WaddleUi
        val k = this
        val pa = Data.harSykler(stopp)
        val liste = Data.avganger(stopp)
        return ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, intent.getStringExtra("navn").orEmpty().substringBefore(",")))
            addView(ui.box(k).apply {
                when {
                    liste.isNullOrEmpty() && stopp in Data.feil -> addView(ui.text(k, "Fikk ikke hentet avganger. Sjekk nettet, og dra ned for å prøve igjen.", muted = true))
                    liste == null -> addView(ui.text(k, "Henter", muted = true))
                    liste.isEmpty() -> addView(ui.text(k, "Ingen avganger nå.", muted = true))
                    else -> liste.forEach { addView(rad(it)) }
                }
            })
            val avvik = liste.orEmpty().flatMap { a -> a.avvik.map { it to a.linje } }.groupBy({ it.first }, { it.second })
            if (avvik.isNotEmpty()) addView(ui.box(k).apply {
                avvik.forEach { (tekst, linjer) -> addView(ui.listRow(k, tekst, "Linje ${linjer.distinct().joinToString(", ")}", iconName = "square-alert")) }
            })
            addView(ui.box(k).apply {
                if (pa) addView(bysykler(stopp))
                addView(ui.button(k, if (pa) "Skjul bysykler" else "Vis bysykler") {
                    Data.velgSykler(stopp)
                    if (!pa) Data.hent(listOf(stopp)) {}
                    vis()
                })
            })
            if (liste.orEmpty().any { !it.sanntid && !it.innstilt }) addView(ui.text(k, "Tider i grått er fra ruteplanen, uten sanntid.", WaddleTokens.TEXT_SM, muted = true))
        }
    }

    private fun klokke(tid: Long) = DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochMilli(tid).atZone(ZoneId.systemDefault()))

    private fun rad(a: Avgang) = WaddleUi.row(this, WaddleTokens.SPACE_3).apply {
        val ui = WaddleUi
        val k = this@StoppActivity
        gravity = Gravity.TOP
        addView(linje(a.linje), linjebredde())
        addView(ui.column(k, WaddleTokens.SPACE_1).apply {
            addView(ui.text(k, a.mot, muted = a.innstilt))
            addView(ui.text(k, listOfNotNull(
                klokke(if (a.innstilt) a.planlagt else a.avreise),
                a.plattform.ifEmpty { null }?.let { if (a.tog) "spor $it" else "plattform $it" },
                if (a.innstilt || a.forsinket == 0) null else if (a.forsinket > 0) "${a.forsinket} min sen" else "${-a.forsinket} min for tidlig",
            ).joinToString(", "), WaddleTokens.TEXT_SM, muted = true))
        }, fyll())
        addView(ui.text(k, if (a.innstilt) "Innstilt" else tid(a.minutter), bold = a.innstilt, muted = !a.sanntid && !a.innstilt))
    }

    private fun maler(sykler: Int, plasser: Int) = WaddleUi.row(this, WaddleTokens.SPACE_1 / 2).apply {
        val p = WaddleUi.palette(this@StoppActivity)
        val (fulle, tomme) = Bysykkel.ruter(sykler, plasser)
        repeat(fulle + tomme) { i ->
            addView(View(this@StoppActivity).apply { setBackgroundColor(if (i < fulle) p.accent else p.border) }, LinearLayout.LayoutParams(0, WaddleUi.dp(this@StoppActivity, WaddleTokens.SPACE_3), 1f))
        }
    }

    private fun stasjon(s: Stasjon) = Deler.klikkbar(WaddleUi.column(this, WaddleTokens.SPACE_2).apply {
        val ui = WaddleUi
        val k = this@StoppActivity
        val pad = ui.dp(k, WaddleTokens.SPACE_2)
        setPadding(0, pad, 0, pad)
        addView(ui.row(k, WaddleTokens.SPACE_3).apply {
            addView(ui.text(k, s.navn), fyll())
            addView(ui.text(k, when (s.sykler) {
                0 -> "Tom"
                1 -> "1 sykkel"
                else -> "${s.sykler} sykler"
            }, bold = s.sykler > 0, muted = s.sykler == 0))
        })
        if (s.plasser != null && s.sykler + s.plasser > 0) addView(maler(s.sykler, s.plasser))
        addView(ui.text(k, listOfNotNull(
            "${s.meter} m",
            if (s.elsykler > 0) "${s.elsykler} med motor" else null,
            when (s.plasser) {
                null -> null
                0 -> "ingen plass til retur"
                else -> "${s.plasser} ${if (s.plasser == 1) "ledig plass" else "ledige plasser"}"
            },
        ).joinToString(", "), WaddleTokens.TEXT_SM, muted = true))
    }) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${s.lat},${s.lon}?q=${s.lat},${s.lon}(${Uri.encode(s.navn)})"))) }
    }

    private fun bysykler(id: String) = WaddleUi.column(this).apply {
        val ui = WaddleUi
        val k = this@StoppActivity
        val liste = Data.sykler[id]
        addView(ui.text(k, "Bysykler", bold = true))
        when {
            liste.isNullOrEmpty() && id in Data.sykkelfeil -> addView(ui.text(k, "Fikk ikke hentet bysykler. Sjekk nettet, og dra ned for å prøve igjen.", muted = true))
            liste == null -> addView(ui.text(k, "Henter", muted = true))
            liste.isEmpty() -> addView(ui.text(k, "Ingen bysykler innen ${Bysykkel.RADIUS} m.", muted = true))
            else -> liste.forEach { addView(stasjon(it)) }
        }
    }
}
