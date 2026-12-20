package me.arnee.logg

import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

object Server {
    fun adresse(raa: String): String {
        val a = raa.trim().trimEnd('/').removePrefix("http://")
        if (a.isEmpty()) return ""
        return "http://" + if (Regex(":\\d+$").containsMatchIn(a)) a else "$a:7778"
    }

    fun nokkel(passord: String): String {
        val spec = PBEKeySpec(passord.toCharArray(), "arnee-logg".toByteArray(), 200_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded.joinToString("") { "%02x".format(it) }
    }

    private fun apne(url: String, lese: Int) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 3_000
        readTimeout = lese
    }

    fun status(adresse: String): String? = runCatching {
        val c = apne(adresse(adresse) + "/status", 5_000)
        if (c.responseCode != 200) return null
        JSONObject(c.inputStream.bufferedReader().use { it.readText() }).optString("navn").ifEmpty { "PC-en" }
    }.getOrNull()

    fun tekst(adresse: String, nokkel: String, lyd: ByteArray): String =
        send(adresse, nokkel, "/tekst", "logg", lyd, "audio/wav").optString("tekst")

    fun felter(adresse: String, nokkel: String, tekst: String, felter: Map<String, String>): Map<String, String> {
        val kropp = JSONObject().put("tekst", tekst).put("felter", JSONObject(felter)).toString().toByteArray()
        val svar = send(adresse, nokkel, "/felter", "felter", kropp, "application/json").getJSONObject("felter")
        return felter.keys.associateWith { svar.optString(it) }
    }

    private fun send(adresse: String, nokkel: String, sti: String, hva: String, kropp: ByteArray, type: String): JSONObject {
        val tid = System.currentTimeMillis() / 1000
        val sum = MessageDigest.getInstance("SHA-256").digest(kropp).joinToString("") { "%02x".format(it) }
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(nokkel.chunked(2).map { it.toInt(16).toByte() }.toByteArray(), "HmacSHA256")) }
        val signatur = mac.doFinal("$hva:$tid:$sum".toByteArray()).joinToString("") { "%02x".format(it) }
        val c = apne(adresse(adresse) + sti, 300_000)
        c.requestMethod = "POST"
        c.doOutput = true
        c.setFixedLengthStreamingMode(kropp.size)
        c.setRequestProperty("Content-Type", type)
        c.setRequestProperty("X-Tid", tid.toString())
        c.setRequestProperty("X-Signatur", signatur)
        c.outputStream.use { it.write(kropp) }
        if (c.responseCode != 200) {
            val feil = runCatching { JSONObject(c.errorStream.bufferedReader().use { it.readText() }).optString("feil") }.getOrNull()
            throw IllegalStateException(feil?.ifEmpty { null } ?: "PC-en svarte ${c.responseCode}")
        }
        return JSONObject(c.inputStream.bufferedReader().use { it.readText() })
    }
}
