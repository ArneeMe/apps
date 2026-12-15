package me.arnee.chat

import android.content.Context
import java.io.File
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object Lager {
    private fun prefs(k: Context) = k.getSharedPreferences("chat", Context.MODE_PRIVATE)

    private fun mappe(k: Context) = File(k.filesDir, "samtaler").apply { mkdirs() }

    class Kort(val id: String, val tittel: String, val sist: String, val endret: Long)

    private val skriver = java.util.concurrent.Executors.newSingleThreadExecutor()

    fun liste(k: Context): List<Kort> = mappe(k).listFiles { f -> f.name.endsWith(".json") && !f.name.endsWith(".kort.json") }.orEmpty()
        .sortedByDescending { it.lastModified() }
        .mapNotNull { f ->
            val id = f.name.removeSuffix(".json")
            val kort = File(mappe(k), "$id.kort.json")
            runCatching {
                if (kort.exists() && kort.lastModified() >= f.lastModified()) {
                    val o = Json.les(kort.readText()) as J.Obj
                    Kort(id, o.tekst("tittel"), o.tekst("sist"), f.lastModified())
                } else {
                    les(k, id)?.let { s -> skrivKort(k, s); Kort(id, s.tittel, sist(s), f.lastModified()) }
                }
            }.getOrNull()
        }

    private fun sist(s: Samtale) = s.tekst.takeLast(400).split("\n\n").lastOrNull { it.isNotBlank() && it.trim() != Samtale.PLASS }?.replace('\n', ' ')?.removePrefix("> ")?.take(80).orEmpty()

    private fun skrivKort(k: Context, s: Samtale) {
        val o = J.Obj()
        o["tittel"] = J.Str(s.tittel)
        o["sist"] = J.Str(sist(s))
        File(mappe(k), "${s.id}.kort.json").writeText(Json.skriv(o, innrykk = false))
    }

    fun les(k: Context, id: String): Samtale? = runCatching {
        skriver.submit {}.get()
        Samtale(id, Json.les(File(mappe(k), "$id.json").readText()) as J.Obj)
    }.getOrNull()

    @Synchronized
    fun lagre(k: Context, s: Samtale) = skriv(k, s.id, Json.skriv(s.rot), s)

    fun lagreSenere(k: Context, s: Samtale) {
        val tekst = Json.skriv(s.rot)
        val kopi = Samtale(s.id, J.Obj().apply { this["title"] = J.Str(s.tittel); this["storySoFar"] = J.Str(s.tekst.takeLast(400)) })
        val app = k.applicationContext
        skriver.execute { skriv(app, s.id, tekst, kopi) }
    }

    @Synchronized
    private fun skriv(k: Context, id: String, tekst: String, s: Samtale) {
        val f = File(mappe(k), "$id.json")
        val ny = File(mappe(k), "$id.json.ny")
        ny.writeText(tekst)
        ny.renameTo(f)
        skrivKort(k, s)
    }

    fun slett(k: Context, id: String) {
        File(mappe(k), "$id.json").delete()
        File(mappe(k), "$id.kort.json").delete()
        File(mappe(k), "$id.minner").delete()
        prefs(k).edit().remove("notert_$id").remove("lengde_$id").apply()
    }

    fun lesMinner(k: Context, id: String): MutableMap<String, FloatArray> {
        val m = java.util.concurrent.ConcurrentHashMap<String, FloatArray>()
        runCatching {
            java.io.DataInputStream(File(mappe(k), "$id.minner").inputStream().buffered()).use { inn ->
                repeat(inn.readInt()) {
                    val nokkel = inn.readUTF()
                    m[nokkel] = FloatArray(inn.readInt()) { inn.readFloat() }
                }
            }
        }
        return m
    }

    fun lagreMinner(k: Context, id: String, m: Map<String, FloatArray>) {
        val ny = File(mappe(k), "$id.minner.ny")
        java.io.DataOutputStream(ny.outputStream().buffered()).use { ut ->
            val alle = m.entries.toList()
            ut.writeInt(alle.size)
            for ((nokkel, v) in alle) {
                ut.writeUTF(nokkel)
                ut.writeInt(v.size)
                v.forEach { ut.writeFloat(it) }
            }
        }
        ny.renameTo(File(mappe(k), "$id.minner"))
    }

    fun nyId() = System.currentTimeMillis().toString(36) + (1..4).map { "abcdefghijklmnopqrstuvwxyz".random() }.joinToString("")

    fun importer(k: Context, tekst: String): Samtale {
        val rot = Json.les(tekst) as? J.Obj ?: throw IllegalArgumentException("Fila er ikke en samtale.")
        if (rot["storySoFar"] !is J.Str) throw IllegalArgumentException("Fila er ikke en samtale.")
        rot.tekst("format").takeIf { it.isNotEmpty() }?.let { prefs(k).edit().putString("format", it).apply() }
        val s = Samtale(nyId(), rot)
        settNotert(k, s, if (s.notat("Tidslinje").isNotBlank()) s.turer else 0)
        lagre(k, s)
        return s
    }

    fun format(k: Context) = prefs(k).getString("format", null)

    fun notert(k: Context, s: Samtale) = prefs(k).getInt("notert_${s.id}", 0)

    fun settNotert(k: Context, s: Samtale, turer: Int) = prefs(k).edit().putInt("notert_${s.id}", turer).apply()

    fun oppsummert(k: Context, s: Samtale) = prefs(k).getInt("oppsum_${s.id}", -1)

    fun settOppsummert(k: Context, s: Samtale, nr: Int) = prefs(k).edit().putInt("oppsum_${s.id}", nr).apply()

    fun bygg(k: Context, s: Samtale) = prefs(k).getBoolean("bygg_${s.id}", false)

    fun settBygg(k: Context, s: Samtale, pa: Boolean) = prefs(k).edit().putBoolean("bygg_${s.id}", pa).apply()

    fun adresse(k: Context) = prefs(k).getString("adresse", "").orEmpty()

    fun modell(k: Context) = prefs(k).getString("modell", "").orEmpty()

    fun notater(k: Context, s: Samtale): Boolean {
        val p = prefs(k)
        if (p.contains("notater_${s.id}")) return p.getBoolean("notater_${s.id}", false)
        return Samtale.AUTO.any { s.notat(it).isNotBlank() }
    }

    fun settNotater(k: Context, s: Samtale, pa: Boolean) = prefs(k).edit().putBoolean("notater_${s.id}", pa).apply()

    fun lengde(k: Context, s: Samtale) = prefs(k).getString("lengde_${s.id}", if (notater(k, s)) "kort" else "").orEmpty()

    fun tekst(k: Context) = when (prefs(k).getString("tekst", "liten")) {
        "liten" -> me.arnee.design.WaddleTokens.TEXT_SM
        "stor" -> me.arnee.design.WaddleTokens.TEXT_LG
        else -> me.arnee.design.WaddleTokens.TEXT_BASE
    }

    fun tekstNavn(k: Context) = prefs(k).getString("tekst", "liten") ?: "liten"

    fun instruks(k: Context) = prefs(k).getString("instruks", "Svar relativt kort, og bruk mye dialog.").orEmpty()

    fun settLengde(k: Context, s: Samtale, v: String) = prefs(k).edit().putString("lengde_${s.id}", v).apply()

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
