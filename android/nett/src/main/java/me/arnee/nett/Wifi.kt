package me.arnee.nett

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

class Wifi(val navn: String, val bssid: String, val dbm: Int, val frekvens: Int, val senter: Int, val bredde: Int, val sikkerhet: String) {
    val band get() = Kanaler.band(frekvens)
    val kanal get() = Kanaler.kanal(frekvens)
    val fra get() = senter - bredde / 2
    val til get() = senter + bredde / 2
}

enum class Band(val navn: String, val fra: Int, val til: Int) {
    TO("2,4 GHz", 2400, 2484),
    FEM("5 GHz", 5170, 5835),
    SEKS("6 GHz", 5945, 6425),
}

class Plass(val navn: String, val fra: Int, val til: Int)

object Kanaler {
    fun band(mhz: Int) = when {
        mhz < 3000 -> Band.TO
        mhz < 5925 -> Band.FEM
        else -> Band.SEKS
    }

    fun kanal(mhz: Int) = when {
        mhz == 2484 -> 14
        mhz < 3000 -> (mhz - 2407) / 5
        mhz < 5925 -> (mhz - 5000) / 5
        mhz == 5935 -> 2
        else -> (mhz - 5950) / 5
    }

    fun mhz(band: Band, kanal: Int) = when (band) {
        Band.TO -> if (kanal == 14) 2484 else 2407 + kanal * 5
        Band.FEM -> 5000 + kanal * 5
        Band.SEKS -> 5950 + kanal * 5
    }

    fun merker(band: Band) = when (band) {
        Band.TO -> listOf(1, 6, 11)
        Band.FEM -> listOf(36, 52, 100, 116, 132, 157)
        Band.SEKS -> listOf(1, 17, 33, 49, 65, 81, 93)
    }

    fun plasser(band: Band): List<Plass> = when (band) {
        Band.TO -> listOf(1, 6, 11).map { Plass("kanal $it", mhz(band, it) - 10, mhz(band, it) + 10) }
        Band.FEM -> listOf(36, 52, 100, 116).map { Plass("kanal $it til ${it + 12}", mhz(band, it) - 10, mhz(band, it) + 70) }
        Band.SEKS -> (1..81 step 16).map { Plass("kanal $it til ${it + 12}", mhz(band, it) - 10, mhz(band, it) + 70) }
    }

    fun stoy(plass: Plass, andre: List<Wifi>): Double {
        val sum = andre.sumOf { w ->
            val felles = min(plass.til, w.til) - max(plass.fra, w.fra)
            if (felles <= 0) 0.0 else 10.0.pow(w.dbm / 10.0) * felles / w.bredde
        }
        return if (sum <= 0.0) -120.0 else 10 * log10(sum)
    }

    fun roligst(band: Band, alle: List<Wifi>, mitt: String?): Plass {
        val andre = alle.filter { it.band == band && (mitt.isNullOrEmpty() || it.navn != mitt) }
        return plasser(band).minBy { stoy(it, andre) }
    }

    fun rad(band: Band, alle: List<Wifi>, mitt: String?, kobletTil: String?): String {
        val best = roligst(band, alle, mitt)
        val andre = alle.filter { it.band == band && (mitt.isNullOrEmpty() || it.navn != mitt) }
        val eget = alle.firstOrNull { it.bssid.equals(kobletTil, true) && it.band == band }
        val min = eget?.let { e -> plasser(band).filter { e.frekvens in it.fra..it.til }.minByOrNull { kotlin.math.abs((it.fra + it.til) / 2 - e.senter) } }
        return when {
            eget == null -> "Roligst her: ${best.navn}."
            min != null && stoy(min, andre) <= stoy(best, andre) + 3 -> "Ruteren din står alt på en rolig kanal."
            else -> "Roligst her: ${best.navn}. Ruteren din står på ${eget.kanal}. Du bytter kanal i innstillingene til ruteren."
        }
    }

    fun styrke(dbm: Int) = when {
        dbm >= -55 -> "svært bra"
        dbm >= -67 -> "bra"
        dbm >= -75 -> "svakt"
        else -> "dårlig"
    }

    fun ruter(dbm: Int) = ((dbm + 95) / 55.0 * 10).roundToInt().coerceIn(1, 10)

    fun sikkerhet(evner: String) = when {
        "SAE" in evner && "PSK" in evner -> "WPA2 og WPA3"
        "SAE" in evner -> "WPA3"
        "EAP" in evner -> "bedrift"
        "WPA2" in evner || "RSN" in evner -> "WPA2"
        "WPA" in evner -> "WPA, gammel"
        "WEP" in evner -> "WEP, usikker"
        "OWE" in evner -> "åpent, kryptert"
        else -> "åpent"
    }
}
