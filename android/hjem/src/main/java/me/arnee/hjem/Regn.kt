package me.arnee.hjem

import java.math.BigDecimal
import java.math.MathContext

object Regn {
    fun ut(tekst: String): String? {
        val s = tekst.filter { !it.isWhitespace() }.replace(',', '.').replace('×', '*').replace('÷', '/').replace(':', '/').replace('−', '-')
        if (s.length > 100 || !Regex("[-+*/().\\d]+").matches(s) || !Regex("\\d\\)*[-+*/]").containsMatchIn(s)) return null
        return try {
            Leser(s).alt().round(MathContext(12)).stripTrailingZeros().toPlainString().takeIf { it.length < 25 }?.replace('.', ',')?.replace('-', '−')
        } catch (e: ArithmeticException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    private class Leser(private val s: String) {
        private var i = 0

        fun alt() = sum().also { require(i == s.length) }

        private fun tegn() = s.getOrNull(i)

        private fun sum(): BigDecimal {
            var v = ledd()
            while (tegn() == '+' || tegn() == '-') v = if (s[i++] == '+') v + ledd() else v - ledd()
            return v
        }

        private fun ledd(): BigDecimal {
            var v = tall()
            while (tegn() == '*' || tegn() == '/') v = if (s[i++] == '*') v * tall() else v.divide(tall(), MathContext.DECIMAL64)
            return v
        }

        private fun tall(): BigDecimal {
            if (tegn() == '-') {
                i++
                return tall().negate()
            }
            if (tegn() == '(') {
                i++
                return sum().also { require(tegn() == ')'); i++ }
            }
            val fra = i
            while (tegn()?.let { it.isDigit() || it == '.' } == true) i++
            require(i > fra)
            return BigDecimal(s.substring(fra, i))
        }
    }
}
