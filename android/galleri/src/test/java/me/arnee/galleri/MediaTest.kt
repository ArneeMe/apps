package me.arnee.galleri

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaTest {
    private val oslo = ZoneId.of("Europe/Oslo")

    @Test
    fun visning() {
        assertEquals("0:07", Media.varighet(7_900))
        assertEquals("12:05", Media.varighet(725_000))
        assertEquals("1:01:01", Media.varighet(3_661_000))
        assertEquals("1 kB", Media.storrelse(20))
        assertEquals("3,4 MB", Media.storrelse(3_400_000))
        assertEquals("2,0 GB", Media.storrelse(2_000_000_000))
        assertEquals("5. mars 2026 kl. 09:07", Media.dato(LocalDateTime.of(2026, 3, 5, 9, 7).atZone(oslo).toInstant().toEpochMilli(), oslo))
    }

    @Test
    fun tomListe() {
        assertEquals(emptyList<Rad>(), Media.rader(emptyList(), oslo, LocalDate.of(2026, 12, 27)))
    }
}
