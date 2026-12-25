package me.arnee.kamera

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import org.json.JSONObject

data class Klipp(val navn: String, val fra: LocalDateTime, val til: LocalDateTime, val storrelse: Long)

object Opptak {

    fun sok(fra: LocalDateTime, til: LocalDateTime, linse: Linse, hoy: Boolean, bareDager: Boolean) = JSONObject().put(
        "Search",
        JSONObject()
            .put("channel", 0)
            .put("onlyStatus", if (bareDager) 1 else 0)
            .put("streamType", if (hoy) "main" else "sub")
            .put("StartTime", tid(fra))
            .put("EndTime", tid(til))
            .apply { if (linse == Linse.TELE) put("iLogicChannel", 1) },
    )

    fun dager(svar: JSONObject, maned: YearMonth): Set<LocalDate> {
        val status = svar.optJSONObject("SearchResult")?.optJSONArray("Status") ?: return emptySet()
        return (0 until status.length()).map { status.getJSONObject(it) }
            .filter { it.optInt("year") == maned.year && it.optInt("mon") == maned.monthValue }
            .flatMap { s ->
                s.optString("table").withIndex()
                    .filter { it.value == '1' && it.index < maned.lengthOfMonth() }
                    .map { maned.atDay(it.index + 1) }
            }.toSet()
    }

    fun klipp(svar: JSONObject): List<Klipp> {
        val filer = svar.optJSONObject("SearchResult")?.optJSONArray("File") ?: return emptyList()
        return (0 until filer.length()).mapNotNull { i ->
            val f = filer.getJSONObject(i)
            val fra = f.optJSONObject("StartTime")?.let(::tid) ?: return@mapNotNull null
            val til = f.optJSONObject("EndTime")?.let(::tid) ?: return@mapNotNull null
            val navn = f.optString("name").ifEmpty { return@mapNotNull null }
            Klipp(navn, fra, til, f.optString("size").toLongOrNull() ?: 0)
        }.sortedByDescending { it.fra }
    }

    private fun tid(t: LocalDateTime) = JSONObject()
        .put("year", t.year).put("mon", t.monthValue).put("day", t.dayOfMonth)
        .put("hour", t.hour).put("min", t.minute).put("sec", t.second)

    private fun tid(o: JSONObject) = runCatching {
        LocalDateTime.of(o.getInt("year"), o.getInt("mon"), o.getInt("day"), o.getInt("hour"), o.getInt("min"), o.getInt("sec"))
    }.getOrNull()
}
