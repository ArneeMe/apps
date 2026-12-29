package me.arnee.hjem

import java.time.LocalDateTime
import java.time.ZoneOffset
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HjemTest {
    private fun tid(m: Int, d: Int, t: Int, min: Int = 0) = LocalDateTime.of(2026, m, d, t, min).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun solaIOslo() {
        assertEquals(6.8, Sol.hoyde(tid(12, 21, 11, 15), 59.91, 10.75), 0.6)
        assertEquals(53.5, Sol.hoyde(tid(6, 21, 11, 18), 59.91, 10.75), 0.6)
        assertTrue(Sol.hoyde(tid(12, 21, 23), 59.91, 10.75) < -45)
        assertEquals(0.0, Sol.hoyde(tid(3, 20, 5, 25), 59.91, 10.75), 2.0)
    }

    @Test
    fun vaerSlag() {
        assertEquals(listOf(Slag.KLART, Slag.KLART, Slag.SKYET, Slag.REGN, Slag.REGN, Slag.SNO, Slag.TAAKE, Slag.STORM), listOf("clearsky_day", "fair_night", "partlycloudy_day", "lightrainshowers_day", "sleet", "heavysnow", "fog", "rainandthunder").map { Met.slag(it, 3.0) })
        assertEquals(Slag.STORM, Met.slag("cloudy", 19.0))
    }

    @Test
    fun lesVarsel() {
        fun punkt(t: Int, neste: String) = """{"time":"2026-12-29T${"%02d".format(t)}:00:00Z","data":{"instant":{"details":{"air_temperature":-2.4,"wind_speed":3.6}}$neste}}"""
        val p = Met.les(JSONObject("""{"properties":{"timeseries":[${punkt(10, ""","next_1_hours":{"summary":{"symbol_code":"snow"}}""")},${punkt(11, ""","next_6_hours":{"summary":{"symbol_code":"rain"}}""")},${punkt(12, "")}]}}"""))
        assertEquals(listOf(Vaer(Slag.SNO, -2, 4), Vaer(Slag.REGN, -2, 4)), p.map { it.vaer })
        assertEquals(Slag.SNO, Met.ved(p, tid(12, 29, 10, 59)).slag)
        assertEquals(Slag.SNO, Met.ved(p, tid(12, 29, 1)).slag)
        assertEquals(Slag.REGN, Met.ved(p, tid(12, 30, 1)).slag)
        assertEquals(Met.UKJENT, Met.ved(emptyList(), 0))
    }

    @Test
    fun klaerEtterVaeret() {
        fun k(t: Double, s: Slag, g: Int, m: Int = 5, d: Int = 3, sol: Double = 20.0) = Garderobe.velg(m, d, t, Vaer(s, g, 2), sol)
        assertEquals(Klaer.NATT, k(2.0, Slag.REGN, 5))
        assertEquals(Klaer.REGN, k(12.0, Slag.STORM, 5))
        assertEquals(Klaer.SOL, k(12.0, Slag.KLART, 12))
        assertEquals(Klaer.LUE, k(12.0, Slag.KLART, 1))
        assertEquals(Klaer.LUE, k(12.0, Slag.SKYET, 8))
        assertEquals(Klaer.NISSE, k(12.0, Slag.SNO, -3, 12, 24))
        assertEquals(Klaer.FEST, k(23.5, Slag.SKYET, 0, 12, 31))
        assertEquals(Klaer.FEST, k(0.5, Slag.SKYET, 0, 1, 1))
        assertEquals(Klaer.NATT, k(3.0, Slag.SKYET, 0, 1, 1))
    }

    private fun s(vararg p: Int): Strek = p.toList().chunked(2).map { it[0].toFloat() to it[1].toFloat() }

    private val haand = mapOf(
        'S' to listOf(s(250, 330, 200, 310, 150, 340, 160, 385, 215, 410, 245, 445, 215, 485, 150, 475)),
        'V' to listOf(s(120, 320, 190, 470, 260, 325)),
        'N' to listOf(s(130, 470, 128, 320, 250, 470, 252, 322)),
        'K' to listOf(s(140, 320, 142, 470), s(230, 322, 145, 400, 235, 468)),
        'L' to listOf(s(150, 310, 152, 470, 250, 468)),
        'P' to listOf(s(150, 320, 150, 480), s(150, 320, 230, 330, 235, 380, 150, 400)),
        'M' to listOf(s(120, 470, 140, 320, 195, 420, 250, 320, 272, 470)),
        'I' to listOf(s(150, 310, 153, 470)),
        'A' to listOf(s(120, 470, 190, 315, 262, 472), s(150, 420, 235, 418)),
        'O' to listOf(s(200, 310, 140, 350, 130, 410, 170, 470, 230, 468, 268, 410, 250, 340, 205, 312)),
        'C' to listOf(s(250, 335, 190, 315, 140, 390, 190, 470, 250, 450)),
    )

    @Test
    fun bokstaver() {
        haand.forEach { (b, q) -> assertEquals(b, Bokstav.avstander(q).minByOrNull { it.value }!!.key) }
        assertTrue(Bokstav.avstander(listOf(s(5, 5))).isNotEmpty())
    }

    @Test
    fun treBokstaverFinnerAppen() {
        val apper = listOf("Signal", "Slack", "Snapchat", "Spotify", "Signering", "Proton Mail", "Proton Pass", "NRK", "NRK Radio", "Kalkulator", "Vivaldi", "Claude", "Klokke", "Åpne", "1Password")
        fun finn(ord: String) = ord.map { Bokstav.avstander(haand.getValue(it)) }.let { q -> apper.minByOrNull { Bokstav.kostnad(it, q) } }
        assertEquals(mapOf("SLA" to "Slack", "SPO" to "Spotify", "VIV" to "Vivaldi", "KAL" to "Kalkulator", "KLO" to "Klokke", "MAI" to "Proton Mail", "CLA" to "Claude", "SNA" to "Snapchat"), listOf("SLA", "SPO", "VIV", "KAL", "KLO", "MAI", "CLA", "SNA").associateWith { finn(it) })
        assertEquals("Vivaldi", finn("VIN"))
        assertTrue(Bokstav.kostnad("", listOf(Bokstav.avstander(haand.getValue('S')))) > .5)
    }

    @Test
    fun widgetFaarMorkBunnOgLysTekst() {
        val hvit = -1
        val svart = 0xFF shl 24
        val blaa = svart or 0x203060
        fun etter(lys: Double, p: IntArray) = WaddleWidget.toner(p).let { (a, b) -> a * lys + b }
        val lysWidget = IntArray(100) { if (it < 90) hvit else svart }
        assertEquals(listOf(0.0, 1.0), listOf(etter(1.0, lysWidget), etter(0.0, lysWidget)))
        val mork = IntArray(100) { if (it < 90) blaa else hvit }
        assertEquals(0.0, etter((0x20 * .3 + 0x30 * .59 + 0x60 * .11) / 255, mork), .01)
        assertEquals(1.0, etter(1.0, mork), .01)
        assertEquals(1.0, etter(0.0, IntArray(100) { if (it < 80) 0 else svart }), .01)
        assertEquals(1.0, etter(1.0, IntArray(100) { if (it < 80) 0 else hvit }), .01)
        assertEquals(1f to 0f, WaddleWidget.toner(IntArray(100)))
    }

    @Test
    fun vaeretFramover() {
        val t = 3_600_000L
        val p = (0L..12L).map { Punkt(it * t, Vaer(Slag.KLART, it.toInt(), 1)) }
        assertEquals(listOf(5, 8, 11), Met.framover(p, 2 * t + 100).map { it.second.grader })
        assertEquals(emptyList<Any>(), Met.framover(emptyList(), 0))
    }

    @Test
    fun regner() {
        assertEquals(mapOf("12*4+1,5" to "49,5", "2+3×4" to "14", "(2+3)*4" to "20", "1/4" to "0,25", "-2*3" to "−6"), listOf("12*4+1,5", "2+3×4", "(2+3)*4", "1/4", "-2*3").associateWith { Regn.ut(it) })
        listOf("", "signal", "1password", "12", "1/0", "2+", "(2", "2..3+1").forEach { assertNull(it, Regn.ut(it)) }
    }

    @Test
    fun brukLaerer() {
        val b = Bruk()
        repeat(5) { b.apnet("kveld", 21) }
        repeat(3) { b.apnet("morgen", 7) }
        assertEquals(listOf("kveld", "morgen"), b.mest(5))
        assertEquals("morgen", b.trolig(8, 1).single())
        assertEquals("kveld", Bruk.fra(b.til()).trolig(22, 1).single())
        assertEquals(emptyList<String>(), Bruk.fra("rot").mest(3))
    }
}
