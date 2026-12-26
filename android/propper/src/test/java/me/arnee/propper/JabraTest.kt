package me.arnee.propper

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Test

class JabraTest {
    private fun hex(s: String) = s.split(" ").map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun rammer() {
        val r = Gnp.skriv(0x13, 0xBE, 0x01, 0x02)
        assertEquals(listOf(0x04, 0x09), r.take(2).map { it.toInt() })
        assertEquals(0x88, r[3].toInt() and 0xFF)
        assertEquals(0x49, Gnp.les(0x13, 0x9A, 0, 1, 2)[3].toInt() and 0xFF)
        assertEquals(0x46, Gnp.les(0x12, 0x02)[3].toInt() and 0xFF)
    }

    @Test
    fun delerStrommen() {
        val b = ByteArrayOutputStream()
        b.write(hex("09 04 6C CA FF 04 09 6C 88 13 09 04 00 09 0D 4C 09 01"))
        assertEquals(1, Gnp.del(b).size)
        b.write(hex("02"))
        assertEquals(1, Gnp.del(b).size)
    }

    @Test
    fun lesTilstand() {
        val d = JabraDriver()
        val t = Tilstand()
        d.motta(t, hex("09 04 05 C7 13 BE 04"))
        assertEquals(Modus.STOY, t.modus)
        d.motta(t, hex("09 04 06 CE 12 02 A4 64 0F BA 01 15 00 64"))
        assertEquals(100, t.samlet)
        assertEquals(100, t.etui)
        d.motta(t, hex("09 04 07 D1 12 02 A4 53 0F 8E 02 15 00 57 05 00 64"))
        assertEquals(100, t.venstre)
        assertEquals(83, t.hoyre)
        d.motta(t, hex("09 04 08 CA 13 9A 00 00 00 05"))
        assertEquals(5, t.knapper[Side.VENSTRE to Trykk.EN])
        assertEquals(true, d.passer("Jabra Elite Active 75t"))
    }
}
