package me.arnee.hjem

import android.content.Context
import kotlin.math.abs
import kotlin.math.min
import org.json.JSONArray
import org.json.JSONObject

class Lager(k: Context) {
    private val p = k.applicationContext.getSharedPreferences("hjem", Context.MODE_PRIVATE)

    private fun liste(n: String): List<String>? = p.getString(n, null)?.let { t -> JSONArray(t).let { a -> List(a.length()) { a.getString(it) } } }
    private fun sett(n: String, l: List<String>) = p.edit().putString(n, JSONArray(l).toString()).apply()

    var hjem: List<String>?
        get() = liste("hjem")
        set(v) = sett("hjem", v.orEmpty())
    var skjult: List<String>
        get() = liste("skjult").orEmpty()
        set(v) = sett("skjult", v)
    var widgeter: List<Int>
        get() = liste("widgeter").orEmpty().map { it.toInt() }
        set(v) = sett("widgeter", v.map { it.toString() })
    var avganger: Boolean
        get() = p.getBoolean("avganger", true)
        set(v) = p.edit().putBoolean("avganger", v).apply()
    var vaerkort: Boolean
        get() = p.getBoolean("vaerkort", true)
        set(v) = p.edit().putBoolean("vaerkort", v).apply()
    var flakY: Int
        get() = p.getInt("flakY", 0)
        set(v) = p.edit().putInt("flakY", v).apply()
    var lydkort: Boolean
        get() = p.getBoolean("lydkort", true)
        set(v) = p.edit().putBoolean("lydkort", v).apply()
    var ring: List<String>
        get() = liste("ring").orEmpty()
        set(v) = sett("ring", v.distinct().take(RINGPLASS))
    var hele: List<String>
        get() = liste("hele").orEmpty()
        set(v) = sett("hele", v)
    var egneFarger: List<String>
        get() = liste("egneFarger").orEmpty()
        set(v) = sett("egneFarger", v)
    var snor: List<String>
        get() = liste("snor").orEmpty()
        set(v) = sett("snor", v)
    var nede: List<String>
        get() = liste("nede").orEmpty()
        set(v) = sett("nede", v)
    var hilst: Boolean
        get() = p.getBoolean("hilst", false)
        set(v) = p.edit().putBoolean("hilst", v).apply()
    var sted: Sted
        get() = p.getString("sted", null)?.split("|")?.takeIf { it.size == 3 }?.let { Sted(it[0], it[1].toDouble(), it[2].toDouble()) } ?: Met.OSLO
        set(v) = p.edit().putString("sted", "${v.navn.replace("|", " ")}|${v.lat}|${v.lon}").apply()
    var vaerHentet: Long
        get() = p.getLong("vaerHentet", 0)
        set(v) = p.edit().putLong("vaerHentet", v).apply()
    var hoyWidget: Boolean
        get() = p.getBoolean("hoyWidget", false)
        set(v) = p.edit().putBoolean("hoyWidget", v).apply()

    val bruk = Bruk.fra(p.getString("bruk", null))

    fun apnet(nokkel: String, time: Int) {
        bruk.apnet(nokkel, time)
        p.edit().putString("bruk", bruk.til()).apply()
    }

    fun krasj() {
        val na = System.currentTimeMillis()
        val ny = liste("krasj").orEmpty().map { it.toLong() }.filter { na - it < 60_000 } + na
        p.edit().putString("krasj", JSONArray(ny.map { it.toString() }).toString()).commit()
    }

    fun ustabil() = liste("krasj").orEmpty().count { System.currentTimeMillis() - it.toLong() < 60_000 } >= 2

    fun glemKrasj() = p.edit().remove("krasj").apply()

    companion object {
        const val RINGPLASS = 8
    }
}

object Rekke {
    fun ordne(lagret: List<String>, finnes: List<String>) = lagret.filter { it in finnes } + finnes.filter { it !in lagret }

    fun flett(lagret: List<String>, vist: List<String>): List<String> {
        val ny = vist.iterator()
        return lagret.mapNotNull { if (it !in vist) it else if (ny.hasNext()) ny.next() else null } + ny.asSequence()
    }
}

class Bruk(private val teller: MutableMap<String, DoubleArray> = HashMap()) {
    fun apnet(nokkel: String, time: Int) {
        teller.values.forEach { t -> for (i in t.indices) t[i] *= 0.995 }
        teller.getOrPut(nokkel) { DoubleArray(24) }[time] += 1.0
    }

    fun mest(antall: Int) = teller.entries.sortedByDescending { it.value.sum() }.take(antall).map { it.key }

    fun trolig(time: Int, antall: Int) = teller.entries.sortedByDescending { (_, t) ->
        t.indices.sumOf { h -> val av = min(abs(h - time), 24 - abs(h - time)); t[h] * if (av <= 1) 1.0 else if (av == 2) 0.5 else 0.1 }
    }.take(antall).map { it.key }

    fun til() = JSONObject().apply { teller.forEach { (n, t) -> put(n, JSONArray(t.map { Math.round(it * 1000) / 1000.0 })) } }.toString()

    companion object {
        fun fra(t: String?) = Bruk(runCatching {
            val j = JSONObject(t!!)
            j.keys().asSequence().associateWith { n -> j.getJSONArray(n).let { a -> DoubleArray(24) { a.getDouble(it) } } }.toMutableMap()
        }.getOrDefault(HashMap()))
    }
}
