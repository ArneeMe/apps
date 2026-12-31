package me.arnee.hjem

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.OffsetDateTime
import java.util.Locale
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.json.JSONArray
import org.json.JSONObject

enum class Slag(val ord: String) { KLART("klart"), SKYET("skyet"), REGN("regn"), SNO("snø"), TAAKE("tåke"), STORM("storm") }

data class Vaer(val slag: Slag, val grader: Int, val vind: Int)

data class Punkt(val tid: Long, val vaer: Vaer)

data class Sted(val navn: String, val lat: Double, val lon: Double)

object Met {
    private const val AGENT = "arneeme-hjem/1.0 https://github.com/ArneeMe/apps"
    val OSLO = Sted("Oslo", 59.91, 10.75)
    val UKJENT = Vaer(Slag.KLART, 0, 2)

    private fun hent(url: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", AGENT)
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        return c.inputStream.bufferedReader().use { JSONObject(it.readText()) }
    }

    fun slag(symbol: String, vind: Double) = when {
        "thunder" in symbol || vind >= 17 -> Slag.STORM
        "snow" in symbol -> Slag.SNO
        "rain" in symbol || "sleet" in symbol -> Slag.REGN
        "fog" in symbol -> Slag.TAAKE
        "cloudy" in symbol -> Slag.SKYET
        else -> Slag.KLART
    }

    fun les(svar: JSONObject): List<Punkt> {
        val serie = svar.getJSONObject("properties").getJSONArray("timeseries")
        return (0 until serie.length()).mapNotNull {
            val t = serie.getJSONObject(it)
            val data = t.getJSONObject("data")
            val d = data.getJSONObject("instant").getJSONObject("details")
            val symbol = (data.optJSONObject("next_1_hours") ?: data.optJSONObject("next_6_hours"))?.optJSONObject("summary")?.optString("symbol_code") ?: return@mapNotNull null
            val vind = d.optDouble("wind_speed", 0.0)
            Punkt(OffsetDateTime.parse(t.getString("time")).toInstant().toEpochMilli(), Vaer(slag(symbol, vind), d.getDouble("air_temperature").roundToInt(), vind.roundToInt()))
        }
    }

    fun varsel(s: Sted) = les(hent("https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=%.4f&lon=%.4f".format(Locale.ROOT, s.lat, s.lon)))

    fun ved(p: List<Punkt>, tid: Long) = (p.lastOrNull { it.tid <= tid } ?: p.firstOrNull())?.vaer ?: UKJENT

    fun framover(p: List<Punkt>, tid: Long, steg: Int = 3) = (1..3).map { tid / TIME * TIME + it * steg * TIME }.mapNotNull { t -> p.lastOrNull { it.tid <= t }?.takeIf { p.last().tid >= t }?.let { t to it.vaer } }

    private const val TIME = 3_600_000L

    fun lagre(k: Context, p: List<Punkt>) = File(k.filesDir, "vaer.json").writeText(JSONArray(p.map { JSONArray(listOf(it.tid, it.vaer.slag.name, it.vaer.grader, it.vaer.vind)) }).toString())

    fun lagret(k: Context): List<Punkt> = runCatching {
        val a = JSONArray(File(k.filesDir, "vaer.json").readText())
        List(a.length()) { a.getJSONArray(it) }.map { Punkt(it.getLong(0), Vaer(Slag.valueOf(it.getString(1)), it.getInt(2), it.getInt(3))) }
    }.getOrDefault(emptyList())

    fun sok(tekst: String): List<Sted> {
        val navn = hent("https://ws.geonorge.no/stedsnavn/v1/navn?fuzzy=true&utkoordsys=4258&treffPerSide=8&sok=" + URLEncoder.encode(tekst, "UTF-8")).getJSONArray("navn")
        return (0 until navn.length()).map {
            val n = navn.getJSONObject(it)
            val punkt = n.getJSONObject("representasjonspunkt")
            val kommune = n.optJSONArray("kommuner")?.optJSONObject(0)?.optString("kommunenavn")
            val skrevet = n.optJSONArray("stedsnavn")?.optJSONObject(0)?.optString("skrivemåte") ?: n.optString("skrivemåte", "?")
            Sted(listOfNotNull(skrevet, kommune?.takeIf { k -> k != skrevet }).joinToString(", "), punkt.getDouble("nord"), punkt.getDouble("øst"))
        }
    }
}

object Sol {
    fun hoyde(tid: Long, lat: Double, lon: Double): Double {
        val dag = tid / 86_400_000.0
        val iAaret = (dag - 10_957) % 365.2425
        val dekl = -23.44 * cos(2 * PI * (iAaret + 10) / 365.2425) * PI / 180
        val timer = (dag % 1) * 24 + lon / 15 - 12
        val b = lat * PI / 180
        return asin(sin(b) * sin(dekl) + cos(b) * cos(dekl) * cos(timer * 15 * PI / 180)) * 180 / PI
    }
}

enum class Klaer { LUE, REGN, SOL, NATT, NISSE, FEST, MAI, DYKK, HJELM }

object Garderobe {
    fun velg(maned: Int, dag: Int, time: Double, v: Vaer, sol: Double): Klaer {
        val nyttaar = maned == 12 && dag == 31 || maned == 1 && dag == 1 && time < 2
        return when {
            (time >= 23 || time < 6.5) && !nyttaar -> Klaer.NATT
            maned == 5 && dag == 17 -> Klaer.MAI
            v.slag == Slag.REGN || v.slag == Slag.STORM -> Klaer.REGN
            nyttaar && (time >= 17 || time < 2) -> Klaer.FEST
            maned == 12 && dag in 23..26 -> Klaer.NISSE
            v.slag == Slag.KLART && v.grader >= 5 && sol > 0 -> Klaer.SOL
            v.grader >= 15 -> Klaer.SOL
            else -> Klaer.LUE
        }
    }
}
