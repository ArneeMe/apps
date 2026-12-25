package me.arnee.kamera

import org.json.JSONArray
import org.json.JSONObject

enum class Innstilling(
    val gruppe: String,
    val navn: String,
    private val objekt: String,
    private val sti: String,
    private val valg: List<Pair<Any, String>>,
    private val helt: Boolean = true,
    private val avSti: String? = null,
) {
    LYSKASTER("Lys", "Lyskaster", "WhiteLed", "state", listOf(0 to "Av", 1 to "På"), false),
    LYS_OM_NATTEN("Lys", "Lyskaster om natten", "WhiteLed", "mode", listOf(0 to "Av", 1 to "Automatisk", 3 to "Tidsplan"), false),
    INFRAROD("Lys", "Infrarødt nattlys", "IrLights", "state", listOf("Off" to "Av", "Auto" to "På"), false),
    STATUSLAMPE("Lys", "Statuslampe", "PowerLed", "state", listOf("Off" to "Av", "On" to "På"), false),
    SNU("Bilde", "Snu opp ned", "Isp", "rotation", listOf(0 to "Av", 1 to "På")),
    SPEIL("Bilde", "Speilvend", "Isp", "mirroring", listOf(0 to "Av", 1 to "På")),
    NATTBILDE("Bilde", "Farger om natten", "Isp", "dayNight", listOf("Auto" to "Automatisk", "Color" to "Farger", "Black&White" to "Svart-hvitt")),
    FLIMMER("Bilde", "Demp flimmer", "Isp", "antiFlicker", listOf("Off" to "Av", "50HZ" to "50 Hz", "60HZ" to "60 Hz", "Outdoor" to "Utendørs", "Other" to "Annet")),
    NAVN("Tekst i bildet", "Kameranavn", "Osd", "osdChannel.pos", PLASSER, avSti = "osdChannel.enable"),
    TID("Tekst i bildet", "Dato og tid", "Osd", "osdTime.pos", PLASSER, avSti = "osdTime.enable"),
    VANNMERKE("Tekst i bildet", "Reolink-merke", "Osd", "watermark", listOf(0 to "Av", 1 to "På")),
    LYD("Lyd", "Ta opp lyd", "Enc", "audio", listOf(0 to "Av", 1 to "På"));

    val les get() = "Get$objekt"
    val sett get() = "Set$objekt"

    class Verdi(val hvilken: Innstilling, val valgt: Any, val valg: List<Pair<Any, String>>) {
        val tekst = valg.firstOrNull { it.first == valgt }?.second ?: valgt.toString()
        val bryter = valg.map { it.second } == listOf("Av", "På")
        val pa = bryter && tekst == "På"

        fun med(ny: Any) = Verdi(hvilken, ny, valg)

        fun neste() = valg[(valg.indexOfFirst { it.first == valgt } + 1) % valg.size].first
    }

    fun verdi(svar: JSONObject): Verdi? {
        val o = svar.optJSONObject("value")?.optJSONObject(objekt) ?: return null
        val naa = finn(o, sti) ?: return null
        val omrade = svar.optJSONObject("range")?.optJSONObject(objekt)?.let { finn(it, sti) } as? JSONArray
        val lovlige = omrade?.let { a -> (0 until a.length()).map { a.get(it) } }
        val alle = if (lovlige == null) valg else lovlige.map { l -> valg.firstOrNull { it.first == l } ?: (l to l.toString()) }
        val av = avSti ?: return Verdi(this, naa, alle)
        val pa = (finn(o, av) as? Int ?: return Verdi(this, naa, alle)) == 1
        return Verdi(this, if (pa) naa else AV, listOf<Pair<Any, String>>(AV to "Av") + alle)
    }

    fun endret(svar: JSONObject, ny: Any): JSONObject {
        val gammel = svar.getJSONObject("value").getJSONObject(objekt)
        val o = if (helt) JSONObject(gammel.toString()) else JSONObject().put("channel", gammel.optInt("channel"))
        if (avSti != null) put(o, avSti, if (ny == AV) 0 else 1)
        if (ny != AV) put(o, sti, ny)
        return JSONObject().put(objekt, o)
    }

    fun husk(svar: JSONObject, param: JSONObject) {
        val o = svar.getJSONObject("value").getJSONObject(objekt)
        val ny = param.getJSONObject(objekt)
        ny.keys().forEach { o.put(it, ny.get(it)) }
    }

    private fun finn(o: JSONObject, sti: String): Any? =
        sti.split(".").fold(o as Any?) { a, d -> (a as? JSONObject)?.opt(d) }

    private fun put(o: JSONObject, sti: String, verdi: Any) {
        val deler = sti.split(".")
        deler.dropLast(1).fold(o) { a, d -> a.getJSONObject(d) }.put(deler.last(), verdi)
    }

    companion object {
        private const val AV = "av"
    }
}

private val PLASSER = listOf<Pair<Any, String>>(
    "Upper Left" to "Oppe til venstre",
    "Top Center" to "Oppe i midten",
    "Upper Right" to "Oppe til høyre",
    "Lower Left" to "Nede til venstre",
    "Bottom Center" to "Nede i midten",
    "Lower Right" to "Nede til høyre",
)
