package me.arnee.hoyttalere

import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

data class Status(
    val etag: String,
    val tilstand: String,
    val linjer: List<String>,
    val bilde: String?,
    val volum: Int,
    val dempet: Boolean,
    val sekunder: Int,
    val lengde: Int,
    val kanSpole: Boolean,
    val stokk: Boolean,
    val gjenta: Int,
    val soving: Int,
    val neste: String?,
    val forrige: String?,
    val kanBlande: Boolean,
) {
    val spiller get() = tilstand == "play" || tilstand == "stream" || tilstand == "connecting"
}

data class Synk(
    val adresse: String,
    val mac: String,
    val navn: String,
    val modell: String,
    val volum: Int,
    val dempet: Boolean,
    val leder: String?,
    val folgere: List<String>,
    val andre: List<String> = emptyList(),
)

data class Valg(val navn: String, val sti: String, val param: Pair<String, String>)

interface Merke {
    val navn: String
    val port: Int
    fun status(adresse: String, etag: String?): Status
    fun synk(adresse: String): Synk
    fun forvalg(adresse: String): List<Valg>
    fun innganger(adresse: String): List<Valg>
    fun velg(adresse: String, valg: Valg)
    fun spill(adresse: String)
    fun pause(adresse: String)
    fun hopp(adresse: String, sti: String)
    fun spol(adresse: String, sekunder: Int)
    fun volum(adresse: String, niva: Int)
    fun demp(adresse: String, pa: Boolean)
    fun stokk(adresse: String, status: Status, pa: Boolean)
    fun gjenta(adresse: String, status: Status, verdi: Int)
    fun sov(adresse: String, status: Status)
    fun leggTil(leder: String, folger: String)
    fun fjern(leder: String, folger: String)

    companion object {
        val ALLE = listOf(Bluos, Sonos)

        fun av(adresse: String) = if (adresse.endsWith(":${Sonos.port}")) Sonos else Bluos
    }
}

internal fun xml(data: ByteArray, navn: String): Element {
    val rot = try {
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(data)).documentElement
    } catch (e: org.xml.sax.SAXException) {
        throw IOException("Uventet svar", e)
    }
    if (rot?.tagName?.substringAfter(":") != navn) throw IOException("Uventet svar")
    return rot
}

object Bluos : Merke {
    const val PORT = 11000
    override val navn = "Bluesound"
    override val port = PORT

    fun adresse(tekst: String): String? {
        val t = tekst.trim().removePrefix("http://").removeSuffix("/")
        val treff = Regex("(\\d{1,3}(?:\\.\\d{1,3}){3})(?::(\\d{1,5}))?").matchEntire(t) ?: return null
        val tall = treff.groupValues[1].split(".").map { it.toInt() }
        if (tall.any { it > 255 }) return null
        val port = treff.groupValues[2].ifEmpty { "$PORT" }.toInt()
        val ip = InetAddress.getByAddress(ByteArray(4) { tall[it].toByte() })
        return if (port in 1..65535 && privat(ip)) "${tall.joinToString(".")}:$port" else null
    }

    fun privat(ip: InetAddress) = ip is Inet4Address &&
        (ip.isSiteLocalAddress || ip.isLinkLocalAddress || ip.isLoopbackAddress || ip.address.let { it[0].toInt() == 100 && (it[1].toInt() and 0xC0) == 64 })

    fun hent(adresse: String, sti: String, vararg param: Pair<String, String>, ventetid: Int = 5_000): ByteArray {
        if (!sti.startsWith("/") || sti.startsWith("//")) throw IOException("Ugyldig sti")
        val sporring = param.joinToString("&") { (n, v) -> "$n=${URLEncoder.encode(v, "UTF-8").replace("+", "%20")}" }
        val skille = if (sporring.isEmpty()) "" else if ('?' in sti) "&" else "?"
        val c = URL("http://$adresse$sti$skille$sporring").openConnection() as HttpURLConnection
        c.connectTimeout = 3_000
        c.readTimeout = ventetid
        try {
            if (c.responseCode != 200) throw IOException("Høyttaleren svarte ${c.responseCode}")
            return c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }

    fun status(adresse: String, etag: String?, vent: Int): Status =
        if (etag == null) lesStatus(hent(adresse, "/Status"))
        else lesStatus(hent(adresse, "/Status", "timeout" to "$vent", "etag" to etag, ventetid = (vent + 5) * 1_000))

    override fun status(adresse: String, etag: String?) = status(adresse, etag, 10)

    override fun synk(adresse: String) = lesSynk(hent(adresse, "/SyncStatus"), adresse)

    override fun forvalg(adresse: String) = lesForvalg(hent(adresse, "/Presets"))

    override fun innganger(adresse: String) = lesInnganger(hent(adresse, "/RadioBrowse", "service" to "Capture"))

    override fun velg(adresse: String, valg: Valg) = kjor(adresse, valg.sti, valg.param)

    override fun spill(adresse: String) = kjor(adresse, "/Play")

    override fun pause(adresse: String) = kjor(adresse, "/Pause")

    override fun hopp(adresse: String, sti: String) = kjor(adresse, sti)

    override fun spol(adresse: String, sekunder: Int) = kjor(adresse, "/Play", "seek" to "$sekunder")

    override fun volum(adresse: String, niva: Int) = kjor(adresse, "/Volume", "level" to "${niva.coerceIn(0, 100)}", "tell_slaves" to "0")

    override fun demp(adresse: String, pa: Boolean) = kjor(adresse, "/Volume", "mute" to if (pa) "1" else "0", "tell_slaves" to "0")

    override fun stokk(adresse: String, status: Status, pa: Boolean) = kjor(adresse, "/Shuffle", "state" to if (pa) "1" else "0")

    override fun gjenta(adresse: String, status: Status, verdi: Int) = kjor(adresse, "/Repeat", "state" to "$verdi")

    override fun sov(adresse: String, status: Status) = kjor(adresse, "/Sleep")

    private fun kjor(adresse: String, sti: String, vararg param: Pair<String, String>) {
        hent(adresse, sti, *param)
    }

    private fun gruppe(leder: String, sti: String, folger: String) {
        hent(leder, sti, "slave" to folger.substringBeforeLast(":"), "port" to folger.substringAfterLast(":"), ventetid = 15_000)
        Thread.sleep(500)
    }

    override fun leggTil(leder: String, folger: String) = gruppe(leder, "/AddSlave", folger)

    override fun fjern(leder: String, folger: String) = gruppe(leder, "/RemoveSlave", folger)

    private fun Element.barn(navn: String): List<Element> =
        (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }.filter { it.tagName == navn }

    private fun Element.tekst(navn: String) = barn(navn).firstOrNull()?.textContent?.trim().orEmpty()

    private fun Element.tall(navn: String) = tekst(navn).toDoubleOrNull()?.toInt()

    fun lesStatus(data: ByteArray): Status {
        val s = xml(data, "status")
        fun linje(tittel: String, reserve: String) = s.tekst(tittel).ifEmpty { s.tekst(reserve) }
        val direkte = s.barn("streamUrl").isNotEmpty()
        val inngang = s.tekst("service") == "Capture"
        val handlinger = s.barn("actions").flatMap { it.barn("action") }.filter { it.getAttribute("url").startsWith("/") }.associate { it.getAttribute("name") to it.getAttribute("url") }
        return Status(
            etag = s.getAttribute("etag"),
            tilstand = s.tekst("state"),
            linjer = listOf(linje("title1", "name"), linje("title2", "artist"), linje("title3", "album")).filter { it.isNotEmpty() }.distinct(),
            bilde = s.tekst("image").ifEmpty { null },
            volum = s.tall("volume") ?: -1,
            dempet = s.tekst("mute") == "1",
            sekunder = s.tall("secs") ?: 0,
            lengde = s.tall("totlen") ?: 0,
            kanSpole = s.tekst("canSeek") == "1",
            stokk = s.tekst("shuffle") == "1",
            gjenta = s.tall("repeat") ?: 2,
            soving = s.tall("sleep") ?: 0,
            neste = if (direkte) handlinger["skip"] else if (inngang) null else "/Skip",
            forrige = if (direkte) handlinger["back"] else if (inngang) null else "/Back",
            kanBlande = !direkte && !inngang,
        )
    }

    fun lesSynk(data: ByteArray, adresse: String): Synk {
        val s = xml(data, "SyncStatus")
        return Synk(
            adresse = adresse,
            mac = s.getAttribute("mac").ifEmpty { adresse },
            navn = s.getAttribute("name").ifEmpty { adresse.substringBefore(":") },
            modell = listOf(s.getAttribute("brand"), s.getAttribute("modelName")).filter { it.isNotEmpty() }.joinToString(" "),
            volum = s.getAttribute("volume").toIntOrNull() ?: -1,
            dempet = s.hasAttribute("muteVolume"),
            leder = s.barn("master").firstOrNull()?.let { "${it.textContent.trim()}:${it.getAttribute("port").ifEmpty { "$PORT" }}" },
            folgere = s.barn("slave").map { "${it.getAttribute("id")}:${it.getAttribute("port").ifEmpty { "$PORT" }}" },
        )
    }

    fun lesForvalg(data: ByteArray) = xml(data, "presets").barn("preset").map { Valg(it.getAttribute("name"), "/Preset", "id" to it.getAttribute("id")) }

    fun lesInnganger(data: ByteArray) = xml(data, "radiotime").barn("item").filter { it.getAttribute("URL").isNotEmpty() }.map {
        Valg(it.getAttribute("text").ifEmpty { it.getAttribute("id") }, "/Play", "url" to URLDecoder.decode(it.getAttribute("URL").replace("+", "%2B"), "UTF-8"))
    }
}
