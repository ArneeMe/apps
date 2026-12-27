package me.arnee.koder

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import org.json.JSONArray
import org.json.JSONObject

class Kode(
    val tjeneste: String,
    val konto: String,
    val nokkel: ByteArray,
    val algoritme: String = "SHA1",
    val siffer: Int = 6,
    val periode: Int = 30,
) {
    init {
        require(nokkel.isNotEmpty() && algoritme in ALGORITMER && siffer in 6..8 && periode in 1..3600)
    }

    fun kode(sekunder: Long): String {
        val teller = sekunder / periode
        val mac = Mac.getInstance("Hmac$algoritme").apply { init(SecretKeySpec(nokkel, "Hmac$algoritme")) }
        val h = mac.doFinal(ByteArray(8) { (teller ushr (56 - it * 8)).toByte() })
        val o = h.last().toInt() and 0x0F
        val tall = ((h[o].toInt() and 0x7F) shl 24) or ((h[o + 1].toInt() and 0xFF) shl 16) or ((h[o + 2].toInt() and 0xFF) shl 8) or (h[o + 3].toInt() and 0xFF)
        var deler = 1
        repeat(siffer) { deler *= 10 }
        return (tall % deler).toString().padStart(siffer, '0')
    }

    fun igjen(sekunder: Long) = (periode - sekunder % periode).toInt()

    fun lik(b: Kode) = MessageDigest.isEqual(nokkel, b.nokkel) && algoritme == b.algoritme && siffer == b.siffer && periode == b.periode &&
        tjeneste.equals(b.tjeneste, true) && konto.equals(b.konto, true)

    fun medNavn(tjeneste: String, konto: String) = Kode(tjeneste, konto, nokkel, algoritme, siffer, periode)

    fun json(): JSONObject = JSONObject()
        .put("tjeneste", tjeneste).put("konto", konto).put("nokkel", Base32.skriv(nokkel))
        .put("algoritme", algoritme).put("siffer", siffer).put("periode", periode)

    companion object {
        val ALGORITMER = listOf("SHA1", "SHA256", "SHA512")

        fun fra(j: JSONObject) = Kode(
            j.getString("tjeneste"), j.getString("konto"), Base32.les(j.getString("nokkel"))!!,
            j.getString("algoritme"), j.getInt("siffer"), j.getInt("periode"),
        )

        fun tilJson(koder: List<Kode>) = JSONArray().apply { koder.forEach { put(it.json()) } }.toString()

        fun fraJson(tekst: String): List<Kode> = JSONArray(tekst).let { a -> List(a.length()) { fra(a.getJSONObject(it)) } }

        fun slaSammen(gamle: List<Kode>, nye: List<Kode>) = nye.fold(gamle) { alle, n -> if (alle.any { it.lik(n) }) alle else alle + n }
    }
}

object Base32 {
    private const val TEGN = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun les(tekst: String): ByteArray? {
        val t = tekst.uppercase().filter { !it.isWhitespace() && it != '-' }.trimEnd('=')
        if (t.isEmpty() || t.any { it !in TEGN }) return null
        val ut = ArrayList<Byte>()
        var buffer = 0
        var biter = 0
        for (c in t) {
            buffer = ((buffer shl 5) or TEGN.indexOf(c)) and 0xFFFF
            biter += 5
            if (biter >= 8) {
                biter -= 8
                ut += (buffer shr biter).toByte()
            }
        }
        return ut.toByteArray().takeIf { it.isNotEmpty() }
    }

    fun skriv(data: ByteArray): String {
        val ut = StringBuilder()
        var buffer = 0
        var biter = 0
        for (b in data) {
            buffer = ((buffer shl 8) or (b.toInt() and 0xFF)) and 0xFFFF
            biter += 8
            while (biter >= 5) {
                biter -= 5
                ut.append(TEGN[(buffer shr biter) and 31])
            }
        }
        if (biter > 0) ut.append(TEGN[(buffer shl (5 - biter)) and 31])
        return ut.toString()
    }
}
