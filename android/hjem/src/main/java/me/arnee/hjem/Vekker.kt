package me.arnee.hjem

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Vekker {
    private const val KVELD = 19
    private const val MORGEN = 10
    private const val LENGST = 16 * 60L
    private val KLOKKE = DateTimeFormatter.ofPattern("HH:mm")

    fun tekst(naa: Long, alarm: Long?, sone: ZoneId): String? {
        val min = ((alarm ?: return null) - naa + 59_999) / 60_000
        val time = Instant.ofEpochMilli(naa).atZone(sone).hour
        if (min !in 1..LENGST || time in MORGEN until KVELD) return null
        val om = listOfNotNull((min / 60).takeIf { it > 0 }?.let { "$it t" }, (min % 60).takeIf { it > 0 }?.let { "$it min" }).joinToString(" ")
        return "${Instant.ofEpochMilli(alarm).atZone(sone).format(KLOKKE)}, om $om"
    }
}
