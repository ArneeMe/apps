package me.arnee.kamera

import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistorikkTest {
    private val dag = LocalDate.of(2026, 12, 24)
    private val a = Klipp("a", dag.atTime(1, 0, 0), dag.atTime(1, 0, 30), 0)
    private val b = Klipp("b", dag.atTime(2, 0, 0), dag.atTime(2, 1, 0), 0)
    private val alle = listOf(b, a)

    private fun finn(s: Int) = Dagslinje.finn(dag, alle, s)!!.let { it.klipp.navn to it.inni }

    @Test
    fun finnerKlippPaaTidslinjen() {
        assertEquals("a" to 10, finn(3610))
        assertEquals("b" to 0, finn(3700))
        assertEquals("a" to 0, finn(0))
        assertEquals("b" to 0, finn(80000))
        assertNull(Dagslinje.finn(dag, emptyList(), 0))
    }

    @Test
    fun forrigeOgNesteErEtterTid() {
        assertEquals(b, Dagslinje.nabo(alle, a, 1))
        assertEquals(a, Dagslinje.nabo(alle, b, -1))
        assertNull(Dagslinje.nabo(alle, b, 1))
        assertNull(Dagslinje.nabo(alle, null, 1))
    }

    @Test
    fun skriverTid() {
        assertEquals("0:05", Dagslinje.tid(5999))
        assertEquals("1:01:01", Dagslinje.tid(3_661_000))
    }

    private fun tilstand(b: ByteArray): Mp4.Tilstand {
        val fil = File.createTempFile("klipp", null)
        try {
            fil.writeBytes(b)
            return Mp4.sjekk(fil)
        } finally {
            fil.delete()
        }
    }

    @Test
    fun kjennerIgjenHeleOgOdelagteKlipp() {
        val hel = FalsktKamera.mp4(5000)
        val indeksSist = FalsktKamera.boks("ftyp", 16) + FalsktKamera.boks("mdat", 5000) + FalsktKamera.boks("moov", 900)
        assertEquals(Mp4.Tilstand.HEL, tilstand(hel))
        assertEquals(Mp4.Tilstand.HEL, tilstand(hel + ByteArray(100)))
        assertEquals(Mp4.Tilstand.HEL, tilstand(indeksSist))
        assertEquals(Mp4.Tilstand.AVKORTET, tilstand(hel.copyOf(3000)))
        assertEquals(Mp4.Tilstand.UTEN_INDEKS, tilstand(indeksSist.copyOf(5500)))
        assertEquals(Mp4.Tilstand.UKJENT, tilstand("FLV-fil som ikke er mp4".toByteArray()))
        assertEquals(Mp4.Tilstand.TOM, tilstand(ByteArray(0)))
    }

    @Test
    fun lagredeOpptakTaalerLagringOgLesing() {
        val l = Lagret(Klipp("Mp4Record/a b.mp4", dag.atTime(1, 0), dag.atTime(1, 1, 5), 42), "content://media/1", true)
        assertEquals(l, Lagret.les(org.json.JSONObject(l.json().toString())))
    }
}
