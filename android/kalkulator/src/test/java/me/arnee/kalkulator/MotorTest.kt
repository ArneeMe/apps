package me.arnee.kalkulator

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class MotorTest {
    private fun r(s: String, grader: Boolean = true, svar: String = "0") = Motor.vis(Motor.regn(s, grader, BigDecimal(svar)), false)

    private fun feil(s: String): Regnefeil {
        try {
            Motor.regn(s, true)
        } catch (e: Regnefeil) {
            return e
        }
        fail("$s ga ikke feil")
        throw IllegalStateException()
    }

    private fun sjekk(vararg par: Pair<String, String>) = par.forEach { (s, fasit) -> assertEquals(s, fasit, r(s)) }

    @Test
    fun rekkefolge() = sjekk(
        "2+3×4" to "14", "(2+3)×4" to "20", "2^3^2" to "512", "−2^2" to "−4", "(−2)^2" to "4", "2^−2" to "0,25", "10−4−3" to "3", "100÷10÷2" to "5", "2−−3" to "5",
        "2(3+4)" to "14", "3!×2" to "12", "√9+1" to "4", "2√16" to "8", "(1+2)(3+4)" to "21",
    )

    @Test
    fun nøyaktig() = sjekk("0,1+0,2" to "0,3", "1÷3×3" to "1", "√2^2" to "2", "√2×√2" to "2", "√(1E100)" to "1E50", "√0,0001" to "0,01", "10,5×2" to "21", "1000000×1000000" to "1000000000000")

    @Test
    fun prosent() = sjekk("50%" to "0,5", "200+10%" to "220", "200−25%" to "150", "200×10%" to "20", "100+10%+10%" to "121", "50%×2" to "1", "200+10%×50" to "205")

    @Test
    fun funksjoner() {
        sjekk(
            "sin(30)" to "0,5", "cos(60)" to "0,5", "tan(45)" to "1", "sin(180)" to "0", "sin(360000030)" to "0,5", "asin(1)" to "90", "atan(1)" to "45", "log(1000)" to "3", "ln(e)" to "1", "log(1E400)" to "400",
            "∛(−27)" to "−3", "abs(−5)" to "5", "5!" to "120", "0!" to "1", "5C2" to "10", "5P2" to "20", "52C5" to "2598960", "17mod5" to "2", "−1mod5" to "4", "27^(1÷3)" to "3", "sinh(0)" to "0", "2^0,5" to "1,41421356237",
        )
        assertEquals("0", r("sin(π)", false))
        assertEquals("1", r("sin(π÷2)", false))
        assertEquals("7", r("Svar+2", svar = "5"))
        assertEquals("10", r("2Svar", svar = "5"))
    }

    @Test
    fun feilmeldinger() {
        assertEquals("Kan ikke dele på null", feil("1÷0").message)
        assertEquals("Kan ikke dele på null", feil("0^−1").message)
        assertEquals("Ikke definert", feil("√(−1)").message)
        assertEquals("Ikke definert", feil("tan(90)").message)
        assertEquals("Ikke definert", feil("ln(0)").message)
        assertEquals("En parentes for mye", feil("2)").message)
        assertEquals("Fakultet trenger et helt tall", feil("2,5!").message)
        listOf("9^9^9^9", "99999!", "1+", "(", "2×", ",", "sin(", "×2", "2E", "(".repeat(5000)).forEach { feil(it) }
    }

    @Test
    fun manglendeSluttparentes() = sjekk("2×(3+4" to "14", "sin(30" to "0,5")

    @Test
    fun visning() {
        assertEquals("1\u00A0234\u00A0567,89", Motor.vis(BigDecimal("1234567.89")))
        assertEquals("1234", Motor.vis(BigDecimal("1234")))
        assertEquals("1,5E20", Motor.vis(BigDecimal("1.5E20")))
        assertEquals("−2E−12", Motor.vis(BigDecimal("-2E-12")))
        assertEquals("1E50", r("1E50"))
    }

    @Test
    fun former() {
        assertEquals("1/3", Motor.brok(Motor.regn("1÷3", true)))
        assertEquals("−22/7", Motor.brok(Motor.regn("−22÷7", true)))
        assertNull(Motor.brok(Motor.regn("π", true)))
        assertNull(Motor.brok(BigDecimal(5)))
        val f = Motor.former(BigDecimal(255)).toMap()
        assertEquals("FF", f["Heksadesimalt"])
        assertEquals("1111\u00A01111", f["Binært"])
    }
}
