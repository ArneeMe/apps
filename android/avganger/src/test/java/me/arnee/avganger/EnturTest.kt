package me.arnee.avganger

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnturTest {
    private fun kall(linje: String, mot: String, minutt: Int, forsinket: Int = 0, ekstra: String = "\"cancellation\":false,\"situations\":[]") =
        """{"expectedDepartureTime":"2026-12-27T13:${"%02d".format(minutt + forsinket)}:00+01:00","aimedDepartureTime":"2026-12-27T13:${"%02d".format(minutt)}:00+01:00","realtime":true,"quay":{"publicCode":"P"},"destinationDisplay":{"frontText":"$mot"},"serviceJourney":{"line":{"publicCode":"$linje","transportMode":"rail"}},$ekstra}"""

    private fun les(vararg kall: String) = Entur.les(JSONObject("""{"estimatedCalls":[${kall.joinToString(",")}]}"""))

    @Test
    fun sorteresEtterForventetTid() {
        val a = les(kall("1", "A", 5, 4), kall("2", "B", 7))
        assertEquals(listOf("2" to 0, "1" to 4), a.map { it.linje to it.forsinket })
        assertEquals("P", a[0].plattform)
        assertTrue(a[0].tog)
    }

    @Test
    fun innstiltOgAvvik() {
        val innstilt = """"cancellation":true,"situations":[{"summary":[{"language":"en","value":"Strike"},{"language":"no","value":"Streik"}]}]"""
        val a = les(kall("1", "A", 5, ekstra = innstilt), kall("1", "A", 9, 4))
        assertTrue(a[0].innstilt)
        assertEquals(listOf("Streik"), a[0].avvik)
        assertEquals(4, a[1].forsinket)
    }

    @Test
    fun talerManglendePlattform() {
        val a = les(kall("1", "A", 5).replace("""{"publicCode":"P"}""", """{"publicCode":null}"""))
        assertEquals("", a[0].plattform)
    }
}
