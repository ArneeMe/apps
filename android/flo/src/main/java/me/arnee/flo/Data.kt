package me.arnee.flo

import android.content.Context
import android.util.Xml
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser

class Sted(val sok: String, val tidevann: Boolean, var navn: String = sok, var lat: Double = Double.NaN, var lon: Double = Double.NaN)

class Time(val tid: ZonedDateTime, val temp: Double, val vind: Double, val nedbor: Double, val symbol: String)

class Vann(val tid: ZonedDateTime, val cm: Double, val flo: Boolean)

class Sol(val opp: ZonedDateTime?, val ned: ZonedDateTime?, val oppe: Boolean)

class Oversikt(val sted: Sted, val timer: List<Time>, val vann: List<Vann>, val sol: Sol, val solIMorgen: Sol)

object Data {
    private const val AGENT = "arneeme-flo/1.0 https://github.com/ArneeMe/apps"
    private val sone = ZoneId.systemDefault()
    val steder = listOf(Sted("Rykkinn", false), Sted("Haraldseidvågen", true))
    private val siste = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Oversikt>>()

    private fun hent(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", AGENT)
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        return c.inputStream.bufferedReader().use { it.readText() }
    }

    private fun finn(k: Context, s: Sted) {
        val p = k.getSharedPreferences("steder", Context.MODE_PRIVATE)
        if (p.contains(s.sok + ".lat")) {
            s.navn = p.getString(s.sok + ".navn", s.sok) ?: s.sok
            s.lat = p.getFloat(s.sok + ".lat", 0f).toDouble()
            s.lon = p.getFloat(s.sok + ".lon", 0f).toDouble()
            return
        }
        val svar = JSONObject(hent("https://ws.geonorge.no/stedsnavn/v1/navn?utkoordsys=4258&treffPerSide=5&sok=" + URLEncoder.encode(s.sok, "UTF-8")))
        val n = svar.getJSONArray("navn").optJSONObject(0) ?: throw IllegalStateException("Fant ikke ${s.sok}.")
        val punkt = n.getJSONObject("representasjonspunkt")
        s.navn = n.optJSONArray("stedsnavn")?.optJSONObject(0)?.optString("skrivemåte")?.takeIf { it.isNotEmpty() } ?: s.sok
        s.lat = punkt.getDouble("nord")
        s.lon = punkt.getDouble("øst")
        p.edit().putString(s.sok + ".navn", s.navn).putFloat(s.sok + ".lat", s.lat.toFloat()).putFloat(s.sok + ".lon", s.lon.toFloat()).apply()
    }

    fun oversikt(k: Context, s: Sted, tving: Boolean = false): Oversikt = synchronized(s) {
        siste[s.sok]?.let { (utloper, o) -> if (!tving && utloper > System.currentTimeMillis()) return o }
        finn(k, s)
        val idag = LocalDate.now(sone)
        val vann = if (s.tidevann) java.util.concurrent.FutureTask { tidevann(s) }.also { Thread(it).start() } else null
        val timer = vaer(s)
        val tide = try {
            vann?.get() ?: emptyList()
        } catch (e: java.util.concurrent.ExecutionException) {
            throw e.cause ?: e
        }
        val o = Oversikt(s, timer, tide, sol(idag, s.lat, s.lon), sol(idag.plusDays(1), s.lat, s.lon))
        siste[s.sok] = System.currentTimeMillis() + 20 * 60_000 to o
        lagre(k)
        o
    }

    private fun fil(k: Context) = java.io.File(k.filesDir, "oversikt.json")

    @Synchronized
    private fun lagre(k: Context) {
        val ut = runCatching { JSONObject(fil(k).readText()) }.getOrDefault(JSONObject())
        siste.values.forEach { (_, o) ->
            ut.put(o.sted.sok, JSONObject()
                .put("navn", o.sted.navn)
                .put("lat", o.sted.lat)
                .put("lon", o.sted.lon)
                .put("timer", org.json.JSONArray(o.timer.map { org.json.JSONArray(listOf(it.tid.toInstant().toEpochMilli(), it.temp, it.vind, it.nedbor, it.symbol)) }))
                .put("vann", org.json.JSONArray(o.vann.map { org.json.JSONArray(listOf(it.tid.toInstant().toEpochMilli(), it.cm, it.flo)) })))
        }
        runCatching {
            val ny = java.io.File(k.filesDir, "oversikt.json.ny")
            ny.writeText(ut.toString())
            ny.renameTo(fil(k))
        }
    }

    fun lagret(k: Context): Map<String, Oversikt> {
        val inn = runCatching { JSONObject(fil(k).readText()) }.getOrNull() ?: return emptyMap()
        val na = System.currentTimeMillis()
        val idag = LocalDate.now(sone)
        fun tid(ms: Long) = Instant.ofEpochMilli(ms).atZone(sone)
        return steder.mapNotNull { s ->
            runCatching {
                val o = inn.getJSONObject(s.sok)
                synchronized(s) {
                    if (s.lat.isNaN()) {
                        s.navn = o.getString("navn")
                        s.lat = o.getDouble("lat")
                        s.lon = o.getDouble("lon")
                    }
                }
                val timer = o.getJSONArray("timer")
                val vann = o.getJSONArray("vann")
                s.sok to Oversikt(
                    s,
                    (0 until timer.length()).map { timer.getJSONArray(it) }
                        .filter { it.getLong(0) + 3_600_000 > na }
                        .map { t -> Time(tid(t.getLong(0)), t.getDouble(1), t.getDouble(2), t.getDouble(3), t.getString(4)) },
                    (0 until vann.length()).map { vann.getJSONArray(it) }.map { v -> Vann(tid(v.getLong(0)), v.getDouble(1), v.getBoolean(2)) },
                    sol(idag, s.lat, s.lon),
                    sol(idag.plusDays(1), s.lat, s.lon),
                )
            }.getOrNull()
        }.toMap()
    }

    private fun naa(s: Sted): Time? = runCatching {
        val t = JSONObject(hent("https://api.met.no/weatherapi/nowcast/2.0/complete?lat=%.4f&lon=%.4f".format(Locale.ROOT, s.lat, s.lon)))
            .getJSONObject("properties").getJSONArray("timeseries").getJSONObject(0)
        val data = t.getJSONObject("data")
        val d = data.getJSONObject("instant").getJSONObject("details")
        Time(
            OffsetDateTime.parse(t.getString("time")).atZoneSameInstant(sone),
            d.getDouble("air_temperature"),
            d.optDouble("wind_speed", 0.0),
            d.optDouble("precipitation_rate", 0.0),
            data.optJSONObject("next_1_hours")?.optJSONObject("summary")?.optString("symbol_code").orEmpty(),
        )
    }.getOrNull()

    private fun vaer(s: Sted): List<Time> {
        val na = java.util.concurrent.FutureTask { naa(s) }.also { Thread(it).start() }
        val timer = varsel(s)
        val forst = na.get() ?: return timer
        val forste = timer.firstOrNull() ?: return timer
        return listOf(Time(forst.tid, forst.temp, forst.vind, forste.nedbor, forst.symbol.ifEmpty { forste.symbol })) + timer.drop(1)
    }

    private fun varsel(s: Sted): List<Time> {
        val svar = JSONObject(hent("https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=%.4f&lon=%.4f".format(Locale.ROOT, s.lat, s.lon)))
        val serie = svar.getJSONObject("properties").getJSONArray("timeseries")
        return (0 until minOf(serie.length(), 30)).mapNotNull {
            val t = serie.getJSONObject(it)
            val data = t.getJSONObject("data")
            val na = data.getJSONObject("instant").getJSONObject("details")
            val neste = data.optJSONObject("next_1_hours") ?: return@mapNotNull null
            Time(
                OffsetDateTime.parse(t.getString("time")).atZoneSameInstant(sone),
                na.getDouble("air_temperature"),
                na.optDouble("wind_speed", 0.0),
                neste.optJSONObject("details")?.optDouble("precipitation_amount", 0.0) ?: 0.0,
                neste.getJSONObject("summary").getString("symbol_code"),
            )
        }
    }

    private fun tidevann(s: Sted): List<Vann> {
        val fra = ZonedDateTime.now(sone).minusHours(13)
        val format = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")
        val url = "https://vannstand.kartverket.no/tideapi.php?tide_request=locationdata&datatype=tab&refcode=cd&lang=nb&dst=1&tzone=1" +
            "&lat=%.5f&lon=%.5f".format(Locale.ROOT, s.lat, s.lon) + "&fromtime=" + fra.format(format) + "&totime=" + fra.plusDays(3).format(format)
        val x = Xml.newPullParser()
        x.setInput(hent(url).reader())
        val ut = ArrayList<Vann>()
        while (x.next() != XmlPullParser.END_DOCUMENT) {
            if (x.eventType != XmlPullParser.START_TAG || x.name != "waterlevel") continue
            val tid = x.getAttributeValue(null, "time") ?: continue
            val cm = x.getAttributeValue(null, "value")?.toDoubleOrNull() ?: continue
            ut.add(Vann(OffsetDateTime.parse(tid).atZoneSameInstant(sone), cm, x.getAttributeValue(null, "flag") == "high"))
        }
        if (ut.isEmpty()) throw IllegalStateException("Fikk ikke tidevann.")
        return ut
    }

    fun naa(vann: List<Vann>): Pair<Double, Boolean>? {
        val na = System.currentTimeMillis()
        val i = vann.indexOfFirst { it.tid.toInstant().toEpochMilli() > na }
        if (i < 1) return null
        val a = vann[i - 1]
        val b = vann[i]
        val t0 = a.tid.toInstant().toEpochMilli()
        val t1 = b.tid.toInstant().toEpochMilli()
        val andel = (na - t0).toDouble() / (t1 - t0)
        return a.cm + (b.cm - a.cm) * (1 - cos(PI * andel)) / 2 to b.flo
    }

    fun sol(dato: LocalDate, lat: Double, lon: Double): Sol {
        val rad = PI / 180
        val n = dato.toEpochDay() + 2440587.5 + 0.5 - 2451545.0 + 0.0008
        val j = n - lon / 360
        val m = (357.5291 + 0.98560028 * j).mod(360.0)
        val c = 1.9148 * sin(m * rad) + 0.02 * sin(2 * m * rad) + 0.0003 * sin(3 * m * rad)
        val l = (m + c + 180 + 102.9372).mod(360.0)
        val transitt = 2451545.0 + j + 0.0053 * sin(m * rad) - 0.0069 * sin(2 * l * rad)
        val d = asin(sin(l * rad) * sin(23.4397 * rad))
        val cosw = (sin(-0.833 * rad) - sin(lat * rad) * sin(d)) / (cos(lat * rad) * cos(d))
        if (cosw > 1) return Sol(null, null, false)
        if (cosw < -1) return Sol(null, null, true)
        val w = acos(cosw) / rad
        fun tid(jd: Double) = Instant.ofEpochMilli(((jd - 2440587.5) * 86_400_000).toLong()).atZone(sone)
        return Sol(tid(transitt - w / 360), tid(transitt + w / 360), true)
    }

    fun ord(symbol: String) = when {
        symbol.contains("thunder") -> "torden"
        symbol.contains("sleet") -> "sludd"
        symbol.contains("snow") -> "snø"
        symbol.contains("heavyrain") -> "kraftig regn"
        symbol.contains("lightrain") -> "lett regn"
        symbol.contains("rain") -> "regn"
        symbol.startsWith("fog") -> "tåke"
        symbol.startsWith("cloudy") -> "skyet"
        symbol.startsWith("partlycloudy") -> "delvis skyet"
        symbol.startsWith("fair") -> "lettskyet"
        symbol.startsWith("clearsky") -> "klart"
        else -> symbol
    }

    fun ikon(symbol: String) = when {
        symbol.contains("snow") || symbol.contains("sleet") -> "snowflake"
        symbol.contains("rain") || symbol.contains("thunder") || symbol.startsWith("cloudy") || symbol.startsWith("fog") -> "cloud"
        symbol.contains("night") -> "cloud-moon"
        symbol.startsWith("partlycloudy") || symbol.startsWith("fair") -> "cloud-sun"
        else -> "sun"
    }

    private val klokke = DateTimeFormatter.ofPattern("HH:mm")

    fun kl(t: ZonedDateTime?) = t?.format(klokke) ?: "–"

    fun grader(t: Double) = "%.0f°".format(Locale.ROOT, t).replace("-0°", "0°")

    fun solTekst(s: Sol) = if (s.opp == null) (if (s.oppe) "Sola er oppe hele døgnet" else "Sola står ikke opp") else "Opp ${kl(s.opp)} · ned ${kl(s.ned)}"

    fun solKort(s: Sol) = if (s.opp == null) solTekst(s) else "sol ${kl(s.opp)}–${kl(s.ned)}"
}
