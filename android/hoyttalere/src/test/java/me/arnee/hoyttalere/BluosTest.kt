package me.arnee.hoyttalere

import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Collections
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BluosTest {
    private fun server(svar: String, kode: String = "200 OK", prov: (String, List<String>) -> Unit) {
        val spurt = Collections.synchronizedList(ArrayList<String>())
        ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).use { s ->
            thread(isDaemon = true) {
                while (!s.isClosed) runCatching {
                    s.accept().use { k ->
                        val inn = k.getInputStream().bufferedReader()
                        spurt += inn.readLine().split(" ")[1]
                        while (inn.readLine().isNotEmpty()) Unit
                        val data = svar.toByteArray()
                        k.getOutputStream().write("HTTP/1.1 $kode\r\nContent-Length: ${data.size}\r\nConnection: close\r\n\r\n".toByteArray() + data)
                    }
                }
            }
            prov("127.0.0.1:${s.localPort}", spurt)
        }
    }

    @Test
    fun lesSpor() {
        val s = Bluos.lesStatus("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <status etag="4e266c9fbfba6d13d1a4d6ff4bd2e1e6"><album>Blå &amp; grønn</album><artist>Band</artist><canSeek>1</canSeek><db>-22.9</db>
            <image>/Artwork?service=Tidal&amp;songid=1</image><mute>0</mute><name>Sang</name><repeat>0</repeat><secs>19</secs><service>Tidal</service>
            <shuffle>1</shuffle><sleep></sleep><state>play</state><title1>Sang</title1><title2>Band</title2><title3>Blå &amp; grønn</title3><totlen>214</totlen><volume>31</volume></status>""".toByteArray())
        assertEquals(listOf("Sang", "Band", "Blå & grønn"), s.linjer)
        assertEquals("/Artwork?service=Tidal&songid=1", s.bilde)
        assertEquals(31, s.volum)
        assertEquals(19 to 214, s.sekunder to s.lengde)
        assertEquals(0, s.soving)
        assertTrue(s.spiller && s.stokk && s.kanSpole)
        assertEquals("/Skip", s.neste)
    }

    @Test
    fun radioHarBareKnapperHoyttalerenTilbyr() {
        val s = Bluos.lesStatus("""<status etag="1"><actions><action name="back"/><action name="skip" url="/Action?service=X&amp;skip=1"/><action name="ond" url="http://eksempel.no/"/></actions>
            <state>stream</state><streamUrl>TuneIn:s1</streamUrl><title1>NRK P2</title1><volume>-1</volume></status>""".toByteArray())
        assertTrue(s.spiller)
        assertNull(s.forrige)
        assertEquals("/Action?service=X&skip=1", s.neste)
        assertEquals(setOf("skip"), s.handlinger.keys)
        assertEquals(-1, s.volum)
    }

    @Test
    fun lesGruppe() {
        val leder = Bluos.lesSynk("""<SyncStatus brand="Bluesound" etag="2" group="Stue+1" icon="/i.png" id="192.168.1.10:11000" mac="90:56:82:00:00:01" modelName="NODE" name="Stue" volume="20" db="-30"><slave id="192.168.1.11" port="11000"/></SyncStatus>""".toByteArray(), "192.168.1.10:11000")
        assertEquals(listOf("192.168.1.11:11000"), leder.folgere)
        assertEquals("Bluesound NODE", leder.modell)
        assertNull(leder.leder)
        assertFalse(leder.dempet)
        val folger = Bluos.lesSynk("""<SyncStatus mac="90:56:82:00:00:02" name="Kjøkken" volume="0" muteVolume="12"><master port="11000">192.168.1.10</master></SyncStatus>""".toByteArray(), "192.168.1.11:11000")
        assertEquals("192.168.1.10:11000", folger.leder)
        assertTrue(folger.dempet)
    }

    @Test
    fun lesValg() {
        val f = Bluos.lesForvalg("""<presets prid="1"><preset id="3" name="NRK P2" url="TuneIn:s1"/></presets>""".toByteArray())
        assertEquals(listOf(Valg("NRK P2", "/Preset", "id" to "3")), f)
        val i = Bluos.lesInnganger("""<radiotime service="Capture"><item id="input0" text="TV" URL="Capture%3Ahw%3A2%2C0%2F1%2F25%2F2" image="/i.png"/></radiotime>""".toByteArray())
        assertEquals(listOf(Valg("TV", "/Play", "url" to "Capture:hw:2,0/1/25/2")), i)
    }

    @Test
    fun senderKommandoer() = server("<volume>25</volume>") { adresse, spurt ->
        Bluos.volum(adresse, 140)
        Bluos.demp(adresse, true)
        Bluos.leggTil(adresse, "192.168.1.11:11000")
        Bluos.hent(adresse, "/Play", "url" to "Capture:hw:2,0/1 +")
        Bluos.hent(adresse, "/Action?skip=1")
        assertEquals(
            listOf("/Volume?level=100&tell_slaves=0", "/Volume?mute=1&tell_slaves=0", "/AddSlave?slave=192.168.1.11&port=11000", "/Play?url=Capture%3Ahw%3A2%2C0%2F1%20%2B", "/Action?skip=1"),
            spurt,
        )
    }

    @Test
    fun venterMedEtag() = server("""<status etag="b"><state>pause</state></status>""") { adresse, spurt ->
        assertFalse(Bluos.status(adresse, "a b", 10).spiller)
        assertEquals(listOf("/Status?timeout=10&etag=a%20b"), spurt)
    }

    @Test
    fun feilBlirIOException() {
        server("borte", "404 Not Found") { adresse, _ -> assertThrows(IOException::class.java) { Bluos.synk(adresse) } }
        server("<html></html>") { adresse, _ -> assertThrows(IOException::class.java) { Bluos.synk(adresse) } }
        server("ikke xml") { adresse, _ -> assertThrows(IOException::class.java) { Bluos.synk(adresse) } }
    }

    @Test
    fun bareAdresserHjemme() {
        assertEquals("192.168.1.50:11000", Bluos.adresse(" http://192.168.1.50/ "))
        assertEquals("10.0.0.2:11010", Bluos.adresse("10.0.0.2:11010"))
        assertNull(Bluos.adresse("8.8.8.8"))
        assertNull(Bluos.adresse("192.168.1.500"))
        assertNull(Bluos.adresse("eksempel.no"))
    }

    @Test
    fun naboerINettet() {
        val n = Finn.naboer(byteArrayOf(192.toByte(), 168.toByte(), 1, 50), 24)
        assertEquals(253, n.size)
        assertEquals("192.168.1.1", n.first())
        assertEquals("192.168.1.254", n.last())
        assertEquals(253, Finn.naboer(byteArrayOf(10, 0, 5, 9), 16).size)
        assertEquals(5, Finn.naboer(byteArrayOf(10, 0, 0, 2), 29).size)
    }
}
