package me.arnee.logg

import android.content.Context
import java.io.File
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneId
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object Lager {
    private fun prefs(k: Context) = k.getSharedPreferences("logg", Context.MODE_PRIVATE)

    private fun mappe(k: Context) = File(k.filesDir, "logg").apply { mkdirs() }

    fun venter(k: Context) = File(k.filesDir, "venter").apply { mkdirs() }

    fun ventende(k: Context): List<File> = venter(k).listFiles { f -> f.name.endsWith(".wav") }.orEmpty().sortedBy { it.name }

    fun dag(k: Context, navn: String) = File(mappe(k), navn)

    fun dager(k: Context): List<File> = mappe(k).listFiles { f -> f.name.endsWith(".txt") }.orEmpty().sortedByDescending { it.name }

    @Synchronized
    fun skriv(k: Context, tid: Long, tekst: String, fortsett: Boolean = false) {
        val nar = Instant.ofEpochMilli(tid).atZone(ZoneId.systemDefault())
        val fil = File(mappe(k), "${nar.toLocalDate()}.txt")
        if (fortsett && prefs(k).getLong("sist", 0) == tid && fil.exists()) {
            fil.writeText("${fil.readText().trimEnd()} ${tekst.trim()}\n\n")
        } else {
            val klokka = "%02d:%02d".format(nar.hour, nar.minute)
            fil.appendText("$klokka\n${tekst.trim()}\n\n")
        }
        prefs(k).edit().putLong("sist", tid).apply()
    }

    fun adresse(k: Context) = prefs(k).getString("adresse", "").orEmpty()

    fun nokkel(k: Context) = prefs(k).getString("nokkel", "").orEmpty()

    fun harNokkel(k: Context) = prefs(k).contains("nokkel")

    fun settOppsett(k: Context, adresse: String, nokkel: String?) {
        val e = prefs(k).edit().putString("adresse", adresse)
        if (nokkel != null) e.putString("nokkel", nokkel)
        e.apply()
    }

    fun glemKode(k: Context) = prefs(k).edit().remove("kode").apply()

    fun harKode(k: Context) = prefs(k).contains("kode")

    private fun hash(kode: String, salt: ByteArray): String {
        val spec = PBEKeySpec(kode.toCharArray(), salt, 120_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded.joinToString("") { "%02x".format(it) }
    }

    fun settKode(k: Context, kode: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs(k).edit().putString("salt", salt.joinToString("") { "%02x".format(it) }).putString("kode", hash(kode, salt)).putInt("feil", 0).apply()
    }

    fun sjekk(k: Context, kode: String): Boolean {
        val p = prefs(k)
        val salt = p.getString("salt", "").orEmpty().chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val riktig = hash(kode, salt) == p.getString("kode", null)
        p.edit().putInt("feil", if (riktig) 0 else p.getInt("feil", 0) + 1).putLong("sistFeil", if (riktig) 0 else System.currentTimeMillis()).apply()
        return riktig
    }

    fun vent(k: Context): Long {
        val p = prefs(k)
        val feil = p.getInt("feil", 0)
        if (feil < 5) return 0
        val sekunder = 30L shl minOf(feil - 5, 6)
        return maxOf(0, p.getLong("sistFeil", 0) + sekunder * 1000 - System.currentTimeMillis())
    }
}

object Laas {
    private var apen = false
    private var borte = 0L

    fun lukket(k: Context) = !Lager.harKode(k) || !apen

    fun lasOpp() {
        apen = true
    }

    fun ute() {
        borte = System.currentTimeMillis()
    }

    fun inne() {
        if (borte > 0 && System.currentTimeMillis() - borte > 60_000) apen = false
        borte = 0
    }
}
