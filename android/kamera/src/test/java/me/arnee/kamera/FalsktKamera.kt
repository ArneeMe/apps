package me.arnee.kamera

import java.io.Closeable
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Base64
import java.util.Collections
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

class FalsktKamera(private val passord: String = "hemmelig\"1", private val video: Map<String, Kodek> = emptyMap(), private val retning: Boolean = true) : Closeable {
    private val http = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    private val rtsp = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    val kall: MutableList<JSONObject> = Collections.synchronizedList(ArrayList())
    val innstillinger = JSONObject("""{
        "GetIsp":{"Isp":{"channel":0,"dayNight":"Auto","antiFlicker":"Off","rotation":1,"mirroring":1,"exposure":"Auto"}},
        "GetOsd":{"Osd":{"channel":0,"bgcolor":0,"osdChannel":{"enable":1,"name":"Kamera","pos":"Lower Right"},"osdTime":{"enable":1,"pos":"Top Center"},"watermark":1}},
        "GetWhiteLed":{"WhiteLed":{"channel":0,"state":0,"mode":1,"bright":80}},
        "GetEnc":{"Enc":{"channel":0,"audio":1,"mainStream":{"bitRate":6144}}}
    }""")
    val spurt: MutableList<String> = Collections.synchronizedList(ArrayList())
    var fil = mp4(299_000)
    val port get() = http.localPort
    val rtspPort get() = rtsp.localPort
    var mediePort = ServerSocket(0).use { it.localPort }
    var toLinser = true
    var bevegelse = 10
    val ai = Collections.synchronizedMap(hashMapOf("people" to 60, "vehicle" to 55))
    var utlopt = false
    var alltidUtlopt = false
    var sender = fil.size
    var henger = false
    var treg = false
    var medLengde = true
    var ekstra = 0
    var bareDownload = false
    val hentet: MutableList<String> = Collections.synchronizedList(ArrayList())
    private var token = 0

    init {
        listOf(http to ::svarHttp, rtsp to ::svarRtsp).forEach { (s, svar) ->
            thread(isDaemon = true) {
                while (!s.isClosed) {
                    val k = runCatching { s.accept() }.getOrNull() ?: break
                    thread(isDaemon = true) { runCatching { k.use { svar(it) } } }
                }
            }
        }
    }

    override fun close() {
        http.close()
        rtsp.close()
    }

    private fun linje(i: InputStream): String? {
        val t = StringBuilder()
        while (true) {
            val b = i.read()
            if (b < 0) return null
            if (b == 10) return t.toString().trimEnd('\r')
            t.append(b.toChar())
        }
    }

    private fun hode(i: InputStream): Pair<String, Map<String, String>>? {
        val forste = linje(i) ?: return null
        val hoder = HashMap<String, String>()
        while (true) {
            val l = linje(i) ?: return null
            if (l.isEmpty()) return forste to hoder
            hoder[l.substringBefore(':').lowercase()] = l.substringAfter(':').trim()
        }
    }

    private fun svarHttp(s: Socket) {
        val inn = s.getInputStream().buffered()
        val (forste, hoder) = hode(inn) ?: return
        val sporring = forste.split(" ")[1].substringAfter('?').split("&").associate { it.substringBefore('=') to it.substringAfter('=') }
        val ut = s.getOutputStream()
        val cmd = sporring["cmd"]
        if (cmd == "Download" || cmd == "Playback") {
            hentet += cmd
            check(sporring["token"] == "t$token")
            check(URLDecoder.decode(sporring["source"], "UTF-8") == "Mp4Record/2026-12-24/Rec S.mp4")
            if (bareDownload && cmd == "Playback") {
                ut.write("HTTP/1.1 200 OK\r\nContent-Type: video/x-flv\r\nConnection: close\r\n\r\nFLV".toByteArray())
                return
            }
            ut.write("HTTP/1.1 200 OK\r\nContent-Type: apolication/octet-stream\r\n${if (medLengde) "Content-Length: ${fil.size + ekstra}\r\n" else ""}Connection: close\r\n\r\n".toByteArray())
            ut.write(fil, 0, minOf(sender, fil.size))
            if (henger) Thread.sleep(3000)
            return
        }
        val kropp = ByteArray(hoder["content-length"]!!.toInt()).also { java.io.DataInputStream(inn).readFully(it) }
        val k = JSONArray(String(kropp)).getJSONObject(0)
        kall += k
        val svar = JSONArray().put(api(k, sporring["token"].orEmpty())).toString().toByteArray()
        ut.write("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: ${svar.size}\r\nConnection: close\r\n\r\n".toByteArray() + svar)
    }

    private fun api(k: JSONObject, t: String): JSONObject {
        val cmd = k.getString("cmd")
        val p = k.getJSONObject("param")
        fun feil(kode: Int, detalj: String) = JSONObject("""{"cmd":"$cmd","code":1,"error":{"rspCode":$kode,"detail":"$detalj"}}""")
        fun ok(verdi: String) = JSONObject("""{"cmd":"$cmd","code":0,"value":$verdi}""")
        if (cmd == "Login") {
            if (p.getJSONObject("User").getString("password") != passord) return feil(-7, "login failed")
            return ok("""{"Token":{"leaseTime":3600,"name":"t${++token}"}}""")
        }
        if (utlopt || alltidUtlopt || t != "t$token") {
            utlopt = false
            return feil(-6, "please login first")
        }
        return when (cmd) {
            "GetDevInfo" -> ok("""{"DevInfo":{"model":"Reolink TrackMix WiFi","firmVer":"v3.0"}}""")
            "GetAbility" -> ok("""{"Ability":{"abilityChn":[{"ptzType":{"permit":7,"ver":2},"ptzPreset":{"permit":7,"ver":1},"recReplay":{"permit":7,"ver":1},"supportAutoTrackStream":{"permit":6,"ver":${if (toLinser) 1 else 0}}}]}}""")
            "GetNetPort" -> ok("""{"NetPort":{"rtspEnable":1,"rtspPort":$rtspPort,"mediaPort":$mediePort}}""")
            "GetRtspUrl" -> if (p.getInt("channel") == 0) ok("""{"rtspUrl":{"channel":0,"mainStream":"rtsp://203.0.113.9:554/h265Preview_01_main","subStream":"rtsp://203.0.113.9:554/h264Preview_01_sub"}}""") else feil(-4, "param error")
            "GetPtzCurPos" -> if (retning) ok("""{"PtzCurPos":{"channel":0,"Ppos":1200,"Tpos":300}}""") else feil(-9, "not support")
            "GetPtzPreset" -> ok("""{"PtzPreset":[{"channel":0,"enable":1,"id":0,"name":"Port"},{"channel":0,"enable":0,"id":1,"name":""}]}""")
            "GetHddInfo" -> ok("""{"HddInfo":[{"capacity":1000,"mount":1,"format":1,"size":10}]}""")
            in INNSTILLINGER -> JSONObject("""{"cmd":"$cmd","code":0}""").put("value", innstillinger.getJSONObject(cmd)).put("range", JSONObject("""{"Isp":{"dayNight":["Auto","Color","Black&White"],"rotation":"boolean"},"Osd":{"osdTime":{"pos":["Upper Left","Top Center","Ny plass"]}}}"""))
            "SetIsp", "SetOsd", "SetEnc", "SetWhiteLed" -> {
                val gammel = innstillinger.getJSONObject(cmd.replace("Set", "Get"))
                if (!treg) p.keys().forEach { k -> p.getJSONObject(k).let { ny -> ny.keys().forEach { gammel.getJSONObject(k).put(it, ny.get(it)) } } }
                ok("""{"rspCode":200}""")
            }
            "GetMdAlarm" -> ok("""{"MdAlarm":{"channel":0,"useNewSens":1,"newSens":{"sensDef":$bevegelse},"sens":[{"id":0,"sensitivity":9}]}}""")
            "GetAiAlarm" -> ai[p.getString("ai_type")]?.let { ok("""{"AiAlarm":{"channel":0,"ai_type":"${p.getString("ai_type")}","sensitivity":$it,"stay_time":0}}""") } ?: feil(-9, "not support")
            "SetMdAlarm" -> ok("""{"rspCode":200}""").also { bevegelse = p.getJSONObject("MdAlarm").getJSONObject("newSens").getInt("sensDef") }
            "SetAiAlarm" -> ok("""{"rspCode":200}""").also { p.getJSONObject("AiAlarm").run { ai[getString("ai_type")] = getInt("sensitivity") } }
            "PtzCtrl", "SetPtzPreset", "Logout" -> ok("""{"rspCode":200}""")
            "Search" -> if (p.getJSONObject("Search").getInt("onlyStatus") == 1) {
                ok("""{"SearchResult":{"channel":0,"Status":[{"mon":12,"table":"0000000000000000000000010000001","year":2026}]}}""")
            } else {
                val dag = p.getJSONObject("Search").getJSONObject("StartTime").getInt("day")
                ok("""{"SearchResult":{"channel":0,"File":[{"StartTime":{"day":$dag,"hour":1,"min":2,"mon":12,"sec":3,"year":2026},"EndTime":{"day":$dag,"hour":1,"min":2,"mon":12,"sec":33,"year":2026},"name":"Mp4Record/2026-12-24/Rec S.mp4","size":"300000","type":"sub"}]}}""")
            }
            else -> feil(-9, "not support")
        }
    }

    private fun md5(t: String) = MessageDigest.getInstance("MD5").digest(t.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun svarRtsp(s: Socket) {
        val inn = s.getInputStream().buffered()
        val ut = s.getOutputStream()
        var kodek = Kodek.H264
        while (true) {
            val (forste, hoder) = hode(inn) ?: return
            val (metode, uri) = forste.split(" ")
            spurt += "$metode $uri"
            fun svar(kode: String, ekstra: String = "", kropp: String = "") =
                ut.write("RTSP/1.0 $kode\r\nCSeq: ${hoder["cseq"]}\r\n${ekstra}Content-Length: ${kropp.length}\r\n\r\n$kropp".toByteArray())
            if (metode == "OPTIONS") {
                svar("200 OK", "Public: OPTIONS, DESCRIBE, SETUP, PLAY, GET_PARAMETER\r\n")
                continue
            }
            val riktig = md5("${md5("admin:Reolink:$passord")}:abc:${md5("$metode:$uri")}")
            if (hoder["authorization"]?.contains("response=\"$riktig\"") != true) {
                svar("401 Unauthorized", "WWW-Authenticate: Digest realm=\"Reolink\", nonce=\"abc\"\r\n")
                continue
            }
            when (metode) {
                "DESCRIBE" -> {
                    val funnet = video[uri.substringAfterLast('/')]
                    if (funnet == null) {
                        svar("404 Not Found")
                        continue
                    }
                    kodek = funnet
                    svar("200 OK", "Content-Base: $uri/\r\nContent-Type: application/sdp\r\n", sdp(kodek))
                }
                "SETUP" -> {
                    check(uri.endsWith("/track1"))
                    svar("200 OK", "Session: 42;timeout=60\r\nTransport: RTP/AVP/TCP;unicast;interleaved=0-1\r\n")
                }
                "PLAY" -> {
                    check(hoder["session"] == "42")
                    svar("200 OK")
                    rtp(kodek).forEach { ut.write(byteArrayOf('$'.code.toByte(), 0, (it.size shr 8).toByte(), it.size.toByte()) + it) }
                    ut.flush()
                    return
                }
            }
        }
    }

    companion object {
        val INNSTILLINGER = setOf("GetIsp", "GetOsd", "GetWhiteLed", "GetEnc")

        fun boks(type: String, n: Int) = java.nio.ByteBuffer.allocate(8 + n).putInt(8 + n).put(type.toByteArray()).array()

        fun mp4(data: Int) = boks("ftyp", 16) + boks("moov", 900) + boks("mdat", data)

        fun naler(kodek: Kodek): List<ByteArray> {
            val d = FalsktKamera::class.java.getResource("/test.${kodek.name.lowercase()}")!!.readBytes()
            val starter = (0..d.size - 3).filter { d[it] == 0.toByte() && d[it + 1] == 0.toByte() && d[it + 2] == 1.toByte() }
            return starter.mapIndexed { i, s ->
                var til = starter.getOrNull(i + 1) ?: d.size
                while (i + 1 < starter.size && d[til - 1] == 0.toByte()) til--
                d.copyOfRange(s + 3, til)
            }
        }

        fun type(kodek: Kodek, n: ByteArray) = if (kodek == Kodek.H264) n[0].toInt() and 0x1F else (n[0].toInt() shr 1) and 0x3F

        fun sdp(kodek: Kodek): String {
            fun b64(t: Int) = Base64.getEncoder().encodeToString(naler(kodek).first { type(kodek, it) == t })
            val fmtp = if (kodek == Kodek.H264) "packetization-mode=1; sprop-parameter-sets=${b64(7)},${b64(8)}" else "sprop-vps=${b64(32)}; sprop-sps=${b64(33)}; sprop-pps=${b64(34)}"
            return "v=0\r\no=- 0 0 IN IP4 0.0.0.0\r\ns=-\r\na=control:*\r\nm=audio 0 RTP/AVP 97\r\na=rtpmap:97 MPEG4-GENERIC/16000\r\na=control:track2\r\n" +
                "m=video 0 RTP/AVP 96\r\na=rtpmap:96 ${kodek.name}/90000\r\na=fmtp:96 $fmtp\r\na=control:track1\r\n"
        }

        fun rtp(kodek: Kodek, maks: Int = 500): List<ByteArray> {
            var nr = 65530
            var tid = 0xFFFFF000L
            val ut = ArrayList<ByteArray>()
            fun pakke(kropp: ByteArray, slutt: Boolean) {
                val h = byteArrayOf(0x80.toByte(), (96 or if (slutt) 0x80 else 0).toByte(), (nr shr 8).toByte(), nr.toByte(), (tid shr 24).toByte(), (tid shr 16).toByte(), (tid shr 8).toByte(), tid.toByte(), 0, 0, 0, 1)
                nr = (nr + 1) and 0xFFFF
                ut += h + kropp
            }
            val alle = naler(kodek)
            fun bilde(n: ByteArray) = type(kodek, n) in if (kodek == Kodek.H264) 1..5 else 0..31
            fun forste(n: ByteArray) = n[if (kodek == Kodek.H264) 1 else 2] < 0
            alle.forEachIndexed { i, n ->
                val neste = alle.drop(i + 1).firstOrNull(::bilde)
                val slutt = bilde(n) && (neste == null || forste(neste))
                if (n.size <= maks) {
                    pakke(n, slutt)
                } else {
                    val hopp = if (kodek == Kodek.H264) 1 else 2
                    val biter = n.drop(hopp).chunked(maks)
                    biter.forEachIndexed { j, b ->
                        val fu = (if (j == 0) 0x80 else 0) or (if (j == biter.lastIndex) 0x40 else 0) or type(kodek, n)
                        val hode = if (kodek == Kodek.H264) byteArrayOf(((n[0].toInt() and 0xE0) or 28).toByte(), fu.toByte()) else byteArrayOf(((n[0].toInt() and 0x81) or (49 shl 1)).toByte(), n[1], fu.toByte())
                        pakke(hode + b.toByteArray(), slutt && j == biter.lastIndex)
                    }
                }
                if (slutt) tid = (tid + 9000) and 0xFFFFFFFFL
            }
            return ut
        }
    }
}
