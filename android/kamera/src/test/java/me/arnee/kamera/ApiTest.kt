package me.arnee.kamera

import java.io.File
import java.net.InetAddress
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiTest {
    private val falsk = FalsktKamera()
    private val api = Api(Adresse("127.0.0.1", falsk.port), "admin", "hemmelig\"1", 1000)

    @After
    fun lukk() = falsk.close()

    private fun type(gjor: () -> Unit) = assertThrows(Feil::class.java) { gjor() }.type

    @Test
    fun leserEvnene() {
        val k = api.kamera()
        assertEquals("Reolink TrackMix WiFi", k.modell)
        assertEquals(Evner(dreie = true, vippe = true, hastighet = true, punkter = true, opptak = true, toLinser = true), k.evner)
        assertTrue(k.kjennerRetning)
        assertEquals(listOf(Linse.VID, Linse.TELE), k.linser())
        assertEquals("h264Preview_01_sub", k.kandidater(Linse.VID, false).first())
        assertEquals("Preview_01_autotrack", k.kandidater(Linse.TELE, true).first())
        assertEquals(1, falsk.kall.count { it.getString("cmd") == "Login" })
    }

    @Test
    fun viserBareDetKameraetKan() {
        val e = Evner.les(org.json.JSONObject("""{"abilityChn":[{"ptzType":{"ver":0}}]}"""))
        assertEquals(Evner(false, false, false, false, false, false), e)
    }

    @Test
    fun feilPassordProvesBareEnGang() {
        val feil = Api(Adresse("127.0.0.1", falsk.port), "admin", "feil")
        assertEquals(Feil.Type.PASSORD, type { feil.kamera() })
        assertEquals(Feil.Type.PASSORD, type { feil.kamera() })
        assertEquals(1, falsk.kall.size)
        feil.provIgjen()
        assertEquals(Feil.Type.PASSORD, type { feil.kamera() })
        assertEquals(2, falsk.kall.size)
    }

    @Test
    fun ingenKontakt() {
        val port = java.net.ServerSocket(0).use { it.localPort }
        assertEquals(Feil.Type.KONTAKT, type { Api(Adresse("127.0.0.1", port), "a", "b").kamera() })
    }

    @Test
    fun stottesIkke() {
        assertEquals(Feil.Type.STOTTES_IKKE, type { FalsktKamera(retning = false).use { Api(Adresse("127.0.0.1", it.port), "admin", "hemmelig\"1").retning() } })
    }

    @Test
    fun loggerInnIgjenNaarOktaErUte() {
        api.ptz("Left", 32)
        falsk.utlopt = true
        api.ptz("Stop")
        assertEquals(listOf("Login", "PtzCtrl", "PtzCtrl", "Login", "PtzCtrl"), falsk.kall.map { it.getString("cmd") })
        assertEquals("Stop", falsk.kall.last().getJSONObject("param").getString("op"))
    }

    @Test
    fun avsluttetOktErIkkeFeilPassord() {
        falsk.alltidUtlopt = true
        assertEquals(Feil.Type.ANNET, type { api.ptz("Stop") })
        assertEquals(2, falsk.kall.count { it.getString("cmd") == "Login" })
    }

    private val opptak = Klipp("Mp4Record/2026-12-24/Rec S.mp4", LocalDateTime.of(2026, 12, 24, 1, 2, 3), LocalDateTime.of(2026, 12, 24, 1, 2, 5), 60_000)

    private fun lastNed(henting: Henting = Henting(), linse: Linse = Linse.VID): ByteArray {
        val fil = File.createTempFile("klipp", null)
        try {
            api.hent(opptak, linse, false, fil, henting)
            return fil.readBytes()
        } finally {
            fil.delete()
        }
    }

    @Test
    fun avbruttNedlastingSkriverIkke() {
        assertEquals(0, lastNed(Henting().apply { avbryt() }).size)
    }

    @Test
    fun heltKlippTasImotSelvOmKameraetIkkeAvslutter() {
        falsk.henger = true
        falsk.ekstra = 500
        assertArrayEquals(falsk.fil, lastNed())
        falsk.medLengde = false
        assertArrayEquals(falsk.fil, lastNed())
        assertEquals(listOf("Playback", "Playback"), falsk.hentet)
    }

    @Test
    fun avkortetKlippHentesPaaNyttOgBrukesHvisDetErAltViFaar() {
        falsk.sender = 2000
        assertArrayEquals(falsk.fil.copyOf(2000), lastNed())
        assertEquals(listOf("Playback", "Download"), falsk.hentet)
    }

    @Test
    fun sierHvaSomGikkGaltNaarFilenIkkeKanSpilles() {
        falsk.fil = ByteArray(5000) { 7 }
        val henting = Henting()
        assertThrows(Feil::class.java) { lastNed(henting) }
        assertTrue(henting.detaljer(), "Playback: 200 apolication/octet-stream, 5000 av 5000 byte\nPlayback: ikke en mp4-fil" in henting.detaljer())
        assertFalse("token" in henting.detaljer())
    }

    @Test
    fun brukerDownloadNaarPlaybackIkkeVirker() {
        falsk.bareDownload = true
        assertArrayEquals(falsk.fil, lastNed())
        assertArrayEquals(falsk.fil, lastNed())
        assertEquals(listOf("Playback", "Download", "Download"), falsk.hentet)
    }

    @Test
    fun tomtKlippGirFeil() {
        falsk.sender = 0
        assertThrows(Feil::class.java) { lastNed() }
    }

    @Test
    fun henterOpptakOverPort9000() {
        FalskBaichuan("hemmelig\"1").use { b ->
            falsk.mediePort = b.port
            for (kodek in Kodek.entries) for (kryptert in listOf(1024, 0, 100_000)) {
                b.kodek = kodek
                b.kryptert = kryptert
                val henting = Henting()
                val mp4 = lastNed(henting, Linse.TELE)
                assertTrue(henting.detaljer(), "Port 9000: hel mp4" in henting.detaljer())
                assertTrue(henting.detaljer(), "${kodek.navn}, 20 bilder, 33 lydbiter" in henting.detaljer())
                System.getenv("KAMERA_UT")?.let { File(it, "$kodek-$kryptert.mp4").writeBytes(mp4) }
            }
            assertTrue(falsk.hentet.isEmpty())
            val kall = b.spurt.last { it.startsWith("143") }
            listOf("<uid>UID1</uid>", "<streamType>mobileStream</streamType>", "<supportSub>1</supportSub>", "<channelId>0</channelId>", "<minute>2</minute>").forEach { assertTrue(it, it in kall) }
        }
    }

    @Test
    fun brukerHttpNaarPort9000SierNei() {
        FalskBaichuan("hemmelig\"1").use { b ->
            falsk.mediePort = b.port
            b.avslag = 400
            val henting = Henting()
            assertArrayEquals(falsk.fil, lastNed(henting))
            assertTrue(henting.detaljer(), "Port 9000: Kameraet ga ikke fra seg opptaket (400)." in henting.detaljer())
            assertArrayEquals(falsk.fil, lastNed())
            assertEquals(1, b.spurt.count { it.startsWith("143") })
        }
    }

    @Test
    fun feilPassordPaaPort9000() {
        FalskBaichuan("noe annet").use { b ->
            falsk.mediePort = b.port
            assertEquals(Feil.Type.PASSORD, type { lastNed() })
        }
    }

    private fun verdier() = api.innstillinger().associate { it.hvilken to it.tekst }

    @Test
    fun viserInnstillingeneKameraetHar() {
        val v = verdier()
        assertEquals("Av", v[Innstilling.LYSKASTER])
        assertEquals("På", v[Innstilling.SNU])
        assertEquals("Automatisk", v[Innstilling.NATTBILDE])
        assertEquals("Nede til høyre", v[Innstilling.NAVN])
        assertEquals("På", v[Innstilling.LYD])
        assertFalse(Innstilling.INFRAROD in v)
        assertFalse(Innstilling.STATUSLAMPE in v)
        assertEquals(listOf("Av", "Oppe til venstre", "Oppe i midten", "Ny plass"), api.innstillinger().first { it.hvilken == Innstilling.TID }.valg.map { it.second })
    }

    @Test
    fun endrerEnInnstillingOgBeholderResten() {
        api.sett(Innstilling.SNU, 0)
        val isp = falsk.kall.last().getJSONObject("param").getJSONObject("Isp")
        assertEquals("Auto", isp.getString("exposure"))
        assertEquals(1, isp.getInt("mirroring"))
        api.sett(Innstilling.LYD, 0)
        assertEquals(6144, falsk.kall.last().getJSONObject("param").getJSONObject("Enc").getJSONObject("mainStream").getInt("bitRate"))
        api.sett(Innstilling.LYSKASTER, 1)
        assertEquals("""{"channel":0,"state":1}""", falsk.kall.last().getJSONObject("param").getJSONObject("WhiteLed").toString())
        val v = verdier()
        assertEquals(listOf("Av", "På", "Av", "På"), listOf(Innstilling.SNU, Innstilling.SPEIL, Innstilling.LYD, Innstilling.LYSKASTER).map { v[it] })
    }

    @Test
    fun toRaskeEndringerBeholderBeggeSelvOmKameraetErTregt() {
        val v = api.innstillinger()
        falsk.treg = true
        listOf(Innstilling.SNU, Innstilling.SPEIL).forEach { i -> api.sett(i, v.first { it.hvilken == i }.neste()) }
        val isp = falsk.kall.last().getJSONObject("param").getJSONObject("Isp")
        assertEquals(0, isp.getInt("rotation"))
        assertEquals(0, isp.getInt("mirroring"))
        assertEquals(1, falsk.kall.count { it.getString("cmd") == "GetIsp" })
    }

    @Test
    fun ettTrykkGaarTilNesteValg() {
        val natt = api.innstillinger().first { it.hvilken == Innstilling.NATTBILDE }
        assertEquals(listOf("Color", "Black&White", "Auto"), generateSequence(natt) { it.med(it.neste()) }.drop(1).take(3).map { it.valgt }.toList())
    }

    @Test
    fun folsomhetForHverType() {
        assertEquals(listOf(Folsomhet.BEVEGELSE to 41, Folsomhet.PERSON to 60, Folsomhet.KJORETOY to 55), api.folsomhet())
        api.settFolsomhet(Folsomhet.BEVEGELSE, 50)
        assertEquals(1, falsk.bevegelse)
        api.settFolsomhet(Folsomhet.PERSON, 72)
        assertEquals(mapOf("channel" to 0, "ai_type" to "people", "sensitivity" to 72), falsk.kall.last().getJSONObject("param").getJSONObject("AiAlarm").toMap())
        assertEquals(listOf(50, 72, 55), api.folsomhet().map { it.second })
    }

    @Test
    fun bevegelseUtenNyFolsomhetBrukerSnittet() {
        val svar = org.json.JSONObject("""{"value":{"MdAlarm":{"useNewSens":0,"sens":[{"sensitivity":10},{"sensitivity":20}]}}}""")
        assertEquals(36, Folsomhet.BEVEGELSE.verdi(svar))
        assertNull(Folsomhet.PERSON.verdi(svar))
    }

    @Test
    fun slaarTekstAvOgPaa() {
        val tid = api.innstillinger().first { it.hvilken == Innstilling.TID }
        api.sett(Innstilling.TID, tid.valg.first().first)
        assertEquals("Av", verdier()[Innstilling.TID])
        api.sett(Innstilling.TID, "Upper Left")
        assertEquals("Oppe til venstre", verdier()[Innstilling.TID])
        assertEquals("Nede til høyre", verdier()[Innstilling.NAVN])
    }

    @Test
    fun posisjoner() {
        assertEquals(listOf(Punkt(0, "Port")), api.punkter())
        api.lagrePunkt("Hage")
        val p = falsk.kall.last().getJSONObject("param").getJSONObject("PtzPreset")
        assertEquals(1, p.getInt("id"))
        assertEquals("Hage", p.getString("name"))
    }

    @Test
    fun finnerOgLasterNedKlipp() {
        api.sjekkKort()
        assertEquals(setOf(LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 31)), api.dager(YearMonth.of(2026, 12), Linse.TELE, false))
        assertEquals(1, falsk.kall.last().getJSONObject("param").getJSONObject("Search").getInt("iLogicChannel"))
        val klipp = api.klipp(LocalDate.of(2026, 12, 24), Linse.VID, false).single()
        assertEquals(LocalDateTime.of(2026, 12, 24, 1, 2, 3), klipp.fra)
        assertEquals(300000L, klipp.storrelse)
        val fil = File.createTempFile("klipp", null)
        try {
            api.hent(klipp, Linse.VID, false, fil, Henting())
            assertArrayEquals(falsk.fil, fil.readBytes())
        } finally {
            fil.delete()
        }
    }

    @Test
    fun adresser() {
        assertEquals(Adresse("192.168.1.60", 80), Adresse.les(" http://192.168.1.60/ "))
        assertEquals(Adresse("kamera.lan", 8080), Adresse.les("kamera.lan:8080"))
        listOf("", "a b", "admin:x@10.0.0.1", "10.0.0.1/cgi", "10.0.0.1:99999").forEach { assertNull(it, Adresse.les(it)) }
        listOf("10.0.0.1", "172.16.3.4", "192.168.0.2", "100.64.0.1", "fd00::1").forEach { assertTrue(it, Adresse.privat(InetAddress.getByName(it))) }
        listOf("8.8.8.8", "100.128.0.1", "172.32.0.1", "2001:db8::1").forEach { assertFalse(it, Adresse.privat(InetAddress.getByName(it))) }
        assertEquals(Feil.Type.ANNET, type { Api(Adresse("8.8.8.8", 80), "a", "b").kamera() })
    }
}
