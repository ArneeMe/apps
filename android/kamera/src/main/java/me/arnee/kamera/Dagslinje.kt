package me.arnee.kamera

import java.time.Duration
import java.time.LocalDate

class Treff(val klipp: Klipp, val inni: Int)

object Dagslinje {
    const val DOGN = 86400

    fun sekund(dag: LocalDate, k: Klipp) = Duration.between(dag.atStartOfDay(), k.fra).seconds.toInt()

    fun lengde(k: Klipp) = Duration.between(k.fra, k.til).seconds.toInt().coerceAtLeast(1)

    fun finn(dag: LocalDate, klipp: List<Klipp>, sekund: Int): Treff? {
        val sortert = klipp.sortedBy { it.fra }
        sortert.lastOrNull { sekund - sekund(dag, it) in 0 until lengde(it) }?.let { return Treff(it, sekund - sekund(dag, it)) }
        return (sortert.firstOrNull { sekund(dag, it) > sekund } ?: sortert.lastOrNull())?.let { Treff(it, 0) }
    }

    fun nabo(klipp: List<Klipp>, k: Klipp?, steg: Int): Klipp? {
        val sortert = klipp.sortedBy { it.fra }
        val i = sortert.indexOf(k)
        return if (i < 0) null else sortert.getOrNull(i + steg)
    }

    fun tid(ms: Int): String {
        val s = ms / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }
}
