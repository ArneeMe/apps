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
    val tjeneste: String,
    val direkte: Boolean,
    val handlinger: Map<String, String>,
) {
    val spiller get() = tilstand == "play" || tilstand == "stream" || tilstand == "connecting"
    val inngang get() = tjeneste == "Capture"
    val neste get() = if (direkte) handlinger["skip"] else if (inngang) null else "/Skip"
    val forrige get() = if (direkte) handlinger["back"] else if (inngang) null else "/Back"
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
)

data class Valg(val navn: String, val sti: String, val param: Pair<String, String>)

object Bluos {
    const val PORT = 11000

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

    fun status(adresse: String, etag: String? = null, vent: Int = 10): Status =
        if (etag == null) lesStatus(hent(adresse, "/Status"))
        else lesStatus(hent(adresse, "/Status", "timeout" to "$vent", "etag" to etag, ventetid = (vent + 5) * 1_000))

    fun synk(adresse: String, ventetid: Int = 5_000) = lesSynk(hent(adresse, "/SyncStatus", ventetid = ventetid), adresse)

    fun forvalg(adresse: String) = lesForvalg(hent(adresse, "/Presets"))

    fun innganger(adresse: String) = lesInnganger(hent(adresse, "/RadioBrowse", "service" to "Capture"))

    fun volum(adresse: String, niva: Int) = hent(adresse, "/Volume", "level" to "${niva.coerceIn(0, 100)}", "tell_slaves" to "0")

    fun demp(adresse: String, pa: Boolean) = hent(adresse, "/Volume", "mute" to if (pa) "1" else "0", "tell_slaves" to "0")

    private fun gruppe(leder: String, sti: String, folger: String) =
        hent(leder, sti, "slave" to folger.substringBeforeLast(":"), "port" to folger.substringAfterLast(":"), ventetid = 15_000)

    fun leggTil(leder: String, folger: String) = gruppe(leder, "/AddSlave", folger)

    fun fjern(leder: String, folger: String) = gruppe(leder, "/RemoveSlave", folger)

    private fun rot(data: ByteArray, navn: String): Element {
        val rot = try {
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(data)).documentElement
        } catch (e: org.xml.sax.SAXException) {
            throw IOException("Uventet svar", e)
        }
        if (rot?.tagName != navn) throw IOException("Uventet svar")
        return rot
    }

    private fun Element.barn(navn: String): List<Element> =
        (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }.filter { it.tagName == navn }

    private fun Element.tekst(navn: String) = barn(navn).firstOrNull()?.textContent?.trim().orEmpty()

    private fun Element.tall(navn: String) = tekst(navn).toDoubleOrNull()?.toInt()

    fun lesStatus(data: ByteArray): Status {
        val s = rot(data, "status")
        fun linje(tittel: String, reserve: String) = s.tekst(tittel).ifEmpty { s.tekst(reserve) }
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
            tjeneste = s.tekst("service"),
            direkte = s.barn("streamUrl").isNotEmpty(),
            handlinger = s.barn("actions").flatMap { it.barn("action") }.filter { it.getAttribute("url").startsWith("/") }.associate { it.getAttribute("name") to it.getAttribute("url") },
        )
    }

    fun lesSynk(data: ByteArray, adresse: String): Synk {
        val s = rot(data, "SyncStatus")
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

    fun lesForvalg(data: ByteArray) = rot(data, "presets").barn("preset").map { Valg(it.getAttribute("name"), "/Preset", "id" to it.getAttribute("id")) }

    fun lesInnganger(data: ByteArray) = rot(data, "radiotime").barn("item").filter { it.getAttribute("URL").isNotEmpty() }.map {
        Valg(it.getAttribute("text").ifEmpty { it.getAttribute("id") }, "/Play", "url" to URLDecoder.decode(it.getAttribute("URL").replace("+", "%2B"), "UTF-8"))
    }
}
