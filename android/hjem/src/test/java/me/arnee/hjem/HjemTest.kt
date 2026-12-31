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
        assertEquals(listOf(Klaer.NATT, Klaer.MAI, Klaer.MAI, Klaer.NATT), listOf(6.0, 7.0, 22.0, 23.0).map { k(it, Slag.REGN, 5, 5, 17) })
        assertEquals(listOf(Klaer.NATT, Klaer.FEST, Klaer.FEST), listOf(0.5, 11.0, 23.5).map { k(it, Slag.REGN, 1, 12, 31) })
        assertEquals(Klaer.FEST, k(23.5, Slag.SKYET, 0, 12, 31))
        assertEquals(Klaer.FEST, k(0.5, Slag.SKYET, 0, 1, 1))
        assertEquals(Klaer.NATT, k(3.0, Slag.SKYET, 0, 1, 1))
    }

    private fun s(vararg p: Int): Strek = p.toList().chunked(2).map { it[0].toFloat() to it[1].toFloat() }

    private val bokstav = Bokstav(java.io.File("src/main/res/raw/bokstaver.bin").inputStream())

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
        haand.forEach { (b, q) -> assertEquals(b, bokstav.gjett(bokstav.sjanser(q))) }
        assertTrue(bokstav.sjanser(listOf(s(5, 5))).all { it.isFinite() })
    }

    private val apper = listOf("Signal", "Slack", "Snapchat", "Spotify", "Signering", "Proton Mail", "Proton Pass", "NRK", "NRK Radio", "Kalkulator", "Vivaldi", "Claude", "Klokke", "Åpne", "1Password", "Avganger", "Kamera", "Kart", "Innstillinger", "Lichess", "Posten", "Notion", "Meldinger", "Telefon", "FINN", "Discord", "YouTube", "Entur", "Handelsbanken")

    private fun skriv(ord: String, steg: Int) = ord.flatMapIndexed { i, c -> haand.getValue(c).map { q -> q.map { it.first + i * steg to it.second + i * 9 } } }

    private fun pauser(ord: String) = ord.flatMap { c -> haand.getValue(c).indices.map { if (it == 0) 400L else 180L } }

    private fun treff(l: Bokstav.Lesing) = apper.zip(l.kostnader).sortedBy { it.second }

    @Test
    fun helOrdFinnerAppen() {
        val ord = mapOf("SLA" to "Slack", "SPO" to "Spotify", "VIV" to "Vivaldi", "KAL" to "Kalkulator", "KLO" to "Klokke", "MAI" to "Proton Mail", "CLA" to "Claude", "SNA" to "Snapchat", "KAM" to "Kamera", "LIC" to "Lichess", "POS" to "Posten", "INN" to "Innstillinger", "SPOI" to "Spotify")
        for (steg in listOf(190, 0)) ord.forEach { (o, app) ->
            val t = treff(bokstav.les(skriv(o, steg), apper, pauser(o)))
            assertEquals("$o med $steg mellom", app, t[0].first)
            assertTrue("$o med $steg mellom: $t", t[1].second - t[0].second > 1.0)
        }
        assertEquals("SPO", bokstav.les(skriv("SPO", 190), apper).bokstaver)
    }

    @Test
    fun usikkerNaarFlerePasser() {
        val t = treff(bokstav.les(skriv("P", 0), apper))
        assertTrue(t[1].second - t[0].second < 1.6)
        val s = treff(bokstav.les(skriv("S", 0), apper))
        assertEquals(setOf("Signal", "Slack", "Snapchat", "Spotify", "Signering"), s.take(5).map { it.first }.toSet())
        assertTrue(s[1].second - s[0].second < 1.6)
        assertEquals(apper.size, bokstav.les(emptyList(), apper).kostnader.size)
        assertEquals("", bokstav.les(skriv("S", 0), emptyList()).bokstaver)
    }

    @Test
    fun widgetdelerKjennesIgjen() {
        val hvit = -1
        val svart = 0xFF shl 24
        val gronn = svart or 0x1DB954
        assertEquals(Bilde.TOMT, WaddleWidget.slag(IntArray(576)))
        assertEquals(Bilde.IKON, WaddleWidget.slag(IntArray(576) { if (it % 4 == 0) hvit else 0 }))
        assertEquals(Bilde.FLATE, WaddleWidget.slag(IntArray(576) { hvit }))
        assertEquals(Bilde.MOTIV, WaddleWidget.slag(IntArray(576) { if (it % 24 in 6..12) svart else gronn }))
        assertEquals(Bilde.MOTIV, WaddleWidget.slag(IntArray(576) { svart or (it * 7919 and 0xFFFFFF) }))
        assertEquals(listOf(false, false, true, true, false), listOf(hvit, svart, svart or 0xB3B3B3 - 0x202020, 0x80 shl 24, gronn).map { WaddleWidget.dempet(it) })
    }

    @Test
    fun vaeretFramover() {
        val t = 3_600_000L
        val p = (0L..12L).map { Punkt(it * t, Vaer(Slag.KLART, it.toInt(), 1)) }
        assertEquals(listOf(5, 8, 11), Met.framover(p, 2 * t + 100).map { it.second.grader })
        assertEquals(emptyList<Any>(), Met.framover(emptyList(), 0))
    }

    @Test
    fun snorasRekkefolge() {
        assertEquals(listOf("b", "a", "c"), Rekke.ordne(listOf("b", "borte", "a"), listOf("a", "b", "c")))
        assertEquals(listOf("c", "borte", "a", "b"), Rekke.flett(listOf("a", "borte", "b"), listOf("c", "a", "b")))
        assertEquals(listOf("x", "y"), Rekke.flett(emptyList(), listOf("x", "y")))
    }

    @Test
    fun vekkerenVisesOmKveldenOgNatta() {
        fun v(naa: Long, alarm: Long?) = Vekker.tekst(naa, alarm, ZoneOffset.UTC)
        val sju = tid(12, 30, 7)
        assertEquals(listOf(null, null, "07:00, om 12 t", "07:00, om 8 t 20 min", "07:00, om 45 min", "07:00, om 1 min", null), listOf(tid(12, 29, 12), tid(12, 29, 18, 59), tid(12, 29, 19), tid(12, 29, 22, 40), tid(12, 30, 6, 15), sju - 5_000, sju).map { v(it, sju) })
        assertNull(v(tid(12, 29, 22), null))
        assertNull(v(tid(12, 29, 22), tid(12, 31, 7)))
        assertNull(v(tid(12, 30, 7, 1), tid(12, 31, 7)))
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
