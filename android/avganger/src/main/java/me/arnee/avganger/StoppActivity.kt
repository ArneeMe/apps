package me.arnee.avganger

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
            addView(Deler.tittel(k, intent.getStringExtra("navn").orEmpty().substringBeforeLast(", ")))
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
