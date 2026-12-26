package me.arnee.kamera

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

class FalskBaichuan(private val passord: String, port: Int = 0) : Closeable {
    private val server = ServerSocket(port, 50, InetAddress.getLoopbackAddress())
    val port get() = server.localPort
    val spurt = ArrayList<String>()
    var kodek = Kodek.H265
    var kryptert = 1024
    var kuttEtter = Int.MAX_VALUE
    var avslag = 200

    init {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val s = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { s.use(::betjen) } }
            }
        }
    }

    override fun close() = server.close()

    private fun betjen(s: Socket) {
        val inn = DataInputStream(s.getInputStream().buffered())
        val ut = s.getOutputStream()
        val nonce = "abc-123"
        val nokkel = SecretKeySpec(Baichuan.md5("$nonce-$passord").take(16).toByteArray(), "AES")
        fun aes(modus: Int, b: ByteArray) = Cipher.getInstance("AES/CFB/NoPadding").run {
            init(modus, nokkel, IvParameterSpec("0123456789abcdef".toByteArray()))
            if (b.isEmpty()) b else doFinal(b)
        }
        while (true) {
            val h = ByteArray(20).also(inn::readFully)
            val b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN)
            check(b.getInt(0) == 0x0ABCDEF0)
            val cmd = b.getInt(4)
            val id = b.getInt(12)
            val gammel = h[19] == 0x65.toByte()
            val skille = if (gammel) 0 else Integer.reverseBytes(inn.readInt())
            val kropp = ByteArray(b.getInt(8)).also(inn::readFully)
            fun svar(status: Int, tillegg: ByteArray, data: ByteArray = ByteArray(0)) = ut.write(
                ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).putInt(0x0ABCDEF0).putInt(cmd).putInt(tillegg.size + data.size).putInt(id)
                    .putShort(status.toShort()).putShort(0x6414).putInt(if (data.isEmpty()) 0 else tillegg.size).array() + tillegg + data,
            )
            if (gammel) {
                val xml = Baichuan.xor("<?xml version=\"1.0\" encoding=\"UTF-8\" ?>\n<body>\n<Encryption version=\"1.1\">\n<type>md5</type>\n<nonce>$nonce</nonce>\n</Encryption>\n</body>\n".toByteArray(), h[12].toInt() and 0xFF)
                ut.write(ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN).putInt(0x0ABCDEF0).putInt(cmd).putInt(xml.size).putInt(id).putShort(0xDD12.toShort()).putShort(0x6614).array() + xml)
                continue
            }
            if (cmd == 1) {
                val xml = Baichuan.xor(kropp, 250).decodeToString()
                val riktig = Baichuan.felt(xml, "password") == Baichuan.md5(passord + nonce)
                svar(if (riktig) 200 else 401, if (riktig) Baichuan.xor("<?xml version=\"1.0\" ?>\n<body><DeviceInfo version=\"1.1\"><channelNum>2</channelNum></DeviceInfo></body>".toByteArray(), 250) else ByteArray(0))
                continue
            }
            val xml = aes(Cipher.DECRYPT_MODE, kropp.copyOf(skille)).decodeToString() + aes(Cipher.DECRYPT_MODE, kropp.copyOfRange(skille, kropp.size)).decodeToString()
            spurt += "$cmd $xml"
            when (cmd) {
                114 -> svar(200, aes(Cipher.ENCRYPT_MODE, "<?xml version=\"1.0\" ?>\n<body><Uid><uid>UID1</uid></Uid></body>".toByteArray()))
                143 -> {
                    svar(avslag, ByteArray(0))
                    if (avslag != 200) continue
                    strom(kodek).toList().chunked(40_000).take(kuttEtter).forEach { del ->
                        val d = del.toByteArray()
                        val n = minOf(kryptert, d.size)
                        if (kryptert == 0) return@forEach svar(200, d)
                        val ext = "<?xml version=\"1.0\" ?>\n<Extension version=\"1.1\"><binaryData>1</binaryData><encryptLen>$n</encryptLen></Extension>"
                        svar(200, aes(Cipher.ENCRYPT_MODE, ext.toByteArray()), aes(Cipher.ENCRYPT_MODE, d.copyOf(n)) + d.copyOfRange(n, d.size))
                    }
                    svar(201, ByteArray(0))
                }
                else -> svar(400, ByteArray(0))
            }
        }
    }

    companion object {
        fun strom(kodek: Kodek): ByteArray {
            val ut = ByteArrayOutputStream()
            fun bit(hode: ByteBuffer, d: ByteArray) = ut.write(hode.array() + d + ByteArray((8 - d.size % 8) % 8))
            fun le(n: Int) = ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN)
            ut.write(le(32).put("1001".toByteArray()).putInt(32).putInt(640).putInt(360).array())
            val lyd = FalskBaichuan::class.java.getResource("/test.aac")!!.readBytes().let { d ->
                generateSequence(0) { i -> i + (((d[i + 3].toInt() and 3) shl 11) or ((d[i + 4].toInt() and 0xFF) shl 3) or ((d[i + 5].toInt() and 0xFF) shr 5)) }
                    .takeWhile { it < d.size }.toList().let { s -> s.mapIndexed { i, fra -> d.copyOfRange(fra, s.getOrElse(i + 1) { d.size }) } }
            }.iterator()
            var bilde = ByteArray(0)
            var nr = 0
            var us = 0xFFFF0000L
            val alle = FalsktKamera.naler(kodek)
            fun video(n: ByteArray) = FalsktKamera.type(kodek, n) in if (kodek == Kodek.H264) 1..5 else 0..31
            alle.forEachIndexed { i, n ->
                bilde += Pakker.START + n
                val neste = alle.drop(i + 1).firstOrNull(::video)
                if (!video(n) || neste != null && neste[if (kodek == Kodek.H264) 1 else 2] >= 0) return@forEachIndexed
                bit(le(24 + 4).put((if (nr % 10 == 0) "00dc" else "01dc").toByteArray()).put(kodek.name.toByteArray()).putInt(bilde.size).putInt(4).putInt(us.toInt()).putInt(0).putInt(1_800_000_000), bilde)
                bilde = ByteArray(0)
                nr++
                us = (us + 100_000) and 0xFFFFFFFFL
                repeat(2) { if (lyd.hasNext()) lyd.next().let { a -> bit(le(8).put("05wb".toByteArray()).putShort(a.size.toShort()).putShort(a.size.toShort()), a) } }
            }
            return ut.toByteArray()
        }
    }
}
