package me.arnee.hoyttalere

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import org.w3c.dom.Element

class Medlem(val uuid: String, val navn: String, val adresse: String, val synlig: Boolean, val leder: String)

object Sonos : Merke {
    override val navn = "Sonos"
    override val port = 1400

    private const val AV = "AVTransport"
    private const val LYD = "RenderingControl"
    private val STIER = mapOf(
        AV to "/MediaRenderer/AVTransport/Control",
        LYD to "/MediaRenderer/RenderingControl/Control",
        "ZoneGroupTopology" to "/ZoneGroupTopology/Control",
        "ContentDirectory" to "/MediaServer/ContentDirectory/Control",
    )
    private val RADIO = listOf("x-rincon-mp3radio:", "x-sonosapi-stream:", "x-sonosapi-radio:", "x-sonosapi-hls:", "x-sonos-http:sonos", "aac:", "hls-radio:")
    private val MODUSER = mapOf(
        "NORMAL" to (false to 2), "REPEAT_ALL" to (false to 0), "REPEAT_ONE" to (false to 1),
        "SHUFFLE_NOREPEAT" to (true to 2), "SHUFFLE" to (true to 0), "SHUFFLE_REPEAT_ONE" to (true to 1),
    )
    private val SOVETIDER = listOf(15, 30, 45, 60, 90)

    private fun trygg(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun kall(adresse: String, tjeneste: String, handling: String, vararg param: Pair<String, String>, ventetid: Int = 5_000): Element {
        val alle = if (tjeneste == AV || tjeneste == LYD) listOf("InstanceID" to "0") + param else param.toList()
        val kropp = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:$handling xmlns:u="urn:schemas-upnp-org:service:$tjeneste:1">${alle.joinToString("") { (n, v) -> "<$n>${trygg(v)}</$n>" }}</u:$handling></s:Body></s:Envelope>"""
        val c = URL("http://$adresse${STIER.getValue(tjeneste)}").openConnection() as HttpURLConnection
        c.connectTimeout = 3_000
        c.readTimeout = ventetid
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
        c.setRequestProperty("SOAPACTION", "\"urn:schemas-upnp-org:service:$tjeneste:1#$handling\"")
        c.outputStream.use { it.write(kropp.toByteArray()) }
        if (c.responseCode != 200) {
            c.errorStream?.use { it.readBytes() }
            throw IOException("Høyttaleren svarte ${c.responseCode}")
        }
        return xml(c.inputStream.use { it.readBytes() }, "Envelope")
    }

    private fun Element.felt(navn: String) = getElementsByTagName(navn).item(0)?.textContent?.trim().orEmpty()

    private fun Element.alle(navn: String) = getElementsByTagName(navn).let { l -> List(l.length) { l.item(it) as Element } }

    fun tid(t: String): Int {
        val deler = t.substringBefore(".").split(":").map { it.toIntOrNull() ?: return 0 }
        return deler.fold(0) { a, b -> a * 60 + b }
    }

    private fun klokke(s: Int) = "%02d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)

    private fun didl(tekst: String): Element? = if (!tekst.startsWith("<")) null else runCatching { xml(tekst.toByteArray(), "DIDL-Lite") }.getOrNull()

    fun sendetekst(t: String): String {
        if (!t.startsWith("TYPE=")) return t
        val felt = t.split("|").associate { it.substringBefore(" ") to it.substringAfter(" ", "").trim() }
        return listOf(felt["TITLE"], felt["ARTIST"]).filter { !it.isNullOrEmpty() }.joinToString(" – ")
    }

    override fun status(adresse: String, etag: String?): Status {
        val spor = kall(adresse, AV, "GetPositionInfo")
        val uri = spor.felt("TrackURI")
        val volum = kall(adresse, LYD, "GetVolume", "Channel" to "Master").felt("CurrentVolume").toIntOrNull() ?: -1
        val dempet = kall(adresse, LYD, "GetMute", "Channel" to "Master").felt("CurrentMute") == "1"
        if (uri.startsWith("x-rincon:")) return Status("", "", emptyList(), null, volum, dempet, 0, 0, false, false, 2, 0, null, null, false)
        val tilstand = kall(adresse, AV, "GetTransportInfo").felt("CurrentTransportState")
        val medie = kall(adresse, AV, "GetMediaInfo")
        val kilde = medie.felt("CurrentURI")
        val modus = MODUSER[kall(adresse, AV, "GetTransportSettings").felt("PlayMode")] ?: (false to 2)
        val kan = kall(adresse, AV, "GetCurrentTransportActions").felt("Actions").split(",").map { it.trim() }
        val soving = tid(kall(adresse, AV, "GetRemainingSleepTimerDuration").felt("RemainingSleepTimerDuration"))
        val info = didl(spor.felt("TrackMetaData"))
        val lengde = tid(spor.felt("TrackDuration"))
        return Status(
            etag = "",
            tilstand = if (tilstand == "PLAYING" || tilstand == "TRANSITIONING") "play" else "pause",
            linjer = linjer(uri, kilde, info, didl(medie.felt("CurrentURIMetaData"))),
            bilde = info?.felt("upnp:albumArtURI")?.ifEmpty { null },
            volum = volum,
            dempet = dempet,
            sekunder = tid(spor.felt("RelTime")),
            lengde = lengde,
            kanSpole = lengde > 0 && ("Seek" in kan || "X_DLNA_SeekTime" in kan),
            stokk = modus.first,
            gjenta = modus.second,
            soving = (soving + 59) / 60,
            neste = if ("Next" in kan) "Next" else null,
            forrige = if ("Previous" in kan) "Previous" else null,
            kanBlande = kilde.startsWith("x-rincon-queue:"),
        )
    }

    private fun linjer(uri: String, kilde: String, info: Element?, stasjon: Element?): List<String> {
        val tittel = info?.felt("dc:title").orEmpty()
        val artist = info?.felt("dc:creator").orEmpty()
        val radio = RADIO.any { kilde.startsWith(it) }
        return when {
            uri.startsWith("x-sonos-htastream:") -> listOf("TV")
            uri.startsWith("x-rincon-stream:") -> listOf("Linjeinngang")
            radio -> listOf(
                stasjon?.felt("dc:title").orEmpty(),
                sendetekst(info?.felt("r:streamContent").orEmpty()).ifEmpty { if (artist.isEmpty()) "" else "$tittel – $artist" },
            )
            else -> listOf(tittel, artist, info?.felt("upnp:album").orEmpty())
        }.filter { it.isNotEmpty() }.distinct()
    }

    fun topologi(adresse: String) = lesTopologi(kall(adresse, "ZoneGroupTopology", "GetZoneGroupState").felt("ZoneGroupState"))

    fun lesTopologi(tekst: String): List<Medlem> = xml(tekst.toByteArray(), if (tekst.contains("<ZoneGroupState")) "ZoneGroupState" else "ZoneGroups").alle("ZoneGroup").flatMap { g ->
        g.alle("ZoneGroupMember").map { m ->
            Medlem(
                m.getAttribute("UUID"), m.getAttribute("ZoneName"), "${m.getAttribute("Location").substringAfter("://").substringBefore(":")}:$port",
                m.getAttribute("Invisible") != "1", g.getAttribute("Coordinator"),
            )
        }
    }

    override fun synk(adresse: String): Synk {
        val alle = topologi(adresse).filter { it.synlig }
        val meg = alle.firstOrNull { it.adresse == adresse } ?: throw IOException("Høyttaleren er del av en annen")
        val leder = alle.firstOrNull { it.uuid == meg.leder }?.takeIf { it.uuid != meg.uuid }
        return Synk(
            adresse, meg.uuid, meg.navn, navn, -1, false, leder?.adresse,
            alle.filter { it.leder == meg.uuid && it.uuid != meg.uuid }.map { it.adresse },
            alle.filter { it.uuid != meg.uuid && Bluos.adresse(it.adresse) != null }.map { it.adresse },
        )
    }

    override fun forvalg(adresse: String): List<Valg> {
        val svar = kall(
            adresse, "ContentDirectory", "Browse", "ObjectID" to "FV:2", "BrowseFlag" to "BrowseDirectChildren", "Filter" to "*",
            "StartingIndex" to "0", "RequestedCount" to "100", "SortCriteria" to "",
        ).felt("Result")
        return didl(svar)?.alle("item").orEmpty().mapNotNull { i ->
            val uri = i.felt("res")
            if (uri.isEmpty()) null else Valg(i.felt("dc:title"), "uri", uri to i.felt("r:resMD"))
        }
    }

    override fun innganger(adresse: String): List<Valg> {
        val tjenester = xml(Bluos.hent(adresse, "/xml/device_description.xml"), "root").alle("serviceType").map { it.textContent }
        val uuid = synk(adresse).mac
        return listOfNotNull(
            if (tjenester.any { ":HTControl:" in it }) Valg("TV", "uri", "x-sonos-htastream:$uuid:spdif" to "") else null,
            if (tjenester.any { ":AudioIn:" in it }) Valg("Linjeinngang", "uri", "x-rincon-stream:$uuid" to "") else null,
        )
    }

    override fun velg(adresse: String, valg: Valg) {
        val (uri, meta) = valg.param
        if ((RADIO + listOf("x-sonos-htastream:", "x-rincon-stream:")).any { uri.startsWith(it) }) {
            kilde(adresse, uri, meta)
        } else {
            val nr = kall(
                adresse, AV, "AddURIToQueue", "EnqueuedURI" to uri, "EnqueuedURIMetaData" to meta,
                "DesiredFirstTrackNumberEnqueued" to "0", "EnqueueAsNext" to "0", ventetid = 20_000,
            ).felt("FirstTrackNumberEnqueued")
            kilde(adresse, "x-rincon-queue:${synk(adresse).mac}#0", "")
            kall(adresse, AV, "Seek", "Unit" to "TRACK_NR", "Target" to nr)
        }
        spill(adresse)
    }

    private fun kilde(adresse: String, uri: String, meta: String) {
        kall(adresse, AV, "SetAVTransportURI", "CurrentURI" to uri, "CurrentURIMetaData" to meta, ventetid = 20_000)
    }

    override fun spill(adresse: String) {
        kall(adresse, AV, "Play", "Speed" to "1", ventetid = 15_000)
    }

    override fun pause(adresse: String) {
        kall(adresse, AV, "Pause", "Speed" to "1")
    }

    override fun hopp(adresse: String, sti: String) {
        kall(adresse, AV, sti, "Speed" to "1")
    }

    override fun spol(adresse: String, sekunder: Int) {
        kall(adresse, AV, "Seek", "Unit" to "REL_TIME", "Target" to klokke(sekunder))
    }

    override fun volum(adresse: String, niva: Int) {
        kall(adresse, LYD, "SetVolume", "Channel" to "Master", "DesiredVolume" to "${niva.coerceIn(0, 100)}")
    }

    override fun demp(adresse: String, pa: Boolean) {
        kall(adresse, LYD, "SetMute", "Channel" to "Master", "DesiredMute" to if (pa) "1" else "0")
    }

    private fun modus(adresse: String, stokk: Boolean, gjenta: Int) {
        kall(adresse, AV, "SetPlayMode", "NewPlayMode" to MODUSER.entries.first { it.value == stokk to gjenta }.key)
    }

    override fun stokk(adresse: String, status: Status, pa: Boolean) = modus(adresse, pa, status.gjenta)

    override fun gjenta(adresse: String, status: Status, verdi: Int) = modus(adresse, status.stokk, verdi)

    override fun sov(adresse: String, status: Status) {
        val neste = SOVETIDER.firstOrNull { it > status.soving }
        kall(adresse, AV, "ConfigureSleepTimer", "NewSleepTimerDuration" to if (neste == null) "" else klokke(neste * 60))
    }

    override fun leggTil(leder: String, folger: String) {
        kilde(folger, "x-rincon:${synk(leder).mac}", "")
        Thread.sleep(500)
    }

    override fun fjern(leder: String, folger: String) {
        kall(folger, AV, "BecomeCoordinatorOfStandaloneGroup")
        Thread.sleep(500)
    }
}
