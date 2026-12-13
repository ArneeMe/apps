package me.arnee.chat

import android.content.Context
import java.io.File
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object Lager {
    private fun prefs(k: Context) = k.getSharedPreferences("chat", Context.MODE_PRIVATE)

    private fun mappe(k: Context) = File(k.filesDir, "samtaler").apply { mkdirs() }

    fun liste(k: Context): List<Samtale> = mappe(k).listFiles { f -> f.name.endsWith(".json") }.orEmpty()
        .sortedByDescending { it.lastModified() }
        .mapNotNull { f -> les(k, f.nameWithoutExtension) }

    fun les(k: Context, id: String): Samtale? = runCatching {
        Samtale(id, Json.les(File(mappe(k), "$id.json").readText()) as J.Obj)
    }.getOrNull()

    @Synchronized
    fun lagre(k: Context, s: Samtale) {
        val f = File(mappe(k), "${s.id}.json")
        val ny = File(mappe(k), "${s.id}.json.ny")
        ny.writeText(Json.skriv(s.rot))
        ny.renameTo(f)
    }

    fun slett(k: Context, s: Samtale) {
        File(mappe(k), "${s.id}.json").delete()
        prefs(k).edit().remove("notert_${s.id}").apply()
    }

    fun nyId() = System.currentTimeMillis().toString(36) + (1..4).map { "abcdefghijklmnopqrstuvwxyz".random() }.joinToString("")

    fun importer(k: Context, tekst: String): Samtale {
        val rot = Json.les(tekst) as? J.Obj ?: throw IllegalArgumentException("Fila er ikke en samtale.")
        if (rot["storySoFar"] !is J.Str) throw IllegalArgumentException("Fila er ikke en samtale.")
        rot.tekst("format").takeIf { it.isNotEmpty() }?.let { prefs(k).edit().putString("format", it).apply() }
        val s = Samtale(nyId(), rot)
        settNotert(k, s, s.turer)
        lagre(k, s)
        return s
    }

    fun format(k: Context) = prefs(k).getString("format", null)

    fun notert(k: Context, s: Samtale) = prefs(k).getInt("notert_${s.id}", 0)

    fun settNotert(k: Context, s: Samtale, turer: Int) = prefs(k).edit().putInt("notert_${s.id}", turer).apply()

    fun adresse(k: Context) = prefs(k).getString("adresse", "").orEmpty()

    fun modell(k: Context) = prefs(k).getString("modell", "").orEmpty()

    fun notater(k: Context) = prefs(k).getBoolean("notater", true)

    fun sett(k: Context, nokkel: String, verdi: Any) {
        prefs(k).edit().apply { if (verdi is Boolean) putBoolean(nokkel, verdi) else putString(nokkel, verdi.toString()) }.apply()
    }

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
