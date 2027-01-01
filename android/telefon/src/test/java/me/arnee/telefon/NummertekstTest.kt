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
}
