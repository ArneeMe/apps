package me.arnee.hjem

import kotlin.math.hypot
import kotlin.math.max

typealias Strek = List<Pair<Float, Float>>

object Bokstav {
    private const val N = 40

    private fun s(vararg p: Double): Strek = p.toList().chunked(2).map { it[0].toFloat() to it[1].toFloat() }

    private val FORMER = mapOf(
        "1" to listOf(s(.2, .25, .55, 0.0, .55, 1.0)),
        "A" to listOf(s(0.0, 1.0, .5, 0.0, 1.0, 1.0), s(.2, .62, .8, .62)),
        "B" to listOf(s(0.0, 0.0, 0.0, 1.0), s(0.0, 0.0, .6, .05, .7, .25, .5, .45, 0.0, .48, .6, .52, .8, .75, .6, .97, 0.0, 1.0)),
        "C" to listOf(s(.95, .15, .6, 0.0, .25, .1, .02, .5, .25, .9, .6, 1.0, .95, .85)),
        "D" to listOf(s(0.0, 0.0, 0.0, 1.0), s(0.0, 0.0, .55, .08, .85, .5, .55, .92, 0.0, 1.0)),
        "E" to listOf(s(.8, 0.0, 0.0, 0.0, 0.0, 1.0, .8, 1.0), s(0.0, .5, .65, .5)),
        "F" to listOf(s(.8, 0.0, 0.0, 0.0, 0.0, 1.0), s(0.0, .48, .65, .48)),
        "G" to listOf(s(.95, .15, .6, 0.0, .25, .1, .02, .5, .25, .9, .6, 1.0, .95, .85, .95, .55, .6, .55)),
        "H" to listOf(s(0.0, 0.0, 0.0, 1.0), s(.8, 0.0, .8, 1.0), s(0.0, .5, .8, .5)),
        "I" to listOf(s(0.0, 0.0, 0.0, 1.0)),
        "J" to listOf(s(.7, 0.0, .7, .75, .45, 1.0, .1, .9, 0.0, .7)),
        "K" to listOf(s(0.0, 0.0, 0.0, 1.0), s(.8, 0.0, 0.0, .55, .8, 1.0)),
        "L" to listOf(s(0.0, 0.0, 0.0, 1.0, .7, 1.0)),
        "M" to listOf(s(0.0, 1.0, .1, 0.0, .5, .65, .9, 0.0, 1.0, 1.0)),
        "N" to listOf(s(0.0, 1.0, 0.0, 0.0, .8, 1.0, .8, 0.0)),
        "O" to listOf(s(.5, 0.0, .1, .2, 0.0, .5, .15, .85, .5, 1.0, .85, .85, 1.0, .5, .85, .15, .5, 0.0)),
        "P" to listOf(s(0.0, 0.0, 0.0, 1.0), s(0.0, 0.0, .6, .05, .75, .27, .6, .5, 0.0, .55)),
        "Q" to listOf(s(.5, 0.0, .1, .2, 0.0, .5, .15, .85, .5, 1.0, .85, .85, 1.0, .5, .85, .15, .5, 0.0), s(.6, .7, 1.0, 1.05)),
        "R" to listOf(s(0.0, 0.0, 0.0, 1.0), s(0.0, 0.0, .6, .05, .75, .27, .6, .48, 0.0, .52, .8, 1.0)),
        "S" to listOf(s(.85, .12, .5, 0.0, .12, .12, .1, .35, .5, .5, .85, .65, .82, .9, .45, 1.0, .05, .88)),
        "T" to listOf(s(0.0, 0.0, 1.0, 0.0), s(.5, 0.0, .5, 1.0)),
        "U" to listOf(s(0.0, 0.0, 0.0, .7, .4, 1.0, .8, .7, .8, 0.0)),
        "V" to listOf(s(0.0, 0.0, .45, 1.0, .9, 0.0)),
        "W" to listOf(s(0.0, 0.0, .25, 1.0, .5, .35, .75, 1.0, 1.0, 0.0)),
        "X" to listOf(s(0.0, 0.0, .8, 1.0), s(.8, 0.0, 0.0, 1.0)),
        "Y" to listOf(s(0.0, 0.0, .4, .5, .8, 0.0), s(.4, .5, .4, 1.0)),
        "Z" to listOf(s(0.0, 0.0, .9, 0.0, 0.0, 1.0, .9, 1.0)),
        "Ø" to listOf(s(.5, 0.0, .1, .2, 0.0, .5, .15, .85, .5, 1.0, .85, .85, 1.0, .5, .85, .15, .5, 0.0), s(.95, 0.0, .05, 1.0)),
    )

    private val maler by lazy { FORMER.mapValues { punkter(it.value) } }

    private fun punkter(streker: List<Strek>): Strek {
        val lengde = streker.sumOf { q -> q.zipWithNext { a, b -> hypot(b.first - a.first, b.second - a.second).toDouble() }.sum() }.toFloat()
        val steg = if (lengde > 0) lengde / (N - 1) else 1f
        val ut = ArrayList<Pair<Float, Float>>()
        var rest = 0f
        for (q in streker) {
            if (q.isEmpty()) continue
            if (ut.isEmpty()) ut += q[0]
            for (i in 1 until q.size) {
                var (a, b) = q[i - 1]
                val (c, d) = q[i]
                var l = hypot(c - a, d - b)
                while (rest + l >= steg && l > 0 && ut.size < N) {
                    val k = (steg - rest) / l
                    a += (c - a) * k
                    b += (d - b) * k
                    ut += a to b
                    l = hypot(c - a, d - b)
                    rest = 0f
                }
                rest += l
            }
        }
        while (ut.size < N) ut += ut.lastOrNull() ?: (0f to 0f)
        val xs = ut.map { it.first }
        val ys = ut.map { it.second }
        val m = max(xs.max() - xs.min(), ys.max() - ys.min()).takeIf { it > 0 } ?: 1f
        val cx = xs.average().toFloat()
        val cy = ys.average().toFloat()
        return ut.map { (it.first - cx) / m to (it.second - cy) / m }
    }

    private fun naer(a: Strek, b: Strek) = a.sumOf { (u, v) -> b.minOf { (c, d) -> hypot(u - c, v - d) }.toDouble() } / N

    fun avstander(streker: List<Strek>): Map<Char, Double> {
        val p = punkter(streker)
        return maler.entries.associate { (b, m) ->
            val f = naer(p, m)
            val t = naer(m, p)
            b[0] to max(f, t) + .3 * (f + t)
        }
    }

    private fun lik(c: Char) = when (c) {
        'Å', 'Æ', 'Ä' -> 'A'
        'É' -> 'E'
        'Ö' -> 'Ø'
        '0' -> 'O'
        else -> c
    }

    private fun ord(navn: String) = navn.uppercase().split(' ', '-', '.', '(').map { o -> o.filter { it.isLetterOrDigit() } }.filter { it.isNotEmpty() }.let { l -> l.indices.map { l.drop(it).joinToString("") } }

    private fun pris(ord: String, skrevet: List<Map<Char, Double>>) = skrevet.withIndex().sumOf { (i, a) -> (ord.getOrNull(i)?.let { a[lik(it)] } ?: MANGLER) * if (i == 0) FORST else 1.0 } / (skrevet.size - 1 + FORST)

    private class Boks(streker: List<Strek>) {
        val hoyde = streker.flatten().let { l -> l.maxOf { it.second } - l.minOf { it.second } }
        val hull = streker.map { q -> q.minOf { it.first } to q.maxOf { it.first } }.sortedBy { it.first }.let { l ->
            var slutt = l[0].second
            var storst = 0f
            for ((a, b) in l) {
                storst = max(storst, a - slutt)
                slutt = max(slutt, b)
            }
            storst
        }
    }

    private fun delinger(n: Int): List<List<IntRange>> {
        val ut = ArrayList<List<IntRange>>()
        fun videre(fra: Int, til: List<IntRange>) {
            if (fra == n) ut += til else if (til.size < FLEST) for (l in 1..minOf(4, n - fra)) videre(fra + l, til + listOf(fra until fra + l))
        }
        videre(0, emptyList())
        return ut
    }

    class Lesing(val bokstaver: String, val kostnader: List<Double>)

    fun les(skrevet: List<Strek>, navn: List<String>, pauser: List<Long> = emptyList()): Lesing {
        val streker = skrevet.take(12)
        if (streker.isEmpty()) return Lesing("", navn.map { MANGLER })
        val hoyde = max(1f, streker.maxOf { Boks(listOf(it)).hoyde })
        val avstand = HashMap<IntRange, Map<Char, Double>>()
        val bokser = HashMap<IntRange, Boks>()
        val ordene = navn.map { ord(it) }
        val beste = DoubleArray(navn.size) { Double.MAX_VALUE }
        val lest = Array(navn.size) { emptyList<IntRange>() }
        for (d in delinger(streker.size)) {
            val b = d.map { r -> bokser.getOrPut(r) { Boks(streker.slice(r)) } }
            var straff = 0.0
            for (x in b) {
                if (x.hoyde < hoyde * .45f) straff += .3
                if (x.hull > hoyde * .12f) straff += .1 + .3 * x.hull / hoyde
            }
            for (i in 1 until streker.size) {
                val delt = d.any { it.first == i }
                val pause = pauser.getOrNull(i) ?: continue
                straff += TID * (if (delt) (KORT - pause) / 100.0 else (pause - KORT) / 100.0).coerceIn(0.0, 2.0)
            }
            if (straff > .5) continue
            val a = d.map { r -> avstand.getOrPut(r) { avstander(streker.slice(r)) } }
            ordene.forEachIndexed { i, l ->
                l.forEachIndexed { n, o ->
                    val p = pris(o, a) + straff + (if (n > 0) ANNETORD else 0.0) - if (o.length == d.size) HELT else 0.0
                    if (p < beste[i]) {
                        beste[i] = p
                        lest[i] = d
                    }
                }
            }
        }
        val i = beste.indices.minByOrNull { beste[it] } ?: return Lesing("", emptyList())
        return Lesing(lest[i].map { r -> avstand.getValue(r).minByOrNull { it.value }!!.key }.joinToString(""), beste.toList())
    }

    private const val FLEST = 5
    private const val MANGLER = .6
    private const val FORST = 1.6
    private const val ANNETORD = .02
    private const val HELT = .015
    private const val TID = .04
    private const val KORT = 260
}
