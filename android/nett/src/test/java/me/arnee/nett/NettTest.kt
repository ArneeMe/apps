package me.arnee.nett

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NettTest {
    private fun nett(navn: String, kanal: Int, dbm: Int, band: Band = Band.TO, bredde: Int = 20, bssid: String = navn) =
        Kanaler.mhz(band, kanal).let { Wifi(navn, bssid, dbm, it, if (bredde == 80) it + 30 else it, bredde, "WPA2") }

    @Test
    fun kanaler() {
        val fasit = mapOf(2412 to 1, 2437 to 6, 2472 to 13, 2484 to 14, 5180 to 36, 5500 to 100, 5825 to 165, 5955 to 1, 6415 to 93)
        assertEquals(fasit, fasit.mapValues { Kanaler.kanal(it.key) })
        fasit.forEach { (mhz, kanal) -> assertEquals(mhz, Kanaler.mhz(Kanaler.band(mhz), kanal)) }
    }

    @Test
    fun finnerRoligsteKanal() {
        val alle = listOf(nett("a", 1, -50), nett("b", 6, -60), nett("c", 11, -85))
        assertEquals("kanal 11", Kanaler.roligst(Band.TO, alle, null).navn)
        assertEquals("kanal 1", Kanaler.roligst(Band.TO, alle, "a").navn)
        assertEquals("kanal 52 til 64", Kanaler.roligst(Band.FEM, listOf(nett("x", 36, -40, Band.FEM, 80)), null).navn)
    }

    @Test
    fun raad() {
        val alle = listOf(nett("mitt", 1, -40), nett("b", 1, -50), nett("c", 6, -60), nett("d", 11, -80))
        assertTrue(Kanaler.rad(Band.TO, alle, "mitt", "mitt").startsWith("Roligst her: kanal 11. Ruteren din står på 1."))
        assertEquals("Ruteren din står alt på en rolig kanal.", Kanaler.rad(Band.TO, alle.take(1), "mitt", "mitt"))
        assertEquals("Roligst her: kanal 11.", Kanaler.rad(Band.TO, alle, null, null))
    }

    @Test
    fun sikkerhet() {
        assertEquals("WPA3", Kanaler.sikkerhet("[RSN-SAE-CCMP][ESS]"))
        assertEquals("WPA2 og WPA3", Kanaler.sikkerhet("[WPA2-PSK-CCMP][RSN-PSK+SAE-CCMP][ESS]"))
        assertEquals("WPA2", Kanaler.sikkerhet("[WPA2-PSK-CCMP][ESS]"))
        assertEquals("åpent", Kanaler.sikkerhet("[ESS]"))
    }

    @Test
    fun dnsFramOgTilbake() {
        val q = Dns.sporsmal("192.168.1.20", 0x1234)
        val navn = byteArrayOf(3) + "nas".toByteArray() + byteArrayOf(4) + "lan1".toByteArray() + byteArrayOf(0)
        val svar = q.copyOf().also { it[2] = 0x81.toByte(); it[3] = 0x80.toByte(); it[7] = 1 } + byteArrayOf(0xC0.toByte(), 12, 0, 12, 0, 1, 0, 0, 0, 60, 0, navn.size.toByte()) + navn
        assertEquals("nas.lan1", Dns.svar(svar, 0x1234))
        assertNull(Dns.svar(svar, 1))
        assertNull(Dns.svar(svar.copyOf(svar.size - 6), 0x1234))
        assertNull(Dns.svar(q.copyOf().also { it[3] = 3 }, 0x1234))
        val lokke = q.copyOf().also { it[7] = 1 } + byteArrayOf(0xC0.toByte(), q.size.toByte())
        assertNull(Dns.svar(lokke, 0x1234))
    }

    @Test
    fun adresser() {
        val n = Enheter.naboer("192.168.1.50", 24)
        assertEquals(listOf("192.168.1.1", "192.168.1.254", "254"), listOf(n.first(), n.last(), "${n.size}"))
        assertEquals(254, Enheter.naboer("10.0.5.9", 16).size)
        assertEquals(emptyList<String>(), Enheter.naboer("10.0.0.1", 8))
    }

    @Test
    fun navnOgSlag() {
        assertEquals("Stue & kjøkken" to "Sonos One", Enheter.les("<root><device><friendlyName>Stue &amp; kjøkken</friendlyName><manufacturer>Sonos</manufacturer><modelName>One</modelName></device></root>"))
        assertEquals("Ruter", Slag.av(emptySet(), "", ruter = true, meg = false).second)
        assertEquals("Skriver", Slag.av(setOf("_ipp._tcp"), "", ruter = false, meg = false).second)
        assertEquals("TV", Slag.av(setOf("_googlecast._tcp"), "Chromecast", ruter = false, meg = false).second)
    }
}
