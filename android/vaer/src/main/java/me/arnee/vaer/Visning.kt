package me.arnee.vaer

import android.content.Context
import android.widget.LinearLayout
import kotlin.math.roundToInt
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi

object Visning {
    val varsler = java.util.concurrent.ConcurrentHashMap<String, Varsel>()
    val feil: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private var lest = false

    private fun fil(context: Context) = java.io.File(context.filesDir, "varsler.json")

    @Synchronized
    fun lesLagret(context: Context): Boolean {
        if (lest) return false
        lest = true
        val o = runCatching { org.json.JSONObject(fil(context).readText()) }.getOrNull() ?: return false
        val na = System.currentTimeMillis()
        val iDag = java.time.LocalDate.now()
        var nye = false
        o.keys().forEach { navn ->
            runCatching {
                val v = o.getJSONObject(navn)
                val timer = v.getJSONArray("timer")
                val dager = v.getJSONArray("dager")
                Varsel(
                    v.getLong("hentet"),
                    v.getLong("utloper"),
                    (0 until timer.length()).map { timer.getJSONArray(it) }
                        .map { t -> Time(t.getLong(0), t.getInt(1), t.getDouble(2), t.getDouble(3), t.getDouble(4), t.getString(5)) }
                        .filter { it.tid + 3_600_000 > na },
                    (0 until dager.length()).map { dager.getJSONArray(it) }
                        .map { d -> Dag(java.time.LocalDate.ofEpochDay(d.getLong(0)), d.getDouble(1), d.getDouble(2), d.getDouble(3), d.getString(4)) }
                        .filter { it.dato.isAfter(iDag) },
                )
            }.onSuccess { if (varsler.putIfAbsent(navn, it) == null) nye = true }
        }
        return nye
    }

    @Synchronized
    fun lagreVarsler(context: Context) {
        val o = org.json.JSONObject()
        varsler.forEach { (navn, v) ->
            o.put(navn, org.json.JSONObject()
                .put("hentet", v.hentet)
                .put("utloper", v.utloper)
                .put("timer", org.json.JSONArray(v.timer.map { org.json.JSONArray(listOf(it.tid, it.time, it.temp, it.vind, it.nedbor, it.symbol)) }))
                .put("dager", org.json.JSONArray(v.dager.map { org.json.JSONArray(listOf(it.dato.toEpochDay(), it.min, it.maks, it.nedbor, it.symbol)) })))
        }
        runCatching {
            val ny = java.io.File(context.filesDir, "varsler.json.ny")
            ny.writeText(o.toString())
            ny.renameTo(fil(context))
        }
    }

    fun steder(context: Context): List<Sted> {
        val lagret = context.getSharedPreferences("vaer", Context.MODE_PRIVATE).getString("steder", null) ?: "Oslo|59.9139|10.7522\nBergen|60.3913|5.3221"
        return lagret.lines().mapNotNull { linje ->
            val d = linje.split("|")
            if (d.size == 3) Sted(d[0], d[1].toDouble(), d[2].toDouble()) else null
        }
    }

    fun lagre(context: Context, liste: List<Sted>) {
        context.getSharedPreferences("vaer", Context.MODE_PRIVATE).edit()
            .putString("steder", liste.joinToString("\n") { "${it.navn}|${it.lat}|${it.lon}" }).apply()
    }

    fun grader(t: Double) = "${t.roundToInt()}°"

    fun regn(v: Varsel): String? = v.timer.drop(1).take(12).firstOrNull { it.nedbor > 0 }?.let { "Regn fra kl. %02d".format(it.time) }

    private fun bredde(k: Context) = WaddleUi.dp(k, WaddleTokens.SPACE_12 + WaddleTokens.SPACE_8)

    private fun regnTekst(k: Context, mm: Double) = WaddleUi.text(k, "Regn %.1f mm".format(mm), WaddleTokens.TEXT_SM, bold = true).apply { setTextColor(WaddleUi.palette(k).accent) }

    fun grupper(timer: List<Time>): List<List<Time>> {
        val ut = mutableListOf<MutableList<Time>>()
        for (t in timer) {
            val siste = ut.lastOrNull()
            if (siste != null && t.time != 0 && siste.size < 6 && Met.ord(siste[0].symbol) == Met.ord(t.symbol) && (siste[0].nedbor > 0) == (t.nedbor > 0)) siste += t else ut += mutableListOf(t)
        }
        return ut
    }

    fun timeRad(k: Context, g: List<Time>, etikett: String?): LinearLayout {
        val ui = WaddleUi
        val forste = g.first()
        val tid = etikett ?: if (g.size == 1) "%02d".format(forste.time) else "%02d–%02d".format(forste.time, (g.last().time + 1) % 24)
        val min = g.minOf { it.temp }
        val maks = g.maxOf { it.temp }
        val nedbor = g.sumOf { it.nedbor }
        return ui.row(k, WaddleTokens.SPACE_3).apply {
            addView(ui.text(k, tid, muted = true), LinearLayout.LayoutParams(bredde(k), LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(ui.icon(k, Met.ikon(forste.symbol)))
            addView(ui.column(k, 0).apply {
                addView(ui.text(k, Met.ord(forste.symbol)))
                if (nedbor > 0) addView(regnTekst(k, nedbor))
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(ui.text(k, if (min.roundToInt() == maks.roundToInt()) grader(min) else "${min.roundToInt()}–${grader(maks)}", bold = true))
        }
    }

    fun dagRad(k: Context, d: Dag): LinearLayout {
        val ui = WaddleUi
        val navn = d.dato.format(java.time.format.DateTimeFormatter.ofPattern("EEE d.", java.util.Locale("nb", "NO")))
        return ui.row(k, WaddleTokens.SPACE_3).apply {
            addView(ui.text(k, navn, muted = true), LinearLayout.LayoutParams(bredde(k), LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(ui.icon(k, Met.ikon(d.symbol)))
            addView(ui.column(k, 0).apply {
                addView(ui.text(k, Met.ord(d.symbol)))
                if (d.nedbor >= 0.5) addView(regnTekst(k, d.nedbor))
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(ui.text(k, "${d.min.roundToInt()}–${grader(d.maks)}", bold = true))
        }
    }
}
