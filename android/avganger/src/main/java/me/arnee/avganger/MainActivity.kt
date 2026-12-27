package me.arnee.avganger

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {
    private val avganger = mutableMapOf<String, List<Avgang>>()
    private val feil = mutableSetOf<String>()
    private val fraLager = mutableSetOf<String>()
    private val skriver = Executors.newSingleThreadExecutor()
    private val sykler = mutableMapOf<String, List<Stasjon>>()
    private val sykkelfeil = mutableSetOf<String>()
    private var treff: List<Stopp> = emptyList()
    private var sokTekst = ""
    private var sokMelding: String? = null
    private var redigerer = false
    private val utvidet = mutableSetOf<String>()
    private val hoved = Handler(Looper.getMainLooper())
    private val tikk = object : Runnable {
        override fun run() {
            if (!redigerer && stopp().isNotEmpty()) oppdater()
            hoved.postDelayed(this, 30_000)
        }
    }

    private fun lager() = getSharedPreferences("avganger", Context.MODE_PRIVATE)

    private fun stopp(): List<Stopp> =
        lager().getString("stopp", "")!!.lines().filter { it.contains("|") }.map { Stopp(it.substringBefore("|"), it.substringAfter("|")) }

    private fun lagre(liste: List<Stopp>) {
        lager().edit().putString("stopp", liste.joinToString("\n") { "${it.id}|${it.navn}" }).apply()
    }

    private fun medSykler(): Set<String> = lager().getStringSet("sykler", emptySet())!!

    private fun velgSykler(id: String) {
        val pa = id !in medSykler()
        lager().edit().putStringSet("sykler", if (pa) medSykler() + id else medSykler() - id).apply()
        if (pa) hentSykler(id)
        vis()
    }

    private fun hentSykler(id: String) {
        Thread {
            val resultat = runCatching { Entur.bysykler(id) }
            runOnUiThread {
                resultat.onSuccess {
                    sykler[id] = it
                    sykkelfeil.remove(id)
                }.onFailure { sykkelfeil.add(id) }
                vis()
            }
        }.start()
    }

    private fun fil() = File(filesDir, "avganger.json")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Thread {
            val lest = runCatching {
                val json = JSONObject(fil().readText())
                val na = System.currentTimeMillis()
                json.keys().asSequence().associateWith { id ->
                    val liste = json.getJSONArray(id)
                    (0 until liste.length()).map { liste.getJSONObject(it) }
                        .map { Avgang(it.getString("linje"), it.getString("mot"), it.getLong("avreise"), it.getBoolean("sanntid"), it.optLong("planlagt", it.getLong("avreise")), it.optBoolean("innstilt"), it.optString("plattform"), it.optBoolean("tog")) }
                        .filter { it.avreise >= na }
                }.filterValues { it.isNotEmpty() }
            }.getOrNull() ?: return@Thread
            runOnUiThread {
                lest.forEach { (id, liste) ->
                    if (id !in avganger) {
                        avganger[id] = liste
                        fraLager.add(id)
                    }
                }
                vis()
            }
        }.start()
    }

    private fun lagreAvganger() {
        val kopi = avganger.toMap()
        skriver.execute {
            val json = JSONObject()
            kopi.forEach { (id, liste) ->
                json.put(id, JSONArray(liste.map { JSONObject().put("linje", it.linje).put("mot", it.mot).put("avreise", it.avreise).put("sanntid", it.sanntid).put("planlagt", it.planlagt).put("innstilt", it.innstilt).put("plattform", it.plattform).put("tog", it.tog) }))
            }
            runCatching { fil().writeText(json.toString()) }
        }
    }

    override fun onResume() {
        super.onResume()
        oppdater()
        hoved.postDelayed(tikk, 30_000)
    }

    override fun onPause() {
        super.onPause()
        hoved.removeCallbacks(tikk)
    }

    private fun oppdater() {
        vis()
        stopp().forEach { s ->
            Thread {
                val resultat = runCatching { Entur.avganger(s.id) }
                runOnUiThread {
                    resultat.onSuccess {
                        avganger[s.id] = it
                        feil.remove(s.id)
                        fraLager.remove(s.id)
                        lagreAvganger()
                    }.onFailure { feil.add(s.id) }
                    vis()
                }
            }.start()
            if (s.id in medSykler()) hentSykler(s.id)
        }
    }

    private fun sok(tekst: String) {
        if (tekst.isEmpty()) return
        sokMelding = "Søker …"
        treff = emptyList()
        vis()
        Thread {
            val resultat = runCatching { Entur.sok(tekst) }
            runOnUiThread {
                treff = resultat.getOrDefault(emptyList())
                sokMelding = when {
                    resultat.isFailure -> "Fikk ikke søkt. Sjekk nettet og prøv igjen."
                    treff.isEmpty() -> "Fant ingen stopp som heter det. Prøv et kortere navn."
                    else -> null
                }
                vis()
            }
        }.start()
    }

    private fun full() = lager().getBoolean("full", true)

    private fun visning() = WaddleUi.row(this).apply {
        listOf(false to "Kjapt", true to "Fullt").forEach { (full, navn) ->
            addView(WaddleUi.button(this@MainActivity, navn, primary = full() == full) {
                lager().edit().putBoolean("full", full).apply()
                vis()
            }.apply { isSelected = full() == full }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun klokke(tid: Long) = DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochMilli(tid).atZone(ZoneId.systemDefault()))

    private fun linje(tekst: String) = WaddleUi.text(this, tekst, bold = true)

    private fun linjebredde() = LinearLayout.LayoutParams(WaddleUi.dp(this, WaddleTokens.SPACE_12), LinearLayout.LayoutParams.WRAP_CONTENT)

    private fun fyll() = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

    private fun fullRad(a: Avgang) = WaddleUi.row(this, WaddleTokens.SPACE_3).apply {
        val ui = WaddleUi
        val k = this@MainActivity
        gravity = Gravity.TOP
        addView(linje(a.linje), linjebredde())
        addView(ui.column(k, WaddleTokens.SPACE_1).apply {
            addView(ui.text(k, a.mot, muted = a.innstilt))
            addView(ui.text(k, listOfNotNull(
                klokke(if (a.innstilt) a.planlagt else a.avreise),
                a.plattform.ifEmpty { null }?.let { if (a.tog) "spor $it" else "plattform $it" },
                if (a.innstilt || a.forsinket == 0) null else if (a.forsinket > 0) "${a.forsinket} min forsinket" else "${-a.forsinket} min for tidlig",
            ).joinToString(", "), WaddleTokens.TEXT_SM, muted = true))
        }, fyll())
        addView(ui.text(k, if (a.innstilt) "Innstilt" else tid(a.minutter), bold = a.innstilt, muted = !a.sanntid && !a.innstilt))
    }

    private fun kjappRad(neste: List<Avgang>) = WaddleUi.row(this, WaddleTokens.SPACE_1).apply {
        val ui = WaddleUi
        val k = this@MainActivity
        addView(linje(neste[0].linje), linjebredde())
        addView(ui.text(k, neste[0].mot).apply {
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }, fyll())
        repeat(3) { i ->
            val a = neste.getOrNull(i)
            addView(ui.text(k, if (a == null) "" else if (a.minutter <= 0) "nå" else "${a.minutter}", bold = i == 0, muted = a?.sanntid == false).apply {
                gravity = Gravity.END
            }, LinearLayout.LayoutParams(ui.dp(k, WaddleTokens.SPACE_8), LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        contentDescription = "${neste[0].linje} ${neste[0].mot}, ${neste.joinToString(", ") { tid(it.minutter) }}"
    }

    private fun LinearLayout.kjapt(id: String, liste: List<Avgang>) {
        val linjer = Entur.linjer(liste)
        val vises = if (id in utvidet) linjer else linjer.take(LINJER)
        addView(WaddleUi.text(this@MainActivity, "min", WaddleTokens.TEXT_SM, muted = true).apply { gravity = Gravity.END })
        vises.forEach { addView(kjappRad(it)) }
        if (linjer.size > LINJER) addView(WaddleUi.button(this@MainActivity, if (id in utvidet) "Vis færre" else "Vis alle ${linjer.size}") {
            if (!utvidet.remove(id)) utvidet.add(id)
            vis()
        })
    }

    private fun LinearLayout.fullt(liste: List<Avgang>) {
        val neste = liste.take(10)
        neste.forEach { addView(fullRad(it)) }
        neste.flatMap { a -> a.avvik.map { it to a.linje } }.groupBy({ it.first }, { it.second }).entries.take(3).forEach { (tekst, linjer) ->
            addView(WaddleUi.listRow(this@MainActivity, tekst, "Linje ${linjer.distinct().joinToString(", ")}", iconName = "square-alert"))
        }
    }

    private fun kjappeSykler(id: String): TextView {
        val liste = sykler[id]
        val s = liste?.firstOrNull { it.sykler > 0 }
        return WaddleUi.text(this, when {
            id in sykkelfeil -> "Fikk ikke hentet bysykler."
            liste == null -> "Henter bysykler"
            s == null -> "Ingen ledige bysykler innen ${Bysykkel.RADIUS} m."
            else -> "${if (s.sykler == 1) "1 bysykkel" else "${s.sykler} bysykler"} på ${s.navn}, ${s.meter} m"
        }, WaddleTokens.TEXT_SM, muted = s == null)
    }

    private fun tid(minutter: Long) = when {
        minutter <= 0 -> "nå"
        else -> "$minutter min"
    }

    private fun maler(sykler: Int, plasser: Int) = WaddleUi.row(this, WaddleTokens.SPACE_1 / 2).apply {
        val p = WaddleUi.palette(this@MainActivity)
        val (fulle, tomme) = Bysykkel.ruter(sykler, plasser)
        repeat(fulle + tomme) { i ->
            addView(View(this@MainActivity).apply { setBackgroundColor(if (i < fulle) p.accent else p.border) }, LinearLayout.LayoutParams(0, WaddleUi.dp(this@MainActivity, WaddleTokens.SPACE_3), 1f))
        }
    }

    private fun stasjon(s: Stasjon) = Deler.klikkbar(WaddleUi.column(this, WaddleTokens.SPACE_2).apply {
        val ui = WaddleUi
        val k = this@MainActivity
        val pad = ui.dp(k, WaddleTokens.SPACE_2)
        setPadding(0, pad, 0, pad)
        addView(ui.row(k, WaddleTokens.SPACE_3).apply {
            addView(ui.text(k, s.navn), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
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
        val k = this@MainActivity
        val liste = sykler[id]
        addView(ui.divider(k))
        addView(ui.text(k, "Bysykler", bold = true))
        when {
            id in sykkelfeil -> addView(ui.text(k, "Fikk ikke hentet bysykler. Sjekk nettet og trykk Oppdater.", muted = true))
            liste == null -> addView(ui.text(k, "Henter", muted = true))
            liste.isEmpty() -> addView(ui.text(k, "Ingen bysykler innen ${Bysykkel.RADIUS} m.", muted = true))
            else -> liste.forEach { addView(stasjon(it)) }
        }
    }

    private fun rulle() = findViewById<ViewGroup>(android.R.id.content).getChildAt(0)

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val y = rulle()?.scrollY ?: 0
        val innhold = ui.column(k, WaddleTokens.SPACE_6).apply {
            val leggTil = redigerer || stopp().isEmpty()
            addView(Deler.tittel(k, "Avganger", if (redigerer) "check" else "pencil", if (redigerer) "Ferdig" else "Rediger stopp") {
                redigerer = !redigerer
                treff = emptyList()
                sokMelding = null
                vis()
            })
            if (stopp().isNotEmpty() && !redigerer) addView(visning())
            stopp().forEach { s ->
                addView(ui.box(k).apply {
                    val pa = s.id in medSykler()
                    addView(ui.row(k).apply {
                        addView(ui.text(k, s.navn, WaddleTokens.TEXT_LG, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                        val side = ui.dp(k, WaddleTokens.SPACE_12)
                        val pad = ui.dp(k, WaddleTokens.SPACE_3)
                        addView(ui.icon(k, "bike", color = if (pa) ui.palette(k).accent else ui.palette(k).muted).apply {
                            layoutParams = LinearLayout.LayoutParams(side, side)
                            setPadding(pad, pad, pad, pad)
                            contentDescription = if (pa) "Skjul bysykler" else "Vis bysykler"
                            Deler.klikkbar(this) { velgSykler(s.id) }
                        })
                    })
                    val liste = avganger[s.id]?.filter { it.avreise > System.currentTimeMillis() - 30_000 }
                    if (s.id in fraLager && s.id !in feil) addView(ui.text(k, "Oppdaterer", muted = true))
                    when {
                        s.id in feil -> addView(ui.text(k, "Fikk ikke hentet avganger. Sjekk nettet og trykk Oppdater.", muted = true))
                        liste == null -> addView(ui.text(k, "Henter", muted = true))
                        liste.isEmpty() -> addView(ui.text(k, "Ingen avganger nå.", muted = true))
                        full() -> fullt(liste)
                        else -> kjapt(s.id, liste)
                    }
                    if (pa) addView(if (full()) bysykler(s.id) else kjappeSykler(s.id))
                    if (redigerer) addView(ui.button(k, "Fjern ${s.navn.substringBefore(",")}") {
                        lagre(stopp().filter { it.id != s.id })
                        vis()
                    })
                })
            }
            if (stopp().any { s -> avganger[s.id]?.any { !it.sanntid } == true }) addView(ui.text(k, "Tider i grått er fra ruteplanen, uten sanntid.", WaddleTokens.TEXT_SM, muted = true))
            if (stopp().isNotEmpty() && !redigerer) addView(ui.button(k, "Oppdater") { oppdater() })
            if (leggTil) addView(ui.box(k).apply {
                addView(ui.text(k, "Legg til stopp", WaddleTokens.TEXT_LG, bold = true))
                val felt = Deler.felt(k, "Navn på stopp").apply {
                    setText(sokTekst)
                    addTextChangedListener(object : android.text.TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                        override fun afterTextChanged(s: android.text.Editable?) {
                            sokTekst = s.toString()
                        }
                    })
                }
                felt.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
                felt.setOnEditorActionListener { _, _, _ ->
                    sok(felt.text.toString().trim())
                    true
                }
                addView(felt)
                addView(ui.button(k, "Søk") { sok(felt.text.toString().trim()) })
                sokMelding?.let { addView(ui.text(k, it, muted = true)) }
                if (stopp().isEmpty() && treff.isEmpty() && sokMelding == null) addView(ui.text(k, "Skriv navnet på et stopp, trykk Søk og velg det i lista. Du kan legge til flere.", muted = true))
                treff.forEach { t ->
                    addView(Deler.klikkbar(ui.listRow(k, t.navn, null, iconName = "map-pin")) {
                        if (stopp().none { it.id == t.id }) lagre(stopp() + t)
                        treff = emptyList()
                        sokTekst = ""
                        oppdater()
                    })
                }
            })
        }
        ui.screen(this, innhold)
        Deler.tastatur(this)
        rulle()?.let { r -> r.post { r.scrollTo(0, y) } }
    }

    private companion object {
        const val LINJER = 8
    }
}
