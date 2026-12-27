package me.arnee.koder

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

object Qr {
    fun les(lys: ByteArray, bredde: Int, hoyde: Int, rad: Int = bredde): String? {
        if (bredde < 21 || hoyde < 21) return null
        return finn(binariser(lys, bredde, hoyde, rad, 0)) ?: finn(binariser(lys, bredde, hoyde, rad, 0xFF))
    }

    private class Bilde(val b: Int, val h: Int, val biter: BooleanArray) {
        operator fun get(x: Int, y: Int) = biter[y * b + x]
        fun inne(x: Int, y: Int) = x in 0 until b && y in 0 until h
    }

    private class Monster(val x: Float, val y: Float, val modul: Float, val antall: Int = 1)

    private class Kryss(val s: IntArray, val senter: Float) {
        val sum get() = s.sum()
    }

    private fun binariser(lys: ByteArray, b: Int, h: Int, rad: Int, snu: Int): Bilde {
        val n = if (min(b, h) >= 40) 8 else 4
        val bx = (b + n - 1) / n
        val by = (h + n - 1) / n
        val snitt = IntArray(bx * by)
        for (j in 0 until by) for (i in 0 until bx) {
            val x0 = min(i * n, b - n)
            val y0 = min(j * n, h - n)
            var sum = 0
            var lav = 255
            var hoy = 0
            for (y in y0 until y0 + n) for (x in x0 until x0 + n) {
                val v = (lys[y * rad + x].toInt() xor snu) and 0xFF
                sum += v
                lav = min(lav, v)
                hoy = max(hoy, v)
            }
            var s = sum / (n * n)
            if (hoy - lav <= 24) {
                s = lav / 2
                if (i > 0 && j > 0) {
                    val nabo = (snitt[(j - 1) * bx + i] + 2 * snitt[j * bx + i - 1] + snitt[(j - 1) * bx + i - 1]) / 4
                    if (lav < nabo) s = nabo
                }
            }
            snitt[j * bx + i] = s
        }
        val biter = BooleanArray(b * h)
        for (j in 0 until by) for (i in 0 until bx) {
            val cj = j.coerceIn(2, max(2, by - 3))
            val ci = i.coerceIn(2, max(2, bx - 3))
            var sum = 0
            for (dj in -2..2) for (di in -2..2) sum += snitt[(cj + dj).coerceIn(0, by - 1) * bx + (ci + di).coerceIn(0, bx - 1)]
            val t = sum / 25
            val x0 = min(i * n, b - n)
            val y0 = min(j * n, h - n)
            for (y in y0 until y0 + n) for (x in x0 until x0 + n) biter[y * b + x] = ((lys[y * rad + x].toInt() xor snu) and 0xFF) <= t
        }
        return Bilde(b, h, biter)
    }

    private fun finn(bilde: Bilde): String? {
        for (t in trippel(bilde.finnere()).take(6)) bilde.dekod(t[0], t[1], t[2])?.let { return it }
        return null
    }

    private fun forhold(s: IntArray, t: Float = 0.75f): Boolean {
        val sum = s.sum()
        if (sum < 7 || s.any { it == 0 }) return false
        val m = sum / 7f
        val d = m * t
        return abs(m - s[0]) < d && abs(m - s[1]) < d && abs(3 * m - s[2]) < 3 * d && abs(m - s[3]) < d && abs(m - s[4]) < d
    }

    private fun Bilde.kryss(x0: Int, y0: Int, dx: Int, dy: Int, maks: Int): Kryss? {
        if (!inne(x0, y0) || !this[x0, y0]) return null
        val s = IntArray(5)
        var slutt = 0
        for (r in intArrayOf(-1, 1)) {
            var t = if (r < 0) 0 else 1
            for (k in if (r < 0) intArrayOf(2, 1, 0) else intArrayOf(2, 3, 4)) {
                while (s[k] < maks) {
                    val x = x0 + r * t * dx
                    val y = y0 + r * t * dy
                    if (!inne(x, y) || this[x, y] != (k % 2 == 0)) break
                    s[k]++
                    t++
                }
                if (s[k] == 0 || s[k] >= maks) return null
            }
            slutt = t
        }
        return Kryss(s, slutt - s[4] - s[3] - s[2] / 2f)
    }

    private fun Bilde.finnere(): List<Monster> {
        val funn = mutableListOf<Monster>()
        val steg = max(2, h / 240)
        for (y in steg - 1 until h step steg) {
            val s = IntArray(5)
            var k = 0
            for (x in 0 until b) {
                if (this[x, y]) {
                    if (k % 2 == 1) k++
                    s[k]++
                } else if (k % 2 == 1) {
                    s[k]++
                } else if (k < 4) {
                    s[++k]++
                } else if (forhold(s) && kandidat(s, y, x, funn)) {
                    s.fill(0)
                    k = 0
                } else {
                    s[0] = s[2]; s[1] = s[3]; s[2] = s[4]; s[3] = 1; s[4] = 0
                    k = 3
                }
            }
            if (forhold(s)) kandidat(s, y, b, funn)
        }
        return funn
    }

    private fun Bilde.kandidat(s: IntArray, y: Int, slutt: Int, funn: MutableList<Monster>): Boolean {
        val sum = s.sum()
        val cx = (slutt - s[4] - s[3] - s[2] / 2f).toInt()
        val v = kryss(cx, y, 0, 1, sum)?.takeIf { forhold(it.s) && 5 * abs(it.sum - sum) < 2 * sum } ?: return false
        val cy = y + v.senter
        val hz = kryss(cx, cy.toInt(), 1, 0, sum)?.takeIf { forhold(it.s) && 5 * abs(it.sum - sum) < 2 * sum } ?: return false
        val nx = cx + hz.senter
        kryss(nx.toInt(), cy.toInt(), 1, 1, sum)?.takeIf { forhold(it.s) } ?: return false
        val modul = (v.sum + hz.sum) / 14f
        val i = funn.indexOfFirst { abs(it.x - nx) <= modul && abs(it.y - cy) <= modul && abs(it.modul - modul) <= max(1f, it.modul) }
        if (i < 0) {
            funn += Monster(nx, cy, modul)
        } else {
            val m = funn[i]
            val n = m.antall + 1
            funn[i] = Monster((m.x * m.antall + nx) / n, (m.y * m.antall + cy) / n, (m.modul * m.antall + modul) / n, n)
        }
        return true
    }

    private fun avstand(a: Monster, b: Monster) = hypot(a.x - b.x, a.y - b.y)

    private fun trippel(funn: List<Monster>): List<Array<Monster>> {
        val kand = funn.filter { it.antall >= 2 }.let { if (it.size >= 3) it else funn }.sortedByDescending { it.antall }.take(10)
        val ut = mutableListOf<Pair<Float, Array<Monster>>>()
        for (i in kand.indices) for (j in i + 1 until kand.size) for (k in j + 1 until kand.size) {
            val t = ordne(kand[i], kand[j], kand[k])
            val (a, b, c) = t
            val moduler = t.map { it.modul }
            if (moduler.max() > 2.2f * moduler.min()) continue
            val ab = avstand(a, b)
            val bc = avstand(b, c)
            val ac = avstand(a, c)
            val m = moduler.average().toFloat()
            if (min(ab, bc) < 10 * m || max(ab, bc) > 200 * m) continue
            ut += (abs(ab - bc) / max(ab, bc) + abs(ac * ac - ab * ab - bc * bc) / (ac * ac)) to t
        }
        return ut.sortedBy { it.first }.map { it.second }
    }

    private fun ordne(p: Monster, q: Monster, r: Monster): Array<Monster> {
        val pq = avstand(p, q)
        val qr = avstand(q, r)
        val pr = avstand(p, r)
        val (a, b, c) = when {
            qr >= pq && qr >= pr -> Triple(q, p, r)
            pr >= pq -> Triple(p, q, r)
            else -> Triple(p, r, q)
        }
        return if ((c.x - b.x) * (a.y - b.y) - (c.y - b.y) * (a.x - b.x) < 0) arrayOf(c, b, a) else arrayOf(a, b, c)
    }

    private fun Bilde.ring(x0: Float, y0: Float, dx: Float, dy: Float, maks: Float): Float {
        var tilstand = 0
        var t = 0f
        while (t < maks) {
            val x = (x0 + dx * t).toInt()
            val y = (y0 + dy * t).toInt()
            if (!inne(x, y)) return Float.NaN
            if (this[x, y] != (tilstand % 2 == 0) && ++tilstand == 3) return t
            t += 0.5f
        }
        return Float.NaN
    }

    private fun Bilde.modulMellom(p: Monster, q: Monster): Float {
        val l = avstand(p, q)
        val dx = (q.x - p.x) / l
        val dy = (q.y - p.y) / l
        val maks = 7 * max(p.modul, q.modul)
        val ut = listOf(
            ring(p.x, p.y, dx, dy, maks) + ring(p.x, p.y, -dx, -dy, maks),
            ring(q.x, q.y, dx, dy, maks) + ring(q.x, q.y, -dx, -dy, maks),
        ).filter { !it.isNaN() }
        return if (ut.isEmpty()) Float.NaN else ut.average().toFloat() / 7
    }

    private fun Bilde.kanter(a: Monster, b: Monster, u: Double, v: Double, du: Double, dv: Double): List<DoubleArray> {
        val l = avstand(a, b)
        val dx = (b.x - a.x) / l
        val dy = (b.y - a.y) / l
        val su = du / (du + dv)
        val sv = dv / (du + dv)
        return listOf(a to 0.0, b to 1.0).flatMap { (m, k) ->
            listOf(1, -1).mapNotNull { r ->
                val t = ring(m.x, m.y, r * dx, r * dy, 7 * m.modul) - 0.25f
                if (t.isNaN()) null else doubleArrayOf(u + k * du + r * 3.5 * su, v + k * dv + r * 3.5 * sv, (m.x + r * dx * t).toDouble(), (m.y + r * dy * t).toDouble(), 0.3)
            }
        }
    }

    private fun Bilde.dekod(bl: Monster, tl: Monster, tr: Monster): String? {
        val modul = (modulMellom(tl, tr) + modulMellom(tl, bl)) / 2
        if (modul.isNaN() || modul < 1f) return null
        val anslag = (avstand(tl, tr) + avstand(tl, bl)) / 2 / modul + 7
        for (dim in (21..177 step 4).sortedBy { abs(it - anslag) }.take(3)) provDim(bl, tl, tr, dim, true)?.let { return it }
        return null
    }

    private fun tilpass(punkter: List<DoubleArray>, dim: Int): DoubleArray {
        val a = Array(8) { DoubleArray(9) }
        for (p in punkter) {
            val u = p[0] / dim
            val v = p[1] / dim
            val x = p[2] / 1000
            val y = p[3] / 1000
            for (r in arrayOf(doubleArrayOf(u, v, 1.0, 0.0, 0.0, 0.0, -u * x, -v * x, x), doubleArrayOf(0.0, 0.0, 0.0, u, v, 1.0, -u * y, -v * y, y))) {
                for (i in 0 until 8) for (j in 0..8) a[i][j] += p[4] * r[i] * r[j]
            }
        }
        for (k in 0 until 8) {
            val maks = (k until 8).maxBy { abs(a[it][k]) }
            a[k] = a[maks].also { a[maks] = a[k] }
            for (i in 0 until 8) if (i != k) {
                val f = a[i][k] / a[k][k]
                for (j in k..8) a[i][j] -= f * a[k][j]
            }
        }
        val h = DoubleArray(8) { a[it][8] / a[it][it] }
        return doubleArrayOf(h[0] * 1000 / dim, h[1] * 1000 / dim, h[2] * 1000, h[3] * 1000 / dim, h[4] * 1000 / dim, h[5] * 1000, h[6] / dim, h[7] / dim, 1.0)
    }

    private fun kart(p: DoubleArray, u: Double, w: Double): DoubleArray {
        val z = p[6] * u + p[7] * w + p[8]
        return doubleArrayOf((p[0] * u + p[1] * w + p[2]) / z, (p[3] * u + p[4] * w + p[5]) / z)
    }

    private fun Bilde.svart(x: Double, y: Double) = floor(x).toInt().let { px -> floor(y).toInt().let { py -> inne(px, py) && this[px, py] } }

    private fun Bilde.provDim(bl: Monster, tl: Monster, tr: Monster, dim: Int, igjen: Boolean): String? {
        val v = (dim - 17) / 4
        val d = dim - 3.5
        val punkter = mutableListOf(
            doubleArrayOf(3.5, 3.5, tl.x.toDouble(), tl.y.toDouble(), 1.0),
            doubleArrayOf(d, 3.5, tr.x.toDouble(), tr.y.toDouble(), 1.0),
            doubleArrayOf(3.5, d, bl.x.toDouble(), bl.y.toDouble(), 1.0),
            doubleArrayOf(d, d, (tr.x - tl.x + bl.x).toDouble(), (tr.y - tl.y + bl.y).toDouble(), 0.0001),
        )
        punkter += kanter(tl, tr, 3.5, 3.5, d - 3.5, 0.0) + kanter(tl, bl, 3.5, 3.5, 0.0, d - 3.5)
        var p = tilpass(punkter, dim)
        val modul = { r: Int, c: Int -> kart(p, c + 0.5, r + 0.5).let { svart(it[0], it[1]) } }
        format(dim, modul) ?: return null
        val ekte = if (igjen && dim >= 45) versjon(dim, modul) else null
        if (ekte != null && ekte != v) return provDim(bl, tl, tr, ekte * 4 + 17, false)
        for ((x, y) in justeringspunkter(v).sortedBy { it.first + it.second }) {
            justering(p, x + 0.5, y + 0.5)?.let {
                punkter += doubleArrayOf(x + 0.5, y + 0.5, it[0], it[1], 1.0)
                p = tilpass(punkter, dim)
            }
        }
        return lesRutenett(Array(dim) { r -> BooleanArray(dim) { c -> modul(r, c) } }, v)
    }

    private fun Bilde.justering(p: DoubleArray, gx: Double, gy: Double): DoubleArray? {
        val e = kart(p, gx, gy)
        val u = kart(p, gx + 1, gy).let { doubleArrayOf(it[0] - e[0], it[1] - e[1]) }
        val v = kart(p, gx, gy + 1).let { doubleArrayOf(it[0] - e[0], it[1] - e[1]) }
        val m = (hypot(u[0], u[1]) + hypot(v[0], v[1])) / 2
        if (m !in 1.0..200.0) return null
        for (f in intArrayOf(3, 6)) {
            val r = (f * m).toInt()
            val steg = max(1, (m / 3).toInt())
            val treff = mutableListOf<DoubleArray>()
            for (y in e[1].toInt() - r..e[1].toInt() + r step steg) for (x in e[0].toInt() - r..e[0].toInt() + r step steg) {
                var feil = 0
                for (i in -2..2) for (j in -2..2) {
                    if (feil > 2) break
                    if (svart(x + 0.5 + i * u[0] + j * v[0], y + 0.5 + i * u[1] + j * v[1]) != (max(abs(i), abs(j)) != 1)) feil++
                }
                if (feil <= 2) treff += doubleArrayOf(x + 0.5, y + 0.5, feil + hypot(x - e[0], y - e[1]) / m)
            }
            val anker = treff.minByOrNull { it[2] } ?: continue
            val naer = treff.filter { hypot(it[0] - anker[0], it[1] - anker[1]) < 0.7 * m }
            return doubleArrayOf(naer.sumOf { it[0] } / naer.size, naer.sumOf { it[1] } / naer.size)
        }
        return null
    }

    private val ecPerBlokk = arrayOf(
        intArrayOf(7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28, 28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
        intArrayOf(10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26, 26, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28),
        intArrayOf(13, 22, 18, 26, 18, 24, 18, 22, 20, 24, 28, 26, 24, 20, 30, 24, 28, 28, 26, 30, 28, 30, 30, 30, 30, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
        intArrayOf(17, 28, 22, 16, 22, 28, 26, 26, 24, 28, 24, 28, 22, 24, 24, 30, 28, 28, 26, 28, 30, 24, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
    )

    private val blokker = arrayOf(
        intArrayOf(1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8, 8, 9, 9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25),
        intArrayOf(1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16, 17, 17, 18, 20, 21, 23, 25, 26, 28, 29, 31, 33, 35, 37, 38, 40, 43, 45, 47, 49),
        intArrayOf(1, 1, 2, 2, 4, 4, 6, 6, 8, 8, 8, 10, 12, 16, 12, 17, 16, 18, 21, 20, 23, 23, 25, 27, 29, 34, 34, 35, 38, 40, 43, 45, 48, 51, 53, 56, 59, 62, 65, 68),
        intArrayOf(1, 1, 2, 4, 4, 4, 5, 6, 8, 8, 11, 11, 16, 16, 18, 16, 19, 21, 25, 25, 25, 34, 30, 32, 35, 37, 40, 42, 45, 48, 51, 54, 57, 60, 63, 66, 70, 74, 77, 81),
    )

    private fun bch(data: Int, gen: Int): Int {
        val grad = 31 - Integer.numberOfLeadingZeros(gen)
        var r = data shl grad
        while (31 - Integer.numberOfLeadingZeros(r) >= grad) r = r xor (gen shl (31 - Integer.numberOfLeadingZeros(r) - grad))
        return data shl grad or r
    }

    private val formater = IntArray(32) { bch(it, 0x537) xor 0x5412 }
    private val versjoner = IntArray(34) { bch(it + 7, 0x1F25) }

    private fun naermest(koder: IntArray, vararg lest: Int): Int? {
        var best = -1
        var feil = 4
        for (l in lest) for (i in koder.indices) {
            val f = Integer.bitCount(l xor koder[i])
            if (f < feil) {
                feil = f
                best = i
            }
        }
        return if (best < 0) null else best
    }

    private fun versjon(dim: Int, svart: (Int, Int) -> Boolean): Int? {
        var a = 0
        var b = 0
        for (i in 5 downTo 0) for (j in dim - 9 downTo dim - 11) {
            a = a shl 1 or (if (svart(i, j)) 1 else 0)
            b = b shl 1 or (if (svart(j, i)) 1 else 0)
        }
        return naermest(versjoner, a, b)?.plus(7)
    }

    private fun justeringspunkter(v: Int): List<Pair<Int, Int>> {
        if (v == 1) return emptyList()
        val n = v / 7 + 2
        val steg = if (v == 32) 26 else (v * 4 + n * 2 + 1) / (n * 2 - 2) * 2
        val p = List(n) { if (it == 0) 6 else 4 * v + 10 - (n - 1 - it) * steg }
        return p.flatMap { a -> p.map { a to it } }.filter { (a, b) -> !(a == 6 && b == 6 || a == 6 && b == p.last() || a == p.last() && b == 6) }
    }

    private fun funksjon(v: Int): Array<BooleanArray> {
        val dim = 4 * v + 17
        val f = Array(dim) { BooleanArray(dim) }
        fun omrade(x: Int, y: Int, b: Int, h: Int) {
            for (r in y until y + h) for (c in x until x + b) f[r][c] = true
        }
        omrade(0, 0, 9, 9)
        omrade(dim - 8, 0, 8, 9)
        omrade(0, dim - 8, 9, 8)
        for ((a, b) in justeringspunkter(v)) omrade(a - 2, b - 2, 5, 5)
        omrade(6, 9, 1, dim - 17)
        omrade(9, 6, dim - 17, 1)
        if (v > 6) {
            omrade(dim - 11, 0, 3, 6)
            omrade(0, dim - 11, 6, 3)
        }
        return f
    }

    private fun maske(m: Int, i: Int, j: Int) = when (m) {
        0 -> (i + j) % 2 == 0
        1 -> i % 2 == 0
        2 -> j % 3 == 0
        3 -> (i + j) % 3 == 0
        4 -> (i / 2 + j / 3) % 2 == 0
        5 -> i * j % 2 + i * j % 3 == 0
        6 -> (i * j % 2 + i * j % 3) % 2 == 0
        else -> ((i + j) % 2 + i * j % 3) % 2 == 0
    }

    private fun format(dim: Int, svart: (Int, Int) -> Boolean): Int? {
        fun bit(r: Int, c: Int) = if (svart(r, c)) 1 else 0
        var f1 = 0
        var f2 = 0
        for (x in 0..5) f1 = f1 shl 1 or bit(8, x)
        f1 = f1 shl 1 or bit(8, 7)
        f1 = f1 shl 1 or bit(8, 8)
        f1 = f1 shl 1 or bit(7, 8)
        for (y in 5 downTo 0) f1 = f1 shl 1 or bit(y, 8)
        for (y in dim - 1 downTo dim - 7) f2 = f2 shl 1 or bit(y, 8)
        for (x in dim - 8 until dim) f2 = f2 shl 1 or bit(8, x)
        return naermest(formater, f1, f2)
    }

    private fun lesRutenett(g: Array<BooleanArray>, v: Int): String? {
        val dim = g.size
        val format = format(dim) { r, c -> g[r][c] } ?: return null
        val niva = intArrayOf(1, 0, 3, 2)[format shr 3]
        val m = format and 7
        val funk = funksjon(v)
        val total = ((16 * v + 128) * v + 64 - (if (v >= 2) (v / 7 + 2).let { (25 * it - 10) * it - 55 } else 0) - (if (v >= 7) 36 else 0)) / 8
        val ord = IntArray(total)
        var n = 0
        var bits = 0
        var opp = true
        var j = dim - 1
        while (j > 0) {
            if (j == 6) j--
            for (c in 0 until dim) {
                val i = if (opp) dim - 1 - c else c
                for (k in 0..1) if (!funk[i][j - k] && n < total) {
                    ord[n] = ord[n] shl 1 or (if (g[i][j - k] != maske(m, i, j - k)) 1 else 0)
                    if (++bits == 8) {
                        bits = 0
                        n++
                    }
                }
            }
            opp = !opp
            j -= 2
        }
        val nb = blokker[niva][v - 1]
        val ec = ecPerBlokk[niva][v - 1]
        val kort = total / nb
        val antKort = nb - total % nb
        val kortData = kort - ec
        val blokk = Array(nb) { IntArray(kort + 1) }
        n = 0
        for (i in 0..kort) for (b in 0 until nb) if (i != kortData || b >= antKort) blokk[b][i] = ord[n++]
        val data = ArrayList<Int>()
        for (b in 0 until nb) {
            val c = if (b < antKort) blokk[b].filterIndexed { i, _ -> i != kortData }.toIntArray() else blokk[b]
            if (!rettOpp(c, ec)) return null
            for (i in 0 until c.size - ec) data += c[i]
        }
        return try {
            tekst(data.toIntArray(), v)
        } catch (e: IllegalStateException) {
            null
        }
    }

    private val exp = IntArray(512)
    private val log = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            exp[i] = x
            log[x] = i
            x = x shl 1
            if (x > 255) x = x xor 0x11D
        }
        for (i in 255 until 512) exp[i] = exp[i - 255]
    }

    private fun gm(a: Int, b: Int) = if (a == 0 || b == 0) 0 else exp[log[a] + log[b]]

    private fun gdel(a: Int, b: Int) = if (a == 0) 0 else exp[log[a] + 255 - log[b]]

    private fun verdi(p: IntArray, x: Int) = p.foldRight(0) { k, a -> gm(a, x) xor k }

    private fun syndromer(c: IntArray, ec: Int) = IntArray(ec) { j -> c.fold(0) { a, x -> gm(a, exp[j]) xor x } }

    private fun rettOpp(c: IntArray, ec: Int): Boolean {
        val s = syndromer(c, ec)
        if (s.all { it == 0 }) return true
        val lam = IntArray(ec + 1).also { it[0] = 1 }
        var forrige = lam.copyOf()
        var l = 0
        var m = 1
        var bb = 1
        for (n in 0 until ec) {
            var d = s[n]
            for (i in 1..l) d = d xor gm(lam[i], s[n - i])
            if (d == 0) {
                m++
                continue
            }
            val t = lam.copyOf()
            val koef = gdel(d, bb)
            for (i in 0..ec - m) lam[i + m] = lam[i + m] xor gm(koef, forrige[i])
            if (2 * l <= n) {
                l = n + 1 - l
                forrige = t
                bb = d
                m = 1
            } else {
                m++
            }
        }
        if (2 * l > ec) return false
        val omega = IntArray(ec) { i -> (0..i).fold(0) { a, k -> a xor gm(s[k], lam[i - k]) } }
        val derivert = IntArray(ec) { if (it % 2 == 0) lam[it + 1] else 0 }
        var funnet = 0
        for (i in c.indices) {
            val p = c.size - 1 - i
            val xinv = exp[(255 - p % 255) % 255]
            if (verdi(lam, xinv) != 0) continue
            val nevner = verdi(derivert, xinv)
            if (nevner == 0) return false
            c[i] = c[i] xor gm(exp[p % 255], gdel(verdi(omega, xinv), nevner))
            funnet++
        }
        return funnet == l && syndromer(c, ec).all { it == 0 }
    }

    private const val ALFANUM = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:"

    private fun tekst(d: IntArray, v: Int): String {
        var pos = 0
        fun les(n: Int): Int {
            check(pos + n <= d.size * 8)
            var r = 0
            repeat(n) {
                r = r shl 1 or ((d[pos shr 3] shr (7 - (pos and 7))) and 1)
                pos++
            }
            return r
        }
        val gr = if (v < 10) 0 else if (v < 27) 1 else 2
        val ut = StringBuilder()
        var tegnsett: Charset? = null
        while (d.size * 8 - pos >= 4) {
            when (les(4)) {
                0 -> break
                1 -> {
                    var n = les(intArrayOf(10, 12, 14)[gr])
                    while (n >= 3) {
                        ut.append(les(10).toString().padStart(3, '0'))
                        n -= 3
                    }
                    if (n == 2) ut.append(les(7).toString().padStart(2, '0')) else if (n == 1) ut.append(les(4))
                }
                2 -> {
                    var n = les(intArrayOf(9, 11, 13)[gr])
                    while (n >= 2) {
                        val x = les(11)
                        check(x < 45 * 45)
                        ut.append(ALFANUM[x / 45]).append(ALFANUM[x % 45])
                        n -= 2
                    }
                    if (n == 1) ut.append(ALFANUM[les(6).also { check(it < 45) }])
                }
                4 -> ut.append(bytes(ByteArray(les(intArrayOf(8, 16, 16)[gr])) { les(8).toByte() }, tegnsett))
                8 -> {
                    val n = les(intArrayOf(8, 10, 12)[gr])
                    val b = ByteArray(2 * n)
                    for (i in 0 until n) {
                        val x = les(13)
                        val a = x / 0xC0 shl 8 or x % 0xC0
                        val t = a + if (a < 0x1F00) 0x8140 else 0xC140
                        b[2 * i] = (t shr 8).toByte()
                        b[2 * i + 1] = t.toByte()
                    }
                    ut.append(String(b, Charset.forName("Shift_JIS")))
                }
                7 -> {
                    val f = les(8)
                    val eci = when {
                        (f and 0x80) == 0 -> f
                        (f and 0xC0) == 0x80 -> (f and 0x3F) shl 8 or les(8)
                        else -> (f and 0x1F) shl 16 or les(16)
                    }
                    tegnsett = when (eci) {
                        26 -> Charsets.UTF_8
                        1, 3 -> Charsets.ISO_8859_1
                        20 -> Charset.forName("Shift_JIS")
                        else -> null
                    }
                }
                3 -> les(16)
                5 -> {}
                9 -> les(8)
                else -> error("modus")
            }
        }
        return ut.toString()
    }

    private fun bytes(b: ByteArray, tegnsett: Charset?): String = tegnsett?.let { String(b, it) } ?: try {
        Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString()
    } catch (e: CharacterCodingException) {
        String(b, Charsets.ISO_8859_1)
    }
}
