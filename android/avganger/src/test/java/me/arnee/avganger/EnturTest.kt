package me.arnee.avganger

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnturTest {
    private fun kall(linje: String, mot: String, minutt: Int, forsinket: Int = 0, ekstra: String = "\"cancellation\":false,\"situations\":[]") =
        """{"expectedDepartureTime":"2026-12-27T13:${"%02d".format(minutt + forsinket)}:00+01:00","aimedDepartureTime":"2026-12-27T13:${"%02d".format(minutt)}:00+01:00","realtime":true,"quay":{"publicCode":"P"},"destinationDisplay":{"frontText":"$mot"},"serviceJourney":{"line":{"publicCode":"$linje","transportMode":"rail"}},$ekstra}"""

    private fun les(neste: List<String>, linjer: List<String>) = Entur.les(JSONObject("""{"neste":$neste,"linjer":$linjer}"""))

    @Test
    fun slarSammenUtenDubletter() {
        val a = les(listOf(kall("1", "A", 5), kall("2", "B", 3)), listOf(kall("1", "A", 5), kall("1", "A", 20)))
        assertEquals(listOf("2" to 0, "1" to 0, "1" to 0), a.map { it.linje to it.forsinket })
        assertEquals("P", a[0].plattform)
        assertTrue(a[0].tog)
    }

    @Test
    fun treNestePerLinjeOgRetning() {
        val a = les(emptyList(), listOf(1, 2, 3, 4).map { kall("1", "A", it) } + kall("1", "B", 2) + kall("2", "A", 9))
        assertEquals(listOf(3, 1, 1), Entur.linjer(a).map { it.size })
        assertEquals(listOf("A", "B", "A"), Entur.linjer(a).map { it[0].mot })
    }

    @Test
    fun innstiltOgAvvik() {
        val innstilt = """"cancellation":true,"situations":[{"summary":[{"language":"en","value":"Strike"},{"language":"no","value":"Streik"}]}]"""
        val a = les(listOf(kall("1", "A", 5, ekstra = innstilt), kall("1", "A", 9, 4)), emptyList())
        assertTrue(a[0].innstilt)
        assertEquals(listOf("Streik"), a[0].avvik)
        assertEquals(4, a[1].forsinket)
        assertEquals(1, Entur.linjer(a).single().size)
    }

    @Test
    fun talerManglendePlattform() {
        val a = les(listOf(kall("1", "A", 5).replace("""{"publicCode":"P"}""", """{"publicCode":null}""")), emptyList())
        assertEquals("", a[0].plattform)
    }
}
