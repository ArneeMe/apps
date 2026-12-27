package me.arnee.avganger

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.OffsetDateTime
import org.json.JSONObject

class Stopp(val id: String, val navn: String)

class Avgang(
    val linje: String,
    val mot: String,
    val avreise: Long,
    val sanntid: Boolean,
    val planlagt: Long = avreise,
    val innstilt: Boolean = false,
    val plattform: String = "",
    val tog: Boolean = false,
    val avvik: List<String> = emptyList(),
) {
    val minutter get() = (avreise - System.currentTimeMillis()) / 60_000
    val forsinket get() = if (sanntid) ((avreise - planlagt) / 60_000).toInt() else 0
}

object Entur {
    private const val KLIENT = "arneeme-avganger"

    private fun hent(url: String, kropp: String? = null): JSONObject {
        val tilkobling = URL(url).openConnection() as HttpURLConnection
        tilkobling.setRequestProperty("ET-Client-Name", KLIENT)
        tilkobling.connectTimeout = 10_000
        tilkobling.readTimeout = 10_000
        if (kropp != null) {
            tilkobling.requestMethod = "POST"
            tilkobling.doOutput = true
            tilkobling.setRequestProperty("Content-Type", "application/json")
            tilkobling.outputStream.use { it.write(kropp.toByteArray()) }
        }
        return tilkobling.inputStream.bufferedReader().use { JSONObject(it.readText()) }
    }

    fun sok(tekst: String): List<Stopp> {
        val svar = hent("https://api.entur.io/geocoder/v1/autocomplete?layers=venue&size=8&text=" + URLEncoder.encode(tekst, "UTF-8"))
        val treff = svar.getJSONArray("features")
        return (0 until treff.length()).map {
            val p = treff.getJSONObject(it).getJSONObject("properties")
            Stopp(p.getString("id"), p.optString("label", p.getString("name")))
        }
    }

    private const val FELT = "expectedDepartureTime aimedDepartureTime realtime cancellation quay { publicCode } destinationDisplay { frontText } serviceJourney { line { publicCode transportMode } } situations { summary { language value } }"

    fun avganger(id: String): List<Avgang> {
        val sporring = """{ stopPlace(id: "$id") { neste: estimatedCalls(numberOfDepartures: 10, includeCancelledTrips: true) { $FELT } linjer: estimatedCalls(numberOfDepartures: 100, numberOfDeparturesPerLineAndDestinationDisplay: 3, timeRange: 7200) { $FELT } } }"""
        val svar = hent("https://api.entur.io/journey-planner/v3/graphql", JSONObject().put("query", sporring).toString())
        return les(svar.getJSONObject("data").getJSONObject("stopPlace"))
    }

    fun les(stopp: JSONObject): List<Avgang> = listOf("neste", "linjer").flatMap { del ->
        val kall = stopp.getJSONArray(del)
        (0 until kall.length()).map { avgang(kall.getJSONObject(it)) }
    }.distinctBy { listOf(it.linje, it.mot, it.planlagt, it.plattform) }.sortedBy { it.avreise }

    private fun tid(k: JSONObject, felt: String) = OffsetDateTime.parse(k.getString(felt)).toInstant().toEpochMilli()

    private fun tekst(j: JSONObject?, felt: String) = if (j == null || j.isNull(felt)) "" else j.optString(felt)

    private fun avgang(k: JSONObject): Avgang {
        val linje = k.getJSONObject("serviceJourney").getJSONObject("line")
        val avvik = k.optJSONArray("situations")
        return Avgang(
            tekst(linje, "publicCode"),
            tekst(k.optJSONObject("destinationDisplay"), "frontText"),
            tid(k, "expectedDepartureTime"),
            k.optBoolean("realtime", false),
            tid(k, "aimedDepartureTime"),
            k.optBoolean("cancellation", false),
            tekst(k.optJSONObject("quay"), "publicCode"),
            tekst(linje, "transportMode") == "rail",
            (0 until (avvik?.length() ?: 0)).mapNotNull { i ->
                val alle = avvik!!.getJSONObject(i).getJSONArray("summary").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
                (alle.firstOrNull { it.optString("language") in setOf("no", "nb", "nn") } ?: alle.firstOrNull())?.let { tekst(it, "value") }?.ifEmpty { null }
            },
        )
    }

    fun linjer(avganger: List<Avgang>): List<List<Avgang>> = avganger.filter { !it.innstilt }.groupBy { it.linje to it.mot }.values.map { it.take(3) }

    private fun posisjon(id: String): Pair<Double, Double> {
        val svar = hent("https://api.entur.io/journey-planner/v3/graphql", JSONObject().put("query", """{ stopPlace(id: "$id") { latitude longitude } }""").toString())
        val s = svar.getJSONObject("data").getJSONObject("stopPlace")
        return s.getDouble("latitude") to s.getDouble("longitude")
    }

    fun bysykler(id: String): List<Stasjon> {
        val (lat, lon) = posisjon(id)
        val svar = hent("https://api.entur.io/mobility/v2/graphql", JSONObject().put("query", Bysykkel.sporring(lat, lon)).toString())
        return Bysykkel.les(svar.getJSONObject("data"), lat, lon)
    }
}
