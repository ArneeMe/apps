package me.arnee.kamera

import java.net.InetAddress
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RtspTest {
    private val lokal = InetAddress.getLoopbackAddress()

    private fun pakk(kodek: Kodek, pakker: List<ByteArray>): List<Bilde> {
        val ut = ArrayList<Bilde>()
        val p = Pakker(Sdp.les(FalsktKamera.sdp(kodek))!!) { ut += it }
        pakker.forEach { p.ta(it, it.size) }
        return ut
    }

    private fun sjekk(kodek: Kodek, bilder: List<Bilde>) {
        assertEquals(20, bilder.size)
        assertEquals(listOf(0, 10), bilder.indices.filter { bilder[it].nokkel })
        assertTrue(bilder.zipWithNext().all { (a, b) -> b.tid - a.tid == 100_000L })
        val uten = if (kodek == Kodek.H264) 7..8 else 32..34
        val ventet = FalsktKamera.naler(kodek).filter { FalsktKamera.type(kodek, it) !in uten }
            .map { Pakker.START + it }.reduce { a, b -> a + b }
        assertArrayEquals(ventet, bilder.map { it.data }.reduce { a, b -> a + b })
    }

    @Test
    fun spillerBeggeKodeker() {
        val falsk = FalsktKamera(video = mapOf("h265Preview_01_main" to Kodek.H265, "h264Preview_01_sub" to Kodek.H264))
        falsk.use {
            mapOf("h265Preview_01_main" to Kodek.H265, "h264Preview_01_sub" to Kodek.H264).forEach { (sti, kodek) ->
                val bilder = ArrayList<Bilde>()
                Rtsp(lokal, falsk.rtspPort, "admin", "hemmelig\"1").use { r ->
                    assertEquals(kodek, r.apne(sti))
                    assertEquals(Feil.Type.KONTAKT, assertThrows(Feil::class.java) { r.les { bilder += it } }.type)
                }
                sjekk(kodek, bilder)
            }
            assertTrue(falsk.spurt.none { "hemmelig" in it })
        }
    }

    @Test
    fun finnerStrommenSomVirker() {
        FalsktKamera(video = mapOf("Preview_01_autotrack" to Kodek.H265)).use { falsk ->
            val ny = { Rtsp(lokal, falsk.rtspPort, "admin", "hemmelig\"1") }
            assertEquals("Preview_01_autotrack", Kobling.finn(listOf("Preview_02_sub", "Preview_01_autotrack"), ny) { false })
            assertEquals(Feil.Type.STOTTES_IKKE, assertThrows(Feil::class.java) { Kobling.finn(listOf("finnes_ikke"), ny) { false } }.type)
        }
    }

    @Test
    fun feilPassord() {
        FalsktKamera(video = mapOf("a" to Kodek.H264)).use { falsk ->
            val r = Rtsp(lokal, falsk.rtspPort, "admin", "feil")
            assertEquals(Feil.Type.PASSORD, assertThrows(Feil::class.java) { r.apne("a") }.type)
            assertEquals(2, falsk.spurt.count { it.startsWith("DESCRIBE") })
        }
    }

    @Test
    fun venterPaaNokkelbildeEtterTap() {
        Kodek.entries.forEach { kodek ->
            val alle = FalsktKamera.rtp(kodek)
            val bilder = pakk(kodek, alle.filterIndexed { i, _ -> i != alle.size / 4 })
            assertTrue(bilder.size in 11..19)
            assertTrue(bilder.last { it.nokkel }.let { bilder.size - bilder.indexOf(it) } == 10)
        }
    }

    @Test
    fun samledePakker() {
        val sdp = Sdp.les(FalsktKamera.sdp(Kodek.H264))!!
        val idr = FalsktKamera.naler(Kodek.H264).first { FalsktKamera.type(Kodek.H264, it) == 5 }
        val kropp = (sdp.oppsett + listOf(idr)).fold(byteArrayOf(24)) { a, n -> a + byteArrayOf((n.size shr 8).toByte(), n.size.toByte()) + n }
        val rtp = byteArrayOf(0x80.toByte(), (96 or 0x80).toByte(), 0, 1, 0, 0, 0, 0, 0, 0, 0, 1) + kropp
        assertArrayEquals(Pakker.START + idr, pakk(Kodek.H264, listOf(rtp)).single().data)
    }

    @Test
    fun taalerSoppel() {
        val r = java.util.Random(1)
        Kodek.entries.forEach { kodek ->
            pakk(kodek, List(20_000) { ByteArray(r.nextInt(40)).also(r::nextBytes).also { b -> if (b.size > 1) { b[0] = (0x80 or r.nextInt(64)).toByte(); b[1] = 96 } } })
        }
    }

    @Test
    fun leserStorrelsen() {
        assertEquals(640 to 360, pakk(Kodek.H264, FalsktKamera.rtp(Kodek.H264)).first().oppsett.storrelse)
        assertEquals(640 to 362, pakk(Kodek.H265, FalsktKamera.rtp(Kodek.H265)).first().oppsett.storrelse)
    }

    @Test
    fun digestSomIRfc2617() {
        val d = Digest.les("Digest realm=\"testrealm@host.com\", nonce=\"dcd98b7102dd2f0e8b11d0f600bfb0c093\"")!!
        assertTrue("response=\"670fd8c2df070c60b045671b8b24ff02\"" in d.svar("GET", "/dir/index.html", "Mufasa", "Circle Of Life"))
    }
}
