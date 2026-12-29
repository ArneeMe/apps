package me.arnee.hjem

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

typealias Strek = List<Pair<Float, Float>>

class Bokstav(modell: InputStream) {
    private val inn: Int
    private val skjult: Int
    private val klasser: String
    private val vekt1: FloatArray
    private val skjev1: FloatArray
    private val vekt2: FloatArray
    private val skjev2: FloatArray

    init {
        val b = ByteBuffer.wrap(modell.use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN)
        inn = b.int
        skjult = b.int
        val ut = b.int
        klasser = String(CharArray(ut) { b.get().toInt().toChar() })
        fun les(n: Int) = b.float.let { s -> FloatArray(n) { b.short * s } }
        vekt1 = les(inn * skjult)
        skjev1 = les(skjult)
        vekt2 = les(skjult * ut)
        skjev2 = les(ut)
    }

    fun sjanser(streker: List<Strek>): DoubleArray {
        val x = trekk(streker)
        val h = FloatArray(skjult) { j ->
            var s = skjev1[j]
            for (i in 0 until inn) s += x[i] * vekt1[i * skjult + j]
            max(0f, s)
        }
        val z = DoubleArray(klasser.length) { k ->
            var s = skjev2[k].toDouble()
            for (j in 0 until skjult) s += h[j] * vekt2[j * klasser.length + k]
            s / MILD
        }
        val topp = z.max()
        val sum = z.sumOf { exp(it - topp) }
        return DoubleArray(z.size) { ln(exp(z[it] - topp) / sum * (1 - TVIL) + TVIL / z.size) }
    }

    fun gjett(sjanser: DoubleArray) = klasser.indices.filter { klasser[it] != SKROT }.maxBy { sjanser[it] }.let { klasser[it] }

    private fun ord(navn: String): List<IntArray> {
        val l = navn.uppercase().split(' ', '-', '.', '(').map { o -> o.filter { it.isLetterOrDigit() } }.filter { it.isNotEmpty() }
        return l.indices.map { i -> l.drop(i).joinToString("").map { klasser.indexOf(LIK[it] ?: it) }.toIntArray() }
    }

    private class Del(val sjanser: DoubleArray, val straff: Double)

    private fun del(streker: List<Strek>, hoyde: Float): Del {
        val sider = streker.map { q -> q.minOf { it.first } to q.maxOf { it.first } }.sortedBy { it.first }
        var slutt = sider[0].second
        var hull = 0f
        for ((a, b) in sider) {
            hull = max(hull, a - slutt)
            slutt = max(slutt, b)
        }
        val h = hoyde(streker) / hoyde
        return Del(sjanser(streker), 10.0 * max(0f, hull / hoyde - .12f) + if (h < .4f) 2 * (1 - h / .4) else 0.0)
    }

    private fun hoyde(streker: List<Strek>) = streker.maxOf { q -> q.maxOf { it.second } } - streker.minOf { q -> q.minOf { it.second } }

    class Lesing(val bokstaver: String, val kostnader: List<Double>)

    fun les(skrevet: List<Strek>, navn: List<String>, pauser: List<Long> = emptyList()): Lesing {
        val streker = skrevet.take(STREKER)
        if (streker.isEmpty() || navn.isEmpty()) return Lesing("", navn.map { 0.0 })
        val hoyde = max(1f, max(hoyde(streker) * .5f, streker.maxOf { hoyde(listOf(it)) }))
        val deler = HashMap<IntRange, Del>()
        val ordene = navn.map { ord(it) }
        val beste = DoubleArray(navn.size) { Double.MAX_VALUE }
        val delt = Array(navn.size) { emptyList<IntRange>() }
        for (d in delinger(streker.size)) {
            val l = d.map { r -> deler.getOrPut(r) { del(streker.slice(r), hoyde) } }
            var felles = l.sumOf { it.straff }
            for (i in 1 until streker.size) {
                val u = ((pauser.getOrNull(i) ?: continue) - PAUSE) / 150.0
                felles += (if (d.any { it.first == i }) -u else u).coerceIn(0.0, 2.0)
            }
            ordene.forEachIndexed { i, o ->
                o.forEachIndexed { n, w ->
                    var p = felles + n * ANNETORD - if (w.size == l.size) HELT else 0.0
                    for (k in l.indices) p += w.getOrNull(k)?.takeIf { it >= 0 }?.let { -l[k].sjanser[it] } ?: MANGLER
                    if (p < beste[i]) {
                        beste[i] = p
                        delt[i] = d
                    }
                }
            }
        }
        val i = beste.indices.minBy { beste[it] }
        return Lesing(delt[i].map { gjett(deler.getValue(it).sjanser) }.joinToString(""), beste.toList())
    }

    companion object {
        private const val SKROT = '~'
        private const val MILD = 1.5
        private const val TVIL = .02
        private const val PAUSE = 260
        private const val ANNETORD = 1.2
        private const val HELT = .4
        private const val MANGLER = 5.0
        private const val STREKER = 14
        private const val FLEST = 5
        private const val PUNKTER = 64
        private const val G = 6
        private val LIK = mapOf('Å' to 'A', 'Æ' to 'A', 'Ä' to 'A', 'É' to 'E', 'Ø' to 'O', 'Ö' to 'O', '0' to 'O', '1' to 'I', '2' to 'Z', '5' to 'S')

        private fun delinger(n: Int): List<List<IntRange>> {
            val ut = ArrayList<List<IntRange>>()
            fun videre(fra: Int, til: List<IntRange>) {
                if (fra == n) ut += til else if (til.size < FLEST) for (l in 1..min(4, n - fra)) videre(fra + l, til + listOf(fra until fra + l))
            }
            videre(0, emptyList())
            return ut
        }

        private fun jevnt(s: Strek, n: Int): List<FloatArray> {
            val c = FloatArray(s.size)
            for (i in 1 until s.size) c[i] = c[i - 1] + hypot(s[i].first - s[i - 1].first, s[i].second - s[i - 1].second)
            var i = 0
            val p = List(n) { k ->
                val t = c.last() * k / (n - 1)
                while (i < s.size - 2 && c[i + 1] < t) i++
                val d = c[i + 1] - c[i]
                val u = if (d > 0) ((t - c[i]) / d).coerceIn(0f, 1f) else 0f
                floatArrayOf(s[i].first + (s[i + 1].first - s[i].first) * u, s[i].second + (s[i + 1].second - s[i].second) * u)
            }
            return p.mapIndexed { k, (x, y) ->
                val a = p[max(0, k - 1)]
                val b = p[min(n - 1, k + 1)]
                floatArrayOf(x, y, b[0] - a[0], b[1] - a[1])
            }
        }

        fun trekk(streker: List<Strek>): FloatArray {
            val lengde = streker.sumOf { q -> q.zipWithNext { a, b -> hypot(b.first - a.first, b.second - a.second).toDouble() }.sum() }.takeIf { it > 0 } ?: 1.0
            val p = streker.flatMap { q ->
                if (q.size < 2) listOf(floatArrayOf(q[0].first, q[0].second, 0f, 0f))
                else jevnt(q, max(2, Math.rint(PUNKTER * q.zipWithNext { a, b -> hypot(b.first - a.first, b.second - a.second).toDouble() }.sum() / lengde).toInt()))
            }
            val x0 = p.minOf { it[0] }
            val y0 = p.minOf { it[1] }
            val b = p.maxOf { it[0] } - x0
            val h = p.maxOf { it[1] } - y0
            val m = max(max(b, h), 1e-6f)
            fun u(x: Float) = (x - x0 - b / 2) / max(b, .3f * m) + .5f
            fun v(y: Float) = (y - y0 - h / 2) / max(h, .3f * m) + .5f
            val f = FloatArray(4 * G * G + 10)
            fun spre(start: Int, side: Int, x: Float, y: Float, mengde: Float) {
                val gx = (x * (side - 1)).coerceIn(0f, side - 1.001f)
                val gy = (y * (side - 1)).coerceIn(0f, side - 1.001f)
                val i = gx.toInt()
                val j = gy.toInt()
                for (dx in 0..1) for (dy in 0..1) f[start + (j + dy) * side + i + dx] += mengde * (if (dx == 0) 1 - gx + i else gx - i) * (if (dy == 0) 1 - gy + j else gy - j)
            }
            for ((x, y, dx, dy) in p) {
                if (dx == 0f && dy == 0f) continue
                var t = atan2(dy, dx).toDouble()
                if (t < 0) t += PI
                t = t / (PI / 4) % 4
                val k = floor(t).toInt()
                val r = (t - k).toFloat()
                spre(k % 4 * G * G, G, u(x), v(y), 1 - r)
                spre((k + 1) % 4 * G * G, G, u(x), v(y), r)
            }
            for (i in 0 until 4 * G * G) f[i] = sqrt(f[i] / p.size * G)
            for (q in streker) for ((x, y) in listOf(q.first(), q.last())) spre(4 * G * G, 3, u(x), v(y), .3f)
            f[f.size - 1] = ln(max(b, .1f * m) / max(h, .1f * m)) * .4f
            return f
        }
    }
}
