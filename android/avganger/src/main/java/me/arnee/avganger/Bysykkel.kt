package me.arnee.avganger

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import org.json.JSONObject

class Stasjon(val navn: String, val lat: Double, val lon: Double, val meter: Int?, val sykler: Int, val elsykler: Int, val plasser: Int?)

object Bysykkel {
    const val RADIUS = 600
    private const val FELT = "id system { id name { translation { language value } } } name { translation { language value } } lat lon isVirtualStation isInstalled isRenting isReturning numDocksAvailable vehicleTypesAvailable { count vehicleType { formFactor propulsionType } }"
    private val SYSTEMER = listOf("oslobysykkel", "bergenbysykkel", "trondheimbysykkel", "kolumbusbysykkel")
    private val FORMER = setOf("BICYCLE", "CARGO_BICYCLE")

    fun sporring(lat: Double, lon: Double) =
        """{ stations(lat: $lat, lon: $lon, range: $RADIUS) { $FELT } }"""

    fun sporring(ider: List<String>) = """{ stations(ids: [${ider.joinToString(", ") { "\"$it\"" }}]) { $FELT } }"""

    fun sporringAlle() = """{ stations(lat: 62.5, lon: 9.5, range: 1500000, systems: [${SYSTEMER.joinToString(", ") { "\"$it\"" }}]) { id system { name { translation { language value } } } name { translation { language value } } } }"""

    fun lesValgte(data: JSONObject): Map<String, Stasjon> = stasjoner(data).mapNotNull { s -> stasjon(s, null)?.let { s.getString("id") to it } }.toMap()

    fun lesAlle(data: JSONObject): List<Stopp> = stasjoner(data).map { Stopp(Stopp.SYKKEL + it.getString("id"), "${navn(it)}, ${navn(it.getJSONObject("system"))}") }

    fun treff(alle: List<Stopp>, tekst: String): List<Stopp> {
        val ord = tekst.lowercase().split(" ").filter { it.isNotEmpty() }
        return alle.filter { s -> ord.all { it in s.navn.lowercase() } }.sortedWith(compareBy({ !it.navn.startsWith(tekst, true) }, { it.navn.lowercase() })).take(8)
    }

    private fun stasjoner(data: JSONObject): List<JSONObject> = data.optJSONArray("stations")?.let { l -> (0 until l.length()).mapNotNull { l.optJSONObject(it) } }.orEmpty()

    fun les(data: JSONObject, lat: Double, lon: Double): List<Stasjon> {
        val alle = stasjoner(data).mapNotNull { stasjon(it, lat to lon) }.sortedBy { it.meter }
        val naermest = alle.take(3)
        val ledig = alle.firstOrNull { it.sykler > 0 }
        return if (ledig == null || ledig in naermest) naermest else naermest.take(2) + ledig
    }

    private fun stasjon(s: JSONObject, fra: Pair<Double, Double>?): Stasjon? {
        if (s.optBoolean("isVirtualStation") || !s.optBoolean("isInstalled", true)) return null
        val typer = s.optJSONArray("vehicleTypesAvailable") ?: return null
        val sykler = (0 until typer.length()).map { typer.getJSONObject(it) }.filter { it.getJSONObject("vehicleType").getString("formFactor") in FORMER }
        if (sykler.isEmpty()) return null
        val leier = s.optBoolean("isRenting", true)
        fun antall(l: List<JSONObject>) = if (leier) l.sumOf { it.getInt("count") } else 0
        val sLat = s.getDouble("lat")
        val sLon = s.getDouble("lon")
        return Stasjon(
            navn(s), sLat, sLon, fra?.let { avstand(it.first, it.second, sLat, sLon) },
            antall(sykler), antall(sykler.filter { it.getJSONObject("vehicleType").optString("propulsionType").startsWith("ELECTRIC") }),
            when {
                !s.optBoolean("isReturning", true) -> 0
                s.isNull("numDocksAvailable") -> null
                else -> s.getInt("numDocksAvailable")
            },
        )
    }

    private fun navn(s: JSONObject): String {
        val t = s.getJSONObject("name").getJSONArray("translation")
        val alle = (0 until t.length()).map { t.getJSONObject(it) }
        return (alle.firstOrNull { it.optString("language") in setOf("nb", "no", "nn") } ?: alle.firstOrNull())?.optString("value").orEmpty()
    }

    fun avstand(lat: Double, lon: Double, lat2: Double, lon2: Double): Int {
        val grad = 6_371_000 * PI / 180
        return hypot((lat2 - lat) * grad, (lon2 - lon) * grad * cos((lat + lat2) / 2 * PI / 180)).roundToInt()
    }

    fun ruter(sykler: Int, plasser: Int, maks: Int = 24): Pair<Int, Int> {
        val alle = sykler + plasser
        if (alle <= maks) return sykler to plasser
        val fulle = (sykler * maks / alle.toDouble()).roundToInt().coerceIn(if (sykler > 0) 1 else 0, if (plasser > 0) maks - 1 else maks)
        return fulle to maks - fulle
    }
}
