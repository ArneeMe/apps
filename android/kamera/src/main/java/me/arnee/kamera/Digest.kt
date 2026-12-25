package me.arnee.kamera

import java.security.MessageDigest
import java.util.Base64

class Digest private constructor(private val realm: String, private val nonce: String, private val opaque: String?, private val algoritme: String?, private val qop: Boolean) : Innlogging {
    private var teller = 0

    override fun svar(metode: String, uri: String, bruker: String, passord: String): String {
        val ha1 = hash("$bruker:$realm:$passord")
        val ha2 = hash("$metode:$uri")
        val deler = mutableListOf("username=${sitat(bruker)}", "realm=${sitat(realm)}", "nonce=${sitat(nonce)}", "uri=${sitat(uri)}")
        if (qop) {
            val nc = "%08x".format(++teller)
            val cnonce = java.util.UUID.randomUUID().toString().take(8)
            deler += listOf("response=\"${hash("$ha1:$nonce:$nc:$cnonce:auth:$ha2")}\"", "qop=auth", "nc=$nc", "cnonce=\"$cnonce\"")
        } else {
            deler += "response=\"${hash("$ha1:$nonce:$ha2")}\""
        }
        if (algoritme != null) deler += "algorithm=$algoritme"
        if (opaque != null) deler += "opaque=${sitat(opaque)}"
        return "Digest " + deler.joinToString(", ")
    }

    private fun hash(tekst: String): String =
        MessageDigest.getInstance(if (algoritme.equals("SHA-256", true)) "SHA-256" else "MD5").digest(tekst.toByteArray())
            .joinToString("") { "%02x".format(it) }

    private fun sitat(t: String) = "\"" + t.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    companion object {
        fun les(hode: String): Digest? {
            if (!hode.startsWith("Digest", true)) return null
            val felt = Regex("(\\w+)=(?:\"([^\"]*)\"|([^,\\s]+))").findAll(hode)
                .associate { it.groupValues[1].lowercase() to it.groupValues[2].ifEmpty { it.groupValues[3] } }
            val algoritme = felt["algorithm"]
            if (algoritme != null && algoritme.uppercase() !in listOf("MD5", "SHA-256")) return null
            return Digest(felt["realm"].orEmpty(), felt["nonce"] ?: return null, felt["opaque"], algoritme, felt["qop"].orEmpty().split(",").any { it.trim() == "auth" })
        }
    }
}

interface Innlogging {
    fun svar(metode: String, uri: String, bruker: String, passord: String): String

    companion object {
        fun velg(hoder: List<String>): Innlogging? =
            hoder.firstNotNullOfOrNull { Digest.les(it) } ?: if (hoder.any { it.startsWith("Basic", true) }) Basic else null
    }
}

private object Basic : Innlogging {
    override fun svar(metode: String, uri: String, bruker: String, passord: String) =
        "Basic " + Base64.getEncoder().encodeToString("$bruker:$passord".toByteArray())
}
