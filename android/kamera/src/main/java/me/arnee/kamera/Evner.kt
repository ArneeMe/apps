package me.arnee.kamera

import org.json.JSONObject

data class Evner(
    val dreie: Boolean,
    val vippe: Boolean,
    val zoomKnapp: Boolean,
    val hastighet: Boolean,
    val punkter: Boolean,
    val opptak: Boolean,
    val toLinser: Boolean,
) {
    companion object {
        fun les(evner: JSONObject): Evner {
            val kanal = evner.optJSONArray("abilityChn")?.optJSONObject(0) ?: JSONObject()
            fun ver(navn: String, mangler: Int = 0) = kanal.optJSONObject(navn)?.optInt("ver", mangler) ?: mangler
            val ptz = ver("ptzType")
            val dreie = ptz in listOf(2, 3, 5, 6, 7)
            return Evner(
                dreie = dreie,
                vippe = ptz in listOf(2, 3, 5, 6),
                zoomKnapp = ptz in listOf(1, 2, 5),
                hastighet = ptz in listOf(2, 3) && ver("supportPtzSpeed", 1) > 0,
                punkter = dreie && ver("ptzPreset") > 0,
                opptak = ver("recReplay") > 0 || ver("recDownload") > 0,
                toLinser = ver("supportAutoTrackStream") > 0,
            )
        }
    }
}

enum class Linse(val navn: String) { VID("Vid"), TELE("Tele") }

data class Punkt(val id: Int, val navn: String)

data class Zoom(val min: Int, val maks: Int, val naa: Int)

class Kamera(
    val modell: String,
    val fastvare: String,
    val evner: Evner,
    val rtspPort: Int,
    val rtspPa: Boolean,
    val stier: Map<String, String>,
    val zoom: Zoom?,
) {
    fun linser() = if (evner.toLinser) Linse.entries else listOf(Linse.VID)

    fun kandidater(linse: Linse, hoy: Boolean): List<String> {
        val strom = if (hoy) "main" else "sub"
        val kanal = if (linse == Linse.VID) "01" else "02"
        val vanlige = listOf("Preview_${kanal}_$strom", "h264Preview_${kanal}_$strom", "h265Preview_${kanal}_$strom")
        val oppgitt = listOfNotNull(stier["$kanal$strom"])
        return when {
            linse == Linse.VID -> oppgitt + vanlige
            hoy -> listOf("Preview_01_autotrack") + oppgitt + vanlige
            else -> oppgitt + vanlige + "Preview_01_autotrack"
        }.distinct()
    }
}
