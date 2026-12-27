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

class SonosTest {
    private fun trygg(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun didl(innhold: String) = """<DIDL-Lite xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/" xmlns:r="urn:schemas-rinconnetworks-com:metadata-1-0/" xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/">$innhold</DIDL-Lite>"""

    private fun server(svar: Map<String, Map<String, String>>, prov: (String, List<String>) -> Unit) {
        val spurt = Collections.synchronizedList(ArrayList<String>())
        ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).use { s ->
            thread(isDaemon = true) {
                while (!s.isClosed) runCatching {
                    s.accept().use { k ->
                        val inn = k.getInputStream()
                        fun linje(): String = buildString {
                            while (true) {
                                val c = inn.read()
                                if (c < 0 || c == '\n'.code) break
                                if (c != '\r'.code) append(c.toChar())
                            }
                        }
                        linje()
                        var lengde = 0
                        var handling = ""
                        while (true) {
                            val l = linje()
                            if (l.isEmpty()) break
                            if (l.startsWith("Content-Length:", true)) lengde = l.substringAfter(":").trim().toInt()
                            if (l.startsWith("SOAPACTION:", true)) handling = l.substringAfter("#").trimEnd('"')
                        }
                        val kropp = String(inn.readNBytes(lengde))
                        val param = Regex("<(\\w+)>([^<]*)</").findAll(kropp).map { it.groupValues[1] + "=" + it.groupValues[2] }.filter { it != "InstanceID=0" && it != "Channel=Master" }
                        spurt += "$handling ${param.joinToString(" ")}".trim()
                        val felt = svar[handling]
                        val ut = """<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body><u:${handling}Response xmlns:u="x">${felt.orEmpty().entries.joinToString("") { (n, v) -> "<$n>${trygg(v)}</$n>" }}</u:${handling}Response></s:Body></s:Envelope>""".toByteArray()
                        k.getOutputStream().write("HTTP/1.1 ${if (felt == null) "500 Feil" else "200 OK"}\r\nContent-Length: ${ut.size}\r\nConnection: close\r\n\r\n".toByteArray() + ut)
                    }
                }
            }
            prov("127.0.0.1:${s.localPort}", spurt)
        }
    }

    private fun spor(uri: String, kilde: String, info: String, stasjon: String = "", ekstra: Map<String, Map<String, String>> = emptyMap()) = mapOf(
        "GetPositionInfo" to mapOf("TrackDuration" to "0:03:25", "TrackMetaData" to info, "TrackURI" to uri, "RelTime" to "0:01:05"),
        "GetVolume" to mapOf("CurrentVolume" to "18"), "GetMute" to mapOf("CurrentMute" to "1"),
        "GetTransportInfo" to mapOf("CurrentTransportState" to "PLAYING"),
        "GetMediaInfo" to mapOf("CurrentURI" to kilde, "CurrentURIMetaData" to stasjon),
        "GetTransportSettings" to mapOf("PlayMode" to "SHUFFLE_NOREPEAT"),
        "GetCurrentTransportActions" to mapOf("Actions" to "Set, Stop, Pause, Play, X_DLNA_SeekTime, Next, X_DLNA_SeekTrackNr"),
        "GetRemainingSleepTimerDuration" to mapOf("RemainingSleepTimerDuration" to "0:14:10"),
    ) + ekstra

    @Test
    fun lesSpor() = server(spor("x-sonos-spotify:1", "x-rincon-queue:RINCON_1#0", didl("""<item><upnp:albumArtURI>/getaa?s=1&amp;u=x</upnp:albumArtURI><dc:title>Sang &amp; dans</dc:title><dc:creator>Band</dc:creator><upnp:album>Plate</upnp:album></item>"""))) { adresse, _ ->
        val s = Sonos.status(adresse, null)
        assertEquals(listOf("Sang & dans", "Band", "Plate"), s.linjer)
        assertEquals("/getaa?s=1&u=x", s.bilde)
        assertEquals(listOf(65, 205, 18, 2, 15), listOf(s.sekunder, s.lengde, s.volum, s.gjenta, s.soving))
        assertTrue(s.spiller && s.dempet && s.stokk && s.kanSpole && s.kanBlande)
        assertEquals("Next", s.neste)
        assertNull(s.forrige)
    }

    @Test
    fun lesRadio() = server(
        spor(
            "x-sonosapi-stream:s1", "x-sonosapi-stream:s1?sid=254", didl("""<item><r:streamContent>TYPE=SNG|TITLE Sang|ARTIST Band|ALBUM</r:streamContent><dc:title>s1?sid=254</dc:title></item>"""),
            didl("<item><dc:title>NRK P2</dc:title></item>"), mapOf("GetPositionInfo" to mapOf("TrackDuration" to "NOT_IMPLEMENTED", "TrackMetaData" to didl("""<item><r:streamContent>TYPE=SNG|TITLE Sang|ARTIST Band|ALBUM</r:streamContent><dc:title>s1?sid=254</dc:title></item>"""), "TrackURI" to "x-sonosapi-stream:s1", "RelTime" to "0:00:09")),
        ),
    ) { adresse, _ ->
        val s = Sonos.status(adresse, null)
        assertEquals(listOf("NRK P2", "Sang – Band"), s.linjer)
        assertEquals(0, s.lengde)
        assertFalse(s.kanSpole || s.kanBlande)
    }

    @Test
    fun lesTopologi() {
        fun medlem(nr: Int, navn: String, ekstra: String = "") = """<ZoneGroupMember UUID="R$nr" Location="http://192.168.2.1$nr:1400/xml/device_description.xml" ZoneName="$navn"$ekstra>"""
        val t = """<ZoneGroupState><ZoneGroups><ZoneGroup Coordinator="R1" ID="R1:1">${medlem(1, "Stue")}<Satellite UUID="R9" Location="http://192.168.2.19:1400/x" ZoneName="Stue"/></ZoneGroupMember>${medlem(2, "Kjøkken")}</ZoneGroupMember></ZoneGroup><ZoneGroup Coordinator="R3" ID="R3:1">${medlem(3, "Bad", " Invisible=\"1\"")}</ZoneGroupMember></ZoneGroup></ZoneGroups></ZoneGroupState>"""
        val alle = Sonos.lesTopologi(t)
        assertEquals(listOf("192.168.2.11:1400", "192.168.2.12:1400", "192.168.2.13:1400"), alle.map { it.adresse })
        assertEquals(listOf("R1", "R1", "R3"), alle.map { it.leder })
        assertEquals(listOf(true, true, false), alle.map { it.synlig })
    }

    @Test
    fun lesFavoritter() {
        val liste = didl("""<item id="FV:2/1"><dc:title>NRK P2</dc:title><res>x-sonosapi-stream:s1?a=1&amp;b=2</res><r:resMD>${trygg(didl("<item/>"))}</r:resMD></item><item id="FV:2/2"><dc:title>Uten adresse</dc:title></item>""")
        server(mapOf("Browse" to mapOf("Result" to liste))) { adresse, _ ->
            assertEquals(listOf(Valg("NRK P2", "uri", "x-sonosapi-stream:s1?a=1&b=2" to didl("<item/>"))), Sonos.forvalg(adresse))
        }
    }

    @Test
    fun senderKommandoer() = server(listOf("SetVolume", "SetMute", "Seek", "SetPlayMode", "ConfigureSleepTimer", "SetAVTransportURI", "Play", "Next").associateWith { emptyMap() }) { adresse, spurt ->
        val s = Status("", "play", emptyList(), null, 1, false, 0, 0, false, true, 2, 90, null, null, true)
        Sonos.volum(adresse, 140)
        Sonos.demp(adresse, true)
        Sonos.spol(adresse, 3725)
        Sonos.gjenta(adresse, s, 0)
        Sonos.stokk(adresse, s, false)
        Sonos.sov(adresse, s)
        Sonos.sov(adresse, s.copy(soving = 14))
        Sonos.velg(adresse, Valg("NRK", "uri", "x-sonosapi-stream:s1?a=1&b=2" to ""))
        Sonos.hopp(adresse, "Next")
        assertEquals(
            listOf(
                "SetVolume DesiredVolume=100", "SetMute DesiredMute=1", "Seek Unit=REL_TIME Target=01:02:05", "SetPlayMode NewPlayMode=SHUFFLE", "SetPlayMode NewPlayMode=NORMAL",
                "ConfigureSleepTimer NewSleepTimerDuration=", "ConfigureSleepTimer NewSleepTimerDuration=00:15:00",
                "SetAVTransportURI CurrentURI=x-sonosapi-stream:s1?a=1&amp;b=2 CurrentURIMetaData=", "Play Speed=1", "Next Speed=1",
            ),
            spurt,
        )
        assertThrows(IOException::class.java) { Sonos.pause(adresse) }
    }

    @Test
    fun merkeFraPorten() {
        assertEquals(Sonos, Merke.av("192.168.1.2:1400"))
        assertEquals(Bluos, Merke.av("192.168.1.2:11000"))
    }
}
