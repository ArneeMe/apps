package me.arnee.kalkulator

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs

class Regnefeil(melding: String, val uferdig: Boolean = false) : Exception(melding)

object Motor {
    private val MC = MathContext(34)
    private val PI = BigDecimal("3.141592653589793238462643383279503")
    private val E = BigDecimal("2.718281828459045235360287471352662")
    private val FUNKSJONER = listOf("asin", "acos", "atan", "sinh", "cosh", "tanh", "sin", "cos", "tan", "log", "ln", "abs", "√", "∛").sortedByDescending { it.length }

    fun regn(uttrykk: String, grader: Boolean, svar: BigDecimal = BigDecimal.ZERO): BigDecimal {
        try {
            return Leser(uttrykk, grader, svar).alt()
        } catch (e: ArithmeticException) {
            throw Regnefeil("Kan ikke regnes ut")
        }
    }

    private fun fra(d: Double): BigDecimal {
        if (d.isNaN()) throw Regnefeil("Ikke definert")
        if (d.isInfinite()) throw Regnefeil("For stort tall")
        return if (abs(d) < 1e-15) BigDecimal.ZERO else BigDecimal(d).round(MathContext(15))
    }

    private fun del(a: BigDecimal, b: BigDecimal): BigDecimal {
        if (b.signum() == 0) throw Regnefeil("Kan ikke dele på null")
        return a.divide(b, MC)
    }

    private fun hel(v: BigDecimal): Int? = v.stripTrailingZeros().takeIf { it.scale() <= 0 && it.precision() - it.scale() <= 9 }?.toInt()

    private fun opphoyd(a: BigDecimal, b: BigDecimal): BigDecimal {
        val n = hel(b)
        if (a.signum() == 0 && b.signum() < 0) throw Regnefeil("Kan ikke dele på null")
        if (n != null && abs(n) <= 100_000) {
            val v = if (n >= 0) a.pow(n, MC) else BigDecimal.ONE.divide(a.pow(-n, MC), MC)
            if (abs(v.precision().toLong() - v.scale()) > 100_000) throw Regnefeil("For stort tall")
            return v
        }
        return fra(Math.pow(a.toDouble(), b.toDouble()))
    }

    private fun fakultet(v: BigDecimal): BigDecimal {
        val n = hel(v)
        if (n == null || n < 0) throw Regnefeil("Fakultet trenger et helt tall")
        if (n > 5_000) throw Regnefeil("For stort tall")
        return (2..n).fold(BigDecimal.ONE) { a, i -> a.multiply(BigDecimal(i), MC) }
    }

    private fun utvalg(a: BigDecimal, b: BigDecimal, rekkefolge: Boolean): BigDecimal {
        val n = hel(a)
        val r = hel(b)
        if (n == null || r == null || n < 0 || r < 0) throw Regnefeil("Trenger hele tall")
        if (r > n) return BigDecimal.ZERO
        val k = if (rekkefolge) r else minOf(r, n - r)
        if (k > 5_000) throw Regnefeil("For stort tall")
        var v = BigInteger.ONE
        for (i in 0 until k) {
            v = v.multiply(BigInteger.valueOf((n - i).toLong()))
            if (!rekkefolge) v = v.divide(BigInteger.valueOf((i + 1).toLong()))
        }
        return BigDecimal(v)
    }

    private fun funksjon(navn: String, x: BigDecimal, grader: Boolean): BigDecimal {
        val d = x.toDouble()
        fun vinkel() = if (grader) Math.toRadians(x.remainder(BigDecimal(360)).toDouble()) else d
        fun tilbake(r: Double) = fra(if (grader) Math.toDegrees(r) else r)
        return when (navn) {
            "sin" -> fra(Math.sin(vinkel()))
            "cos" -> fra(Math.cos(vinkel()))
            "tan" -> if (fra(Math.cos(vinkel())).signum() == 0) throw Regnefeil("Ikke definert") else fra(Math.tan(vinkel()))
            "asin" -> tilbake(Math.asin(d))
            "acos" -> tilbake(Math.acos(d))
            "atan" -> tilbake(Math.atan(d))
            "sinh" -> fra(Math.sinh(d))
            "cosh" -> fra(Math.cosh(d))
            "tanh" -> fra(Math.tanh(d))
            "ln", "log" -> {
                if (x.signum() <= 0) throw Regnefeil("Ikke definert")
                val e = x.precision() - x.scale() - 1
                val m = x.movePointLeft(e).toDouble()
                fra(if (navn == "ln") Math.log(m) + e * Math.log(10.0) else Math.log10(m) + e)
            }
            "abs" -> x.abs()
            "√" -> if (x.signum() < 0) throw Regnefeil("Ikke definert") else rot(x)
            else -> fra(Math.cbrt(d))
        }
    }

    private fun rot(x: BigDecimal): BigDecimal {
        if (x.signum() == 0) return BigDecimal.ZERO
        val e = Math.floorDiv(x.precision() - x.scale(), 2)
        val m = x.movePointLeft(e * 2)
        var r = BigDecimal(Math.sqrt(m.toDouble()))
        repeat(3) { r = r.add(m.divide(r, MC)).divide(BigDecimal(2), MC) }
        val v = r.movePointRight(e)
        val rund = v.round(MathContext(30)).stripTrailingZeros()
        return if (rund.multiply(rund).compareTo(x) == 0) rund else v
    }

    private class Leser(tekst: String, private val grader: Boolean, private val svar: BigDecimal) {
        private val t = tekst.filter { !it.isWhitespace() }.replace('*', '×').replace('/', '÷').replace(':', '÷').replace('-', '−').replace('.', ',')
        private var i = 0
        private var dybde = 0

        fun alt(): BigDecimal {
            if (t.isEmpty()) throw Regnefeil("", true)
            val v = sum()
            if (i < t.length) throw Regnefeil(if (t[i] == ')') "En parentes for mye" else "Skjønner ikke «${t[i]}»")
            return v
        }

        private fun ta(s: String): Boolean {
            if (!t.startsWith(s, i)) return false
            i += s.length
            return true
        }

        private fun sum(): BigDecimal {
            if (++dybde > 200) throw Regnefeil("For mange parenteser")
            var v = ledd().first
            while (true) {
                val pluss = if (ta("+")) true else if (ta("−")) false else break
                val (h, prosent) = ledd()
                val b = if (prosent) v.multiply(h, MC) else h
                v = if (pluss) v.add(b, MC) else v.subtract(b, MC)
            }
            dybde--
            return v
        }

        private fun ledd(): Pair<BigDecimal, Boolean> {
            var (v, prosent) = fortegn()
            while (true) {
                v = when {
                    ta("×") -> v.multiply(fortegn().first, MC)
                    ta("÷") -> del(v, fortegn().first)
                    ta("mod") -> fortegn().first.let { b -> if (b.signum() == 0) throw Regnefeil("Kan ikke dele på null") else v.remainder(b, MC).let { r -> if (r.signum() != 0 && r.signum() != b.signum()) r.add(b, MC) else r } }
                    ta("C") -> utvalg(v, fortegn().first, false)
                    ta("P") -> utvalg(v, fortegn().first, true)
                    starter() -> v.multiply(potens().first, MC)
                    else -> return v to prosent
                }
                prosent = false
            }
        }

        private fun starter() = i < t.length && (t[i].isDigit() || t[i] in "(,πe" || t.startsWith("Svar", i) || FUNKSJONER.any { t.startsWith(it, i) })

        private fun fortegn(): Pair<BigDecimal, Boolean> {
            var minus = false
            while (true) if (ta("−")) minus = !minus else if (!ta("+")) break
            val (v, p) = potens()
            return (if (minus) v.negate() else v) to p
        }

        private fun potens(): Pair<BigDecimal, Boolean> {
            var v = atom()
            var prosent = false
            while (true) {
                if (ta("!")) v = fakultet(v)
                else if (ta("%")) {
                    v = v.movePointLeft(2)
                    prosent = true
                } else break
            }
            if (!ta("^")) return v to prosent
            return opphoyd(v, fortegn().first) to false
        }

        private fun atom(): BigDecimal {
            if (i >= t.length) throw Regnefeil("Mangler et tall", true)
            if (ta("(")) return sum().also { if (i < t.length && !ta(")")) throw Regnefeil("Skjønner ikke «${t[i]}»") }
            if (ta("Svar")) return svar
            FUNKSJONER.firstOrNull { t.startsWith(it, i) }?.let {
                i += it.length
                return funksjon(it, atom(), grader)
            }
            if (ta("π")) return PI
            if (ta("e")) return E
            val start = i
            while (i < t.length && t[i].isDigit()) i++
            if (i < t.length && t[i] == ',') {
                i++
                while (i < t.length && t[i].isDigit()) i++
            }
            if (i == start || t.substring(start, i) == ",") throw Regnefeil("Mangler et tall", i >= t.length)
            var tall = BigDecimal(t.substring(start, i).replace(',', '.').trimEnd('.').let { if (it.startsWith(".")) "0$it" else it })
            if (i < t.length && t[i] == 'E') {
                val e = Regex("E([−+]?)(\\d{1,5})").matchAt(t, i) ?: throw Regnefeil("Mangler et tall", true)
                i += e.value.length
                tall = tall.scaleByPowerOfTen(e.groupValues[2].toInt() * if (e.groupValues[1] == "−") -1 else 1)
            }
            return tall
        }
    }

    fun rund(v: BigDecimal, siffer: Int = 12): BigDecimal = v.round(MathContext(siffer, RoundingMode.HALF_UP)).stripTrailingZeros()

    fun vis(v: BigDecimal, grupper: Boolean = true): String {
        val r = rund(v)
        if (r.signum() == 0) return "0"
        val storrelse = r.precision() - r.scale() - 1
        val minus = if (r.signum() < 0) "−" else ""
        if (storrelse >= 15 || storrelse < -9) {
            val m = r.abs().unscaledValue().toString()
            return minus + m.take(1) + (if (m.length > 1) "," + m.drop(1) else "") + "E" + "$storrelse".replace('-', '−')
        }
        val (hel, des) = (r.abs().toPlainString() + ".").split(".")
        val h = if (grupper && hel.length > 4) hel.reversed().chunked(3).joinToString("\u00A0").reversed() else hel
        return minus + h + if (des.isEmpty()) "" else ",$des"
    }

    fun brok(v: BigDecimal): String? {
        val r = rund(v, 15)
        if (r.scale() <= 0 || r.abs() >= BigDecimal(1_000_000)) return null
        var x = r.abs().toDouble()
        val maal = x
        var (h1, h0) = 1L to 0L
        var (k1, k0) = 0L to 1L
        repeat(20) {
            val a = Math.floor(x).toLong()
            val h = a * h1 + h0
            val k = a * k1 + k0
            if (k > 10_000) return null
            h0 = h1; h1 = h; k0 = k1; k1 = k
            if (abs(maal - h.toDouble() / k) < 1e-11 * maxOf(1.0, maal)) return (if (r.signum() < 0) "−" else "") + "$h/$k"
            x = 1 / (x - a)
        }
        return null
    }

    fun former(v: BigDecimal): List<Pair<String, String>> {
        val r = rund(v)
        val hel = r.takeIf { it.scale() <= 0 && it.abs() < BigDecimal("1E15") }?.toBigIntegerExact()
        val fortegn = if (r.signum() < 0) "−" else ""
        return listOfNotNull(
            brok(v)?.let { "Brøk" to it },
            if (r.signum() != 0) "Prosent" to vis(v.movePointRight(2)) + " %" else null,
            hel?.let { "Heksadesimalt" to fortegn + it.abs().toString(16).uppercase() },
            hel?.takeIf { it.abs().bitLength() <= 32 }?.let { "Binært" to fortegn + it.abs().toString(2).reversed().chunked(4).joinToString("\u00A0").reversed() },
            if (v.precision() > 12) "Flere siffer" to v.round(MathContext(30)).stripTrailingZeros().let { if (abs(it.precision() - it.scale()) < 40) it.toPlainString() else it.toString() }.replace('.', ',').replace('-', '−') else null,
        )
    }
}
