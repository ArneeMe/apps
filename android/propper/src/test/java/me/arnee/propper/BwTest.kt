package me.arnee.propper

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class BwTest {
    private fun hex(s: String) = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun rammerSomSendes() {
        assertArrayEquals(hex("04 0B 12 01 03"), Bw.be(Bw.STOY, 0x01))
        assertArrayEquals(hex("07 0B 92 02 03 01 00 02"), Bw.sett(Bw.STOY, 0x02, 2))
        assertArrayEquals(hex("08 0B 92 17 04 02 00 D0 C4"), Bw.sett(0x04, 0x17, -60))
        assertArrayEquals(hex("04 0B 12 17 08"), Bw.be(Bw.BATTERI, 0x17))
    }

    @Test
    fun svarOgHendelser() {
        val svar = Bw.les(hex("0C 92 01 03 00 00 01 00 01"))!!
        assertEquals(3, svar.ns)
        assertEquals(1, svar.id)
        assertEquals(1, svar.verdi)
        val hendelse = Bw.les(hex("0D 92 01 03 01 00 02"))!!
        assertEquals(true, hendelse.hendelse)
        assertEquals(2, hendelse.verdi)
        assertEquals(8, Bw.les(hex("0C 12 17 04 08 00"))!!.feil)
        assertEquals(listOf(80, 75, 255), Bw.les(hex("0C 92 17 08 00 00 06 00 93 50 4B CC FF"))!!.verdi)
        assertEquals("Pi8", Bw.les(hex("0C 92 01 05 00 00 04 00 A3 50 69 38"))!!.verdi)
    }

    @Test
    fun moduser() {
        assertEquals(Modus.LYTT, Bw.modus(2, false))
        assertEquals(Modus.STOY, Bw.modus(3, true))
        assertEquals(1, Bw.verdi(Modus.AV, true))
    }

    @Test
    fun ekteSvarFraPi8() {
        val d = BwDriver()
        val t = Tilstand()
        d.motta(t, hex("0C 92 17 08 00 00 05 00 93 5D 60 CC FF"))
        assertEquals(93, t.venstre)
        assertEquals(96, t.hoyre)
        assertEquals(null, t.etui)
        d.motta(t, hex("0C 92 01 03 00 00 01 00 01"))
        assertEquals(Modus.STOY, t.modus)
        d.motta(t, hex("0D 92 01 03 01 00 02"))
        assertEquals(Modus.LYTT, t.modus)
        d.motta(t, hex("0C 92 01 05 00 00 09 00 A8 50 69 38 20 43 61 73 65"))
        assertEquals(true, t.annenEnhet)
        assertEquals(false, d.passerAnnonse("LE_BWCC", emptyList()))
        assertEquals(false, d.passerAnnonse("B&W_DB4S", emptyList()))
    }
}
