package me.arnee.koder

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONException
import org.json.JSONObject

class Kopinokkel(val salt: ByteArray, val runder: Int, val nokkel: ByteArray)

object Kopi {
    private const val FORMAT = "me.arnee.koder"
    private const val RUNDER = 600_000

    private fun tilfeldig(n: Int) = ByteArray(n).also { SecureRandom().nextBytes(it) }

    private fun avled(passord: String, salt: ByteArray, runder: Int) = Kopinokkel(
        salt, runder,
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(passord.toCharArray(), salt, runder, 256)).encoded,
    )

    fun nyNokkel(passord: String) = avled(passord, tilfeldig(16), RUNDER)

    fun lukk(koder: List<Kode>, n: Kopinokkel): String {
        val iv = tilfeldig(12)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(n.nokkel, "AES"), GCMParameterSpec(128, iv)) }
        val b = Base64.getEncoder()
        return JSONObject()
            .put("format", FORMAT).put("versjon", 1).put("runder", n.runder)
            .put("salt", b.encodeToString(n.salt)).put("iv", b.encodeToString(iv))
            .put("data", b.encodeToString(c.doFinal(Kode.tilJson(koder).toByteArray())))
            .toString(2)
    }

    fun er(tekst: String) = runCatching { JSONObject(tekst).optString("format") == FORMAT }.getOrDefault(false)

    fun apne(tekst: String, passord: String): List<Kode>? = apne(tekst) { salt, runder -> avled(passord, salt, runder) }

    fun apne(tekst: String, nokkel: Kopinokkel): List<Kode>? = apne(tekst) { _, _ -> nokkel }

    private fun apne(tekst: String, nokkel: (ByteArray, Int) -> Kopinokkel): List<Kode>? = try {
        val j = JSONObject(tekst)
        val b = Base64.getDecoder()
        val runder = j.getInt("runder")
        require(j.getInt("versjon") == 1 && runder in 1..10_000_000)
        val n = nokkel(b.decode(j.getString("salt")), runder)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(n.nokkel, "AES"), GCMParameterSpec(128, b.decode(j.getString("iv")))) }
        Kode.fraJson(String(c.doFinal(b.decode(j.getString("data")))))
    } catch (e: GeneralSecurityException) {
        null
    } catch (e: JSONException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }
}
