package me.arnee.pc

import java.net.HttpURLConnection
import java.net.URL
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

object Av {
    fun adresse(raa: String): String {
        val a = raa.trim().trimEnd('/').removePrefix("http://")
        if (a.isEmpty()) return ""
        return "http://" + if (Regex(":\\d+$").containsMatchIn(a)) a else "$a:7777"
    }

    fun nokkel(passord: String): String {
        val spec = PBEKeySpec(passord.toCharArray(), "arnee-pc-av".toByteArray(), 200_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded.joinToString("") { "%02x".format(it) }
    }

    private fun apne(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 3_000
        readTimeout = 5_000
    }

    fun status(adresse: String): String? = runCatching {
        val c = apne(adresse(adresse) + "/status")
        if (c.responseCode != 200) return null
        JSONObject(c.inputStream.bufferedReader().use { it.readText() }).optString("navn").ifEmpty { "PC-en" }
    }.getOrNull()

    fun slaAv(adresse: String, nokkel: String) {
        val tid = System.currentTimeMillis() / 1000
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(nokkel.chunked(2).map { it.toInt(16).toByte() }.toByteArray(), "HmacSHA256")) }
        val signatur = mac.doFinal("av:$tid".toByteArray()).joinToString("") { "%02x".format(it) }
        val c = apne(adresse(adresse) + "/av")
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        c.outputStream.use { it.write(JSONObject().put("tid", tid).put("signatur", signatur).toString().toByteArray()) }
        if (c.responseCode != 200) {
            val feil = runCatching { JSONObject(c.errorStream.bufferedReader().use { it.readText() }).optString("feil") }.getOrNull()
            throw IllegalStateException(feil?.ifEmpty { null } ?: "PC-en svarte ${c.responseCode}")
        }
    }
}
