package me.arnee.kamera

import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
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

    private fun medKilde(gjor: (Kilde, File) -> Unit) {
        val fil = File.createTempFile("klipp", null)
        val k = Kilde(fil)
        try {
            gjor(k, fil)
        } finally {
            k.close()
            fil.delete()
        }
    }

    @Test
    fun leserMensKlippetLastesNed() = medKilde { k, fil ->
        val trad = Executors.newSingleThreadExecutor()
        val b = ByteArray(10)
        val venter = trad.submit(Callable { k.readAt(4, b, 0, 10) })
        fil.writeBytes(byteArrayOf(1, 2, 3))
        k.framdrift(3, 8)
        Thread.sleep(50)
        assertFalse(venter.isDone)
        assertEquals(8L, k.size)
        fil.appendBytes(byteArrayOf(4, 5, 6, 7, 8))
        k.framdrift(8, 8)
        assertEquals(4, venter.get(2, TimeUnit.SECONDS))
        assertArrayEquals(byteArrayOf(5, 6, 7, 8), b.copyOf(4))
        k.slutt(null)
        assertTrue(k.hel)
        assertEquals(-1, k.readAt(8, b, 0, 1))
        trad.shutdown()
    }

    @Test
    fun lukkingOgFeilVekkerLeseren() {
        listOf<(Kilde) -> Unit>({ it.close() }, { it.slutt(Feil.kontakt()) }).forEach { stopp ->
            medKilde { k, _ ->
                val trad = Executors.newSingleThreadExecutor()
                val venter = trad.submit(Callable { assertThrows(IOException::class.java) { k.readAt(0, ByteArray(1), 0, 1) } })
                Thread.sleep(50)
                stopp(k)
                venter.get(2, TimeUnit.SECONDS)
                trad.shutdown()
            }
        }
    }
}
