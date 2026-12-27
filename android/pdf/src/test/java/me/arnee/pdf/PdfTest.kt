package me.arnee.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfTest {
    private val o = Oppsett(listOf(100 to 200, 200 to 100, 100 to 100), 100f, 10f)

    @Test
    fun plasserer() {
        assertEquals(listOf(200f, 50f, 100f), o.hoyder)
        assertEquals(listOf(0f, 210f, 270f), o.topper.toList())
        assertEquals(370f, o.hoyde)
    }

    @Test
    fun finnerSide() {
        assertEquals(listOf(0, 0, 0, 1, 1, 2, 2), listOf(-50f, 0f, 205f, 210f, 269f, 270f, 9000f).map { o.side(it) })
        assertEquals(0..1, o.synlige(100f, 220f))
        assertTrue(Oppsett(emptyList(), 100f, 10f).synlige(0f, 10f).isEmpty())
    }

    @Test
    fun nylige() {
        val l = listOf(Nylig("content://a", "Å \"b\".pdf", 3, 0.5f, 12))
        assertEquals(l, Nylige.fraJson(Nylige.tilJson(l)))
        assertEquals(emptyList<Nylig>(), Nylige.fraJson("rot"))
    }
}
