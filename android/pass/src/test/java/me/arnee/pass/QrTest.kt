package me.arnee.pass

import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrTest {
    private fun les(fil: String, ekstra: Int = 0): String? {
        val bilde = ImageIO.read(javaClass.getResourceAsStream("/qr/$fil")!!)
        val b = bilde.width
        val h = bilde.height
        val rad = b + ekstra
        val lys = ByteArray(rad * h)
        for (y in 0 until h) for (x in 0 until b) {
            val p = bilde.getRGB(x, y)
            lys[y * rad + x] = (((p shr 16 and 0xFF) * 77 + (p shr 8 and 0xFF) * 150 + (p and 0xFF) * 29) shr 8).toByte()
        }
        Qr.les(lys, b, h, rad)
        val start = System.nanoTime()
        val tekst = Qr.les(lys, b, h, rad)
        println("$fil ${b}x$h ${(System.nanoTime() - start) / 1_000_000} ms")
        return tekst
    }

    private fun sjekk(fil: String, ekstra: Int = 0) {
        val fasit = javaClass.getResource("/qr/${fil.substringBeforeLast('.')}.txt")!!.readText()
        assertEquals(fasit, les(fil, ekstra))
    }

    @Test fun ren() = sjekk("ren.png")
    @Test fun blandetModusOgUtf8() = sjekk("blandet_h.jpg")
    @Test fun radMedEkstraBytes() = sjekk("zk_m_rett.jpg", ekstra = 64)
    @Test fun tilt() = sjekk("zk_l_tilt.jpg")
    @Test fun tiltAnnenVei() = sjekk("zk_l_tilt2.jpg")
    @Test fun skraOgSkjevtLys() = sjekk("zk_m_skra.jpg")
    @Test fun liten() = sjekk("zk_m_liten.jpg")
    @Test fun morkSide() = sjekk("zk_l_mork.jpg")
    @Test fun invertert() = sjekk("zk_m_invers.jpg")
    @Test fun fullHd() = sjekk("zk_l_hd.jpg")
    @Test fun glansOgLavKontrast() = sjekk("zk_q_glans.jpg")

    @Test
    fun ingenKode() {
        assertNull(les("ingen.jpg"))
    }
}
