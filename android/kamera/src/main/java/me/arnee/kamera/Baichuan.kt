package me.arnee.kamera

import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.time.LocalDateTime
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class Baichuan(private val ip: InetAddress, private val port: Int, private val bruker: String, private val passord: String) : Closeable {
    private val socket = Socket(java.net.Proxy.NO_PROXY)
    private lateinit var inn: DataInputStream
    private var nokkel: SecretKeySpec? = null
    private var nr = 0

    class Melding(val cmd: Int, val status: Int, val kanal: Int, val tekst: ByteArray, val data: ByteArray, val modus: Int)

    fun logginn() {
        socket.connect(InetSocketAddress(ip, port), 5000)
        socket.soTimeout = 15000
        inn = DataInputStream(socket.getInputStream().buffered(1 shl 16))
        send(hode(1, 0, VERT).putShort(0xDC12.toShort()).putShort(0x6514).array())
        val nonce = felt(tekst(vent(1)), "nonce") ?: throw IOException()
        nokkel = SecretKeySpec(md5("$nonce-$passord").take(16).toByteArray(), "AES")
        val svar = kall(1, VERT, "", innlogging(md5(bruker + nonce), md5(passord + nonce)), aes = false)
        if (svar.status == 401) throw Feil.passord()
        if (svar.status !in OK) throw Feil.annet("Kameraet godtok ikke innlogging på port $port (${svar.status}).")
    }

    fun uid(): String? = kall(114, VERT, "", "").let { if (it.status in OK) felt(tekst(it), "uid") else null }

    fun opptak(fra: LocalDateTime, til: LocalDateTime, linse: Linse, hoy: Boolean, uid: String?, avbrutt: () -> Boolean, data: (ByteArray) -> Unit) {
        val strom = when {
            linse == Linse.TELE -> if (hoy) "externStream" else "mobileStream"
            else -> if (hoy) "mainStream" else "subStream"
        }
        val svar = kall(143, 1, "$XML<Extension version=\"1.1\">\n<channelId>0</channelId>\n</Extension>\n", foresporsel(fra, til, strom, hoy, uid))
        if (svar.status !in OK) throw Feil.annet("Kameraet ga ikke fra seg opptaket (${svar.status}).")
        while (!avbrutt()) {
            val m = vent(143)
            if (m.status !in OK) throw Feil.annet("Kameraet avbrøt opptaket (${m.status}).")
            val innhold = innhold(m)
            if (innhold.isEmpty()) return
            data(innhold)
        }
    }

    override fun close() {
        runCatching { socket.close() }
    }

    private fun innhold(m: Melding): ByteArray {
        if (m.data.isEmpty()) return if (m.tekst.isNotEmpty() && !erXml(m)) m.tekst else m.data
        val kryptert = felt(tekst(m).lowercase(), "encryptlen")?.toIntOrNull()?.coerceIn(0, m.data.size) ?: return m.data
        return aes(Cipher.DECRYPT_MODE, m.data.copyOf(kryptert)) + m.data.copyOfRange(kryptert, m.data.size)
    }

    private fun erXml(m: Melding) = tekst(m).startsWith("<?xml")

    private fun kall(cmd: Int, kanal: Int, tillegg: String, kropp: String, aes: Boolean = true): Melding {
        val a = tillegg.toByteArray()
        val b = kropp.toByteArray()
        fun krypter(x: ByteArray) = if (aes) aes(Cipher.ENCRYPT_MODE, x) else xor(x, kanal)
        send(hode(cmd, a.size + b.size, kanal, 24).putShort(0).putShort(0x6414).putInt(a.size).array() + krypter(a) + krypter(b))
        return vent(cmd)
    }

    private fun hode(cmd: Int, lengde: Int, kanal: Int, storrelse: Int = 20): ByteBuffer = ByteBuffer.allocate(storrelse).order(ByteOrder.LITTLE_ENDIAN)
        .putInt(MAGI).putInt(cmd).putInt(lengde).putInt((++nr shl 8) or kanal)

    private fun send(b: ByteArray) = socket.getOutputStream().run {
        write(b)
        flush()
    }

    private fun vent(cmd: Int): Melding {
        while (true) {
            val m = les()
            if (m.cmd == cmd) return m
        }
    }

    private fun les(): Melding {
        val h = ByteArray(20).also(inn::readFully)
        val b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN)
        if (b.getInt(0) != MAGI && b.getInt(0) != IGAM) throw IOException()
        val lengde = b.getInt(8)
        if (lengde !in 0..MAKS) throw IOException()
        val lang = b.getShort(18).toInt() != 0x6614
        val skille = if (lang) Integer.reverseBytes(inn.readInt()) else 0
        val kropp = ByteArray(lengde).also(inn::readFully)
        val del = if (skille in 1..lengde) skille else lengde
        val modus = b.getShort(16).toInt() and 0xFFFF
        return Melding(b.getInt(4), if (lang) modus else 200, h[12].toInt() and 0xFF, kropp.copyOf(del), kropp.copyOfRange(del, lengde), if (lang) -1 else modus)
    }

    private fun tekst(m: Melding): String {
        val forsok = sequence {
            if (m.modus < 0 || m.modus == 0xDD02 || m.modus == 0xDD03) if (nokkel != null) yield(aes(Cipher.DECRYPT_MODE, m.tekst))
            yield(xor(m.tekst, m.kanal))
            yield(m.tekst)
        }
        return forsok.map { it.toString(Charsets.UTF_8) }.firstOrNull { it.trimStart().startsWith("<?xml") }.orEmpty()
    }

    private fun aes(modus: Int, b: ByteArray): ByteArray {
        if (b.isEmpty()) return b
        return Cipher.getInstance("AES/CFB/NoPadding").run {
            init(modus, nokkel, IvParameterSpec(IV))
            doFinal(b)
        }
    }

    companion object {
        private const val VERT = 250
        private const val MAGI = 0x0ABCDEF0
        private const val IGAM = 0x0FEDCBA0
        private const val MAKS = 64 shl 20
        private const val XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" ?>\n"
        private val OK = setOf(0, 200, 201, 300)
        private val IV = "0123456789abcdef".toByteArray()
        private val XOR = intArrayOf(0x1F, 0x2D, 0x3C, 0x4B, 0x5A, 0x69, 0x78, 0xFF)

        fun xor(b: ByteArray, kanal: Int) = ByteArray(b.size) { (b[it].toInt() xor XOR[(kanal + it) % 8] xor kanal).toByte() }

        fun md5(t: String) = MessageDigest.getInstance("MD5").digest(t.toByteArray()).joinToString("") { "%02X".format(it) }.take(31)

        fun felt(xml: String, navn: String) = Regex("<$navn>([^<]*)</$navn>").find(xml)?.groupValues?.get(1)?.trim()?.ifEmpty { null }

        private fun innlogging(bruker: String, passord: String) = """$XML<body>
<LoginUser version="1.1">
<userName>$bruker</userName>
<password>$passord</password>
<userVer>1</userVer>
</LoginUser>
<LoginNet version="1.1">
<type>LAN</type>
<udpPort>0</udpPort>
</LoginNet>
</body>
"""

        private fun foresporsel(fra: LocalDateTime, til: LocalDateTime, strom: String, hoy: Boolean, uid: String?) = """$XML<body>
<FileInfoList version="1.1">
<FileInfo>
${if (uid != null) "<uid>$uid</uid>\n" else ""}<logicChnBitmap>255</logicChnBitmap>
<channelId>0</channelId>
<supportSub>${if (hoy) 0 else 1}</supportSub>
<streamType>$strom</streamType>
${tid("startTime", fra)}
${tid("endTime", til)}
</FileInfo>
</FileInfoList>
</body>
"""

        private fun tid(navn: String, t: LocalDateTime) = "<$navn>\n<year>${t.year}</year>\n<month>${t.monthValue}</month>\n<day>${t.dayOfMonth}</day>\n" +
            "<hour>${t.hour}</hour>\n<minute>${t.minute}</minute>\n<second>${t.second}</second>\n</$navn>"
    }
}
