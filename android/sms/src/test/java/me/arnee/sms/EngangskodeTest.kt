package me.arnee.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EngangskodeTest {
    @Test
    fun finnerKoden() {
        val prov = mapOf(
            "Din kode er 123456. Ikke del den med noen." to "123456",
            "G-482913 is your Google verification code." to "482913",
            "Engangskode: 4821 (gyldig i 10 minutter)" to "4821",
            "Bruk 123 456 for å logge inn. Kode til Vipps." to "123456",
            "Your login code 90210, requested 12.05.2026 10:15" to "90210",
            "Koden din er 2024" to "2024",
        )
        assertEquals(prov, prov.keys.associateWith { Engangskode.finn(it) })
    }

    @Test
    fun finnerIkkeAndreTall() {
        listOf("Ring meg på 41234567", "Møte kl. 1415 i morgen", "Rabattkode SOMMER gir 2000 kr avslag", "Koden kommer i posten", "", "Pakken er klar. Hentekode på +4741234567").forEach { assertNull(it, Engangskode.finn(it)) }
    }

    @Test
    fun utdragRundtTreffet() {
        assertEquals("Hei du", Utdrag.rundt("Hei\n du", "du"))
        assertEquals("…ganske lang tekst med ordet banan i seg", Utdrag.rundt("Dette er en ganske lang tekst med ordet banan i seg", "banan"))
    }
}
