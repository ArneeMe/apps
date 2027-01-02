package me.arnee.telefon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NummertekstTest {
    @Test
    fun finnerNummeret() {
        val prov = mapOf(
            "41234567" to "41234567",
            " 412 34 567\n" to "41234567",
            "+47 412 34 567" to "+4741234567",
            "0047 41234567" to "+4741234567",
            "tel:+4722334455" to "+4722334455",
            "Ring meg på 22 33 44 55, helst før 16" to "22334455",
            "Kari: (+47) 412-34-567" to "+4741234567",
            "+46 (0)70-123 45 67" to "+46701234567",
            "12.05.2026 41234567" to "41234567",
            "Ordre 4711\nTlf 41 23 45 67" to "41234567",
            "02800" to "02800",
            "*#06#" to "*#06#",
            "113" to "113",
        )
        assertEquals(prov, prov.keys.associateWith { Nummertekst.finn(it) })
        listOf("", "hei", "nr 7").forEach { assertNull(it, Nummertekst.finn(it)) }
    }

    @Test
    fun foreslaarKontakter() {
        val k = listOf(Kontakt("Kari Nordmann", "+47 412 34 567", ""), Kontakt("Øyvind Ås", "22334455", ""), Kontakt("Ola Larsen", "55274000", ""), Kontakt("Gammel Karl", "99887766", "", arkivert = true))
        fun f(t: String) = Forslag.finn(t, k).map { it.navn }
        assertEquals("69846327", Forslag.sifre("Øyvindås"))
        assertEquals(listOf("Kari Nordmann", "Ola Larsen", "Gammel Karl"), f("527"))
        assertEquals(listOf("Øyvind Ås"), f("698"))
        assertEquals(listOf("Kari Nordmann"), f("4123"))
        assertEquals(listOf("Øyvind Ås"), f("3445"))
        assertEquals(emptyList<String>(), f("5") + f("*527"))
    }
}
