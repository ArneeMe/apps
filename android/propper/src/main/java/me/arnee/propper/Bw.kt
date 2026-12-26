package me.arnee.propper

import java.util.UUID

class Svar(val ns: Int, val id: Int, val feil: Int, val hendelse: Boolean, val verdi: Any?)

object Bw {
    val SPOR: UUID = UUID.fromString("ada50ce9-67b8-4a97-9d8e-37e1d083156c")
    val SVAR: UUID = UUID.fromString("cb909093-3559-4b0c-9a7f-3f1773122fdc")
    val HENDELSE: UUID = UUID.fromString("df55d475-9a32-457a-9e20-38cf14e853fb")
    val TJENESTE: UUID = UUID.fromString("85ba93a5-09ac-439a-8cc4-1c3f0cb4f29f")
    val VARSLER: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    const val STOY = 0x03
    const val BATTERI = 0x08
    const val ENHET = 0x05

    fun be(ns: Int, id: Int) = byteArrayOf(4, 0x0B, 0x12, id.toByte(), ns.toByte())

    fun sett(ns: Int, id: Int, verdi: Any): ByteArray {
        val p = pakk(verdi)
        return byteArrayOf((p.size + 6).toByte(), 0x0B, 0x92.toByte(), id.toByte(), ns.toByte(), (p.size and 0xFF).toByte(), (p.size shr 8).toByte()) + p
    }

    fun pakk(v: Any): ByteArray = when (v) {
        is Boolean -> byteArrayOf(if (v) 0xC3.toByte() else 0xC2.toByte())
        is Int -> when (v) {
            in 0..127 -> byteArrayOf(v.toByte())
            in -32..-1 -> byteArrayOf(v.toByte())
            in -128..127 -> byteArrayOf(0xD0.toByte(), v.toByte())
            in 0..255 -> byteArrayOf(0xCC.toByte(), v.toByte())
            else -> byteArrayOf(0xD1.toByte(), (v shr 8).toByte(), v.toByte())
        }
        else -> throw IllegalArgumentException()
    }

    fun les(b: ByteArray): Svar? {
        if (b.size < 4) return null
        val type = b[0].toInt() and 0xFF
        val medData = (b[1].toInt() and 0xFF) == 0x92
        val id = b[2].toInt() and 0xFF
        val ns = b[3].toInt() and 0xFF
        return when (type) {
            0x0C -> {
                if (b.size < 6) return null
                val feil = le16(b, 4)
                Svar(ns, id, feil, false, if (medData && b.size >= 8) runCatching { pakkUt(b, 8).first }.getOrNull() else null)
            }
            0x0D -> Svar(ns, id, 0, true, if (medData && b.size >= 6) runCatching { pakkUt(b, 6).first }.getOrNull() else null)
            else -> null
        }
    }

    private fun le16(b: ByteArray, i: Int) = (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8)

    private fun be16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)

    fun pakkUt(b: ByteArray, start: Int): Pair<Any?, Int> {
        val t = b[start].toInt() and 0xFF
        var i = start + 1
        fun streng(n: Int): Pair<Any?, Int> = String(b, i, n, Charsets.UTF_8) to i + n
        fun liste(n: Int): Pair<Any?, Int> {
            val ut = mutableListOf<Any?>()
            repeat(n) { val (v, neste) = pakkUt(b, i); ut.add(v); i = neste }
            return ut to i
        }
        fun kart(n: Int): Pair<Any?, Int> {
            val ut = mutableMapOf<Any?, Any?>()
            repeat(n) {
                val (k, a) = pakkUt(b, i)
                val (v, c) = pakkUt(b, a)
                ut[k] = v
                i = c
            }
            return ut to i
        }
        return when {
            t <= 0x7F -> t to i
            t >= 0xE0 -> (t - 0x100) to i
            t in 0x80..0x8F -> kart(t and 0x0F)
            t in 0x90..0x9F -> liste(t and 0x0F)
            t in 0xA0..0xBF -> streng(t and 0x1F)
            t == 0xC0 -> null to i
            t == 0xC2 -> false to i
            t == 0xC3 -> true to i
            t == 0xCC -> (b[i].toInt() and 0xFF) to i + 1
            t == 0xCD -> be16(b, i) to i + 2
            t == 0xD0 -> b[i].toInt() to i + 1
            t == 0xD1 -> be16(b, i).toShort().toInt() to i + 2
            t == 0xD9 -> { val n = b[i].toInt() and 0xFF; i++; streng(n) }
            t == 0xC4 -> { val n = b[i].toInt() and 0xFF; i++; b.copyOfRange(i, i + n) to i + n }
            t == 0xDC -> { val n = be16(b, i); i += 2; liste(n) }
            else -> throw IllegalArgumentException()
        }
    }

    fun verdi(m: Modus, gammel: Boolean) = if (gammel) when (m) { Modus.AV -> 1; Modus.LYTT -> 2; Modus.STOY -> 3 } else when (m) { Modus.AV -> 0; Modus.STOY -> 1; Modus.LYTT -> 2 }

    fun modus(v: Int, gammel: Boolean): Modus? = Modus.entries.firstOrNull { verdi(it, gammel) == v }
}

class BwDriver : Driver {
    override val id = "bw"
    override val merke = "Bowers & Wilkins"
    override val transport = Transport.Ble(Bw.SPOR, listOf(Bw.SVAR, Bw.HENDELSE), sok = true)
    override val moduser = listOf(Modus.STOY, Modus.LYTT, Modus.AV)
    private var gammel = false
    private var venter: Modus? = null

    override fun passer(navn: String) = Regex("^(B&W |Bowers.*)?P[ix]\\d", RegexOption.IGNORE_CASE).containsMatchIn(navn.trim())

    override fun passerAnnonse(navn: String, tjenester: List<java.util.UUID>) =
        Bw.TJENESTE in tjenester || Regex("P[ix]\\d|Bowers|B&W|BW", RegexOption.IGNORE_CASE).containsMatchIn(navn)

    override fun start(t: Tilstand): List<ByteArray> {
        gammel = false
        return listOf(Bw.be(Bw.BATTERI, 0x02), Bw.be(Bw.ENHET, 0x01), Bw.be(Bw.STOY, 0x01), Bw.be(Bw.BATTERI, 0x17))
    }

    private fun hex(v: Any?) = when (v) {
        is String -> v.filter { it.isLetterOrDigit() }.uppercase()
        is ByteArray -> v.joinToString("") { "%02X".format(it) }
        else -> null
    }

    override fun oppdater(t: Tilstand) = listOf(Bw.be(Bw.STOY, 0x01), Bw.be(Bw.BATTERI, 0x17))

    override fun settModus(t: Tilstand, m: Modus): List<ByteArray> {
        venter = m
        return listOf(Bw.sett(Bw.STOY, 0x02, Bw.verdi(m, gammel)))
    }

    override fun motta(t: Tilstand, ramme: ByteArray): List<ByteArray> {
        val s = Bw.les(ramme) ?: return emptyList()
        when {
            s.ns == Bw.STOY && s.id == 0x01 && s.feil == 0 -> {
                val v = s.verdi as? Int ?: return emptyList()
                if (v == 3) gammel = true
                t.modus = Bw.modus(v, gammel)
            }
            s.ns == Bw.STOY && s.id == 0x02 -> {
                val ut = mutableListOf<ByteArray>()
                when (s.feil) {
                    0 -> venter = null
                    3 -> t.melding = "Øreproppene er opptatt. Prøv igjen."
                    6, 8 -> if (!gammel) {
                        gammel = true
                        venter?.let { ut.add(Bw.sett(Bw.STOY, 0x02, Bw.verdi(it, true))) }
                    } else t.melding = "Øreproppene godtok ikke modusen."
                }
                ut.add(Bw.be(Bw.STOY, 0x01))
                return ut
            }
            s.ns == Bw.BATTERI && s.id == 0x17 && s.feil == 0 -> {
                val liste = (s.verdi as? List<*>)?.map { it as? Int }.orEmpty()
                t.venstre = liste.getOrNull(0)
                t.hoyre = liste.getOrNull(1)
                t.etui = liste.getOrNull(2)
            }
            s.ns == Bw.ENHET && s.id == 0x01 && s.feil == 0 -> t.navn = s.verdi as? String ?: ""
            s.ns == Bw.BATTERI && s.id == 0x02 && s.feil == 0 -> {
                val egen = hex(s.verdi)
                val ventet = t.adresse.filter { it.isLetterOrDigit() }.uppercase()
                if (egen != null && egen.length >= 12 && ventet.length == 12 && !egen.endsWith(ventet) && egen != ventet.chunked(2).reversed().joinToString("")) t.annenEnhet = true
            }
        }
        return emptyList()
    }
}
