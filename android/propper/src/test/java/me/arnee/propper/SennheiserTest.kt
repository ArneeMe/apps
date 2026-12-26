package me.arnee.propper

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class SennheiserTest {
    private fun hex(s: String) = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun rammer() {
        assertArrayEquals(hex("FF 03 00 00 04 95 06 03"), Gaia.ramme(0x0603))
        assertArrayEquals(hex("FF 03 00 01 04 95 1A 04 01"), Gaia.ramme(0x1A04, 1))
        assertArrayEquals(hex("FF 03 00 03 04 95 16 00 01 03 09"), Gaia.ramme(0x1600, 1, 3, 9))
    }

    @Test
    fun delerStrommen() {
        val b = ByteArrayOutputStream()
        b.write(hex("00 FF 03 00 03 04 95 07 03 50 50 3C FF 04 00 01 04 95"))
        val rammer = Gaia.del(b)
        assertEquals(1, rammer.size)
        b.write(hex("1A 85 01"))
        assertEquals(1, Gaia.del(b).size)
    }

    @Test
    fun lesTilstand() {
        val d = SennheiserDriver()
        val t = Tilstand()
        d.motta(t, hex("FF 03 00 03 04 95 07 03 50 FF 3C"))
        assertEquals(80, t.venstre)
        assertEquals(null, t.hoyre)
        assertEquals(60, t.etui)
        d.motta(t, hex("FF 04 00 01 04 95 1A 85 01"))
        assertEquals(Modus.STOY, t.modus)
        d.motta(t, hex("FF 03 00 01 04 95 19 05 01"))
        assertEquals(Modus.LYTT, t.modus)
        d.motta(t, hex("FF 03 00 03 04 95 17 01 01 03 09"))
        assertEquals(9, t.knapper[Side.VENSTRE to Trykk.TRE])
        assertEquals(true, d.passer("MOMENTUM TW 3"))
    }
}
