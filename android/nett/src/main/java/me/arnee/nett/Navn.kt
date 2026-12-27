package me.arnee.nett

import java.io.ByteArrayOutputStream

object Dns {
    fun sporsmal(ip: String, id: Int): ByteArray {
        val ut = ByteArrayOutputStream()
        ut.write(byteArrayOf((id shr 8).toByte(), id.toByte(), 1, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        (ip.split(".").reversed() + listOf("in-addr", "arpa")).forEach {
            ut.write(it.length)
            ut.write(it.toByteArray())
        }
        ut.write(byteArrayOf(0, 0, 12, 0, 1))
        return ut.toByteArray()
    }

    fun svar(d: ByteArray, id: Int): String? = runCatching {
        fun tall(i: Int) = ((d[i].toInt() and 0xFF) shl 8) or (d[i + 1].toInt() and 0xFF)
        fun navn(start: Int): Pair<String, Int> {
            val deler = ArrayList<String>()
            var i = start
            var etter = -1
            var hopp = 0
            while (true) {
                val n = d[i].toInt() and 0xFF
                if (n == 0) break
                if (n >= 0xC0) {
                    if (etter < 0) etter = i + 2
                    require(++hopp < 20)
                    i = tall(i) and 0x3FFF
                } else {
                    deler += String(d, i + 1, n)
                    i += n + 1
                }
            }
            return deler.joinToString(".") to if (etter < 0) i + 1 else etter
        }
        if (tall(0) != id || d[3].toInt() and 0x0F != 0) return null
        var i = 12
        repeat(tall(4)) { i = navn(i).second + 4 }
        repeat(tall(6)) {
            i = navn(i).second
            val type = tall(i)
            val lengde = tall(i + 8)
            if (type == 12) return navn(i + 10).first.ifEmpty { null }
            i += 10 + lengde
        }
        null
    }.getOrNull()
}

object Porter {
    val NAVN = linkedMapOf(
        21 to "FTP", 22 to "SSH", 23 to "Telnet", 53 to "DNS", 80 to "Nettside", 139 to "Windows-deling", 443 to "Nettside, kryptert", 445 to "Fildeling",
        515 to "Utskrift", 554 to "Video, RTSP", 631 to "Utskrift, IPP", 1400 to "Sonos", 1883 to "MQTT", 3000 to "Nettside, 3000", 3389 to "Fjernskrivebord", 5000 to "Nettside, 5000",
        5900 to "VNC", 7000 to "AirPlay", 7777 to "PC-appen", 7778 to "Logg-appen", 8008 to "Chromecast", 8009 to "Chromecast", 8080 to "Nettside, 8080", 8123 to "Home Assistant", 8443 to "Nettside, 8443",
        9000 to "Reolink eller annet", 9100 to "Utskrift, rå", 11000 to "Bluesound", 11434 to "Ollama", 22000 to "Syncthing", 32400 to "Plex", 62078 to "iPhone eller iPad",
    )
}

object Slag {
    fun av(tjenester: Set<String>, tekst: String, ruter: Boolean, meg: Boolean): Pair<String, String> {
        val t = tekst.lowercase()
        fun har(vararg s: String) = s.any { it in tjenester }
        fun sier(vararg s: String) = s.any { it in t }
        return when {
            meg -> "smartphone" to "Denne telefonen"
            ruter -> "wifi" to "Ruter"
            har("_sonos._tcp", "_musc._tcp") || sier("sonos", "bluesound", "homepod") -> "volume-3" to "Høyttaler"
            har("_ipp._tcp", "_printer._tcp") || sier("printer", "laserjet", "officejet") -> "file-text" to "Skriver"
            sier("chromecast", "bravia", " tv", "tv ", "[tv]", "apple tv", "roku", "shield") || har("_androidtvremote2._tcp") -> "tv" to "TV"
            sier("reolink", "camera", "kamera") -> "webcam" to "Kamera"
            har("_googlecast._tcp", "_spotify-connect._tcp", "_raop._tcp") -> "volume-3" to "Lyd eller skjerm"
            sier("iphone", "ipad", "android", "pixel", "galaxy", "fairphone") -> "smartphone" to "Mobil eller nettbrett"
            har("_smb._tcp", "_ssh._tcp", "_workstation._tcp") || sier("desktop", "laptop", "macbook", "-pc") -> "monitor" to "Datamaskin"
            else -> "box" to ""
        }
    }
}
