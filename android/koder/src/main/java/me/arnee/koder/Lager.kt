package me.arnee.koder

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.IOException
import java.security.KeyStore
import java.util.Base64
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

object Lager {
    private val ko = Executors.newSingleThreadExecutor()

    private fun nokkel(): SecretKey {
        val lager = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (lager.getKey("koder", null) as SecretKey?)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder("koder", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
        }.generateKey()
    }

    private fun skriv(k: Context, navn: String, data: ByteArray) {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, nokkel()) }
        val fil = AtomicFile(File(k.filesDir, navn))
        val ut = fil.startWrite()
        try {
            ut.write(c.iv + c.doFinal(data))
            fil.finishWrite(ut)
        } catch (e: Exception) {
            fil.failWrite(ut)
            throw e
        }
    }

    private fun les(k: Context, navn: String): ByteArray? {
        if (!File(k.filesDir, navn).exists() && !File(k.filesDir, "$navn.bak").exists()) return null
        val d = AtomicFile(File(k.filesDir, navn)).readFully()
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, nokkel(), GCMParameterSpec(128, d, 0, 12)) }
        return c.doFinal(d, 12, d.size - 12)
    }

    fun koder(k: Context): List<Kode> = les(k, "koder.bin")?.let { Kode.fraJson(String(it)) }.orEmpty()

    fun lagre(k: Context, koder: List<Kode>) {
        skriv(k, "koder.bin", Kode.tilJson(koder).toByteArray())
        prefs(k).edit().putBoolean("utdatert", true).apply()
    }

    private fun prefs(k: Context) = k.getSharedPreferences("koder", Context.MODE_PRIVATE)

    fun harKopi(k: Context) = prefs(k).contains("kopi")

    fun kopiert(k: Context) = prefs(k).getLong("kopiert", 0)

    fun utdatert(k: Context) = prefs(k).getBoolean("utdatert", true)

    fun settKopi(k: Context, uri: Uri, n: Kopinokkel) {
        val b = Base64.getEncoder()
        skriv(k, "kopi.bin", JSONObject().put("salt", b.encodeToString(n.salt)).put("runder", n.runder).put("nokkel", b.encodeToString(n.nokkel)).toString().toByteArray())
        prefs(k).edit().putString("kopi", uri.toString()).putBoolean("utdatert", true).apply()
    }

    fun glemKopi(k: Context) {
        File(k.filesDir, "kopi.bin").delete()
        prefs(k).edit().remove("kopi").remove("kopiert").putBoolean("utdatert", true).apply()
    }

    fun kopier(k: Context, ferdig: (Boolean) -> Unit) {
        val app = k.applicationContext
        ko.execute {
            val ok = runCatching {
                val uri = Uri.parse(prefs(app).getString("kopi", null)!!)
                val j = JSONObject(String(les(app, "kopi.bin")!!))
                val b = Base64.getDecoder()
                val n = Kopinokkel(b.decode(j.getString("salt")), j.getInt("runder"), b.decode(j.getString("nokkel")))
                val koder = koder(app)
                val tekst = Kopi.lukk(koder, n)
                (app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()).use { it.write(tekst.toByteArray()) }
                val lest = app.contentResolver.openInputStream(uri)!!.use { it.readBytes() }.toString(Charsets.UTF_8)
                check(Kopi.apne(lest, n)?.size == koder.size)
                prefs(app).edit().putBoolean("utdatert", false).putLong("kopiert", System.currentTimeMillis()).apply()
            }.isSuccess
            Handler(Looper.getMainLooper()).post { ferdig(ok) }
        }
    }

    fun arbeid(r: () -> Unit) = ko.execute(r)
}
