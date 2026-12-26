package me.arnee.propper

import java.io.ByteArrayOutputStream
import java.util.UUID

object Gaia {
    val TJENESTE: UUID = UUID.fromString("a2129ff3-081b-4c45-8afe-469d9c4842ec")
    private const val VIRKSOMHET = 0x0495
    private val FORBUDT = setOf(0x0040, 0x0200, 0x0201, 0x1403, 0x1405, 0x1406, 0x060F, 0x1C00, 0x2009, 0x2801, 0x1604, 0x080E, 0x080F)

    fun ramme(kommando: Int, vararg data: Int): ByteArray {
        require(kommando !in FORBUDT)
        require(!(kommando == 0x1600 && data.getOrNull(2) in setOf(8, 19)))
        return byteArrayOf(0xFF.toByte(), 3, 0, data.size.toByte(), (VIRKSOMHET shr 8).toByte(), VIRKSOMHET.toByte(), (kommando shr 8).toByte(), kommando.toByte()) +
            ByteArray(data.size) { data[it].toByte() }
    }

    class Melding(val kommando: Int, val type: Int, val data: ByteArray) {
        val grunn get() = kommando and 0x0180.inv()
    }

    fun del(buffer: ByteArrayOutputStream): List<ByteArray> {
        var b = buffer.toByteArray()
        val ut = mutableListOf<ByteArray>()
        while (true) {
            val start = b.indexOfFirst { it == 0xFF.toByte() }
            if (start < 0) {
                b = ByteArray(0)
                break
            }
            if (start > 0) b = b.copyOfRange(start, b.size)
            if (b.size < 4) break
            val ver = b[1].toInt() and 0xFF
            val flagg = b[2].toInt() and 0xFF
            if (ver !in setOf(1, 3, 4) || flagg and 3.inv() != 0) {
                b = b.copyOfRange(1, b.size)
                continue
            }
            val lang = flagg and 2 != 0
            val hode = if (lang) 5 else 4
            if (b.size < hode) break
            val len = if (lang) ((b[3].toInt() and 0xFF) shl 8) or (b[4].toInt() and 0xFF) else b[3].toInt() and 0xFF
            if (len > 4096) {
                b = b.copyOfRange(1, b.size)
                continue
            }
            val total = hode + 4 + len + (flagg and 1)
            if (b.size < total) break
            ut.add(b.copyOfRange(0, total))
            b = b.copyOfRange(total, b.size)
        }
        buffer.reset()
        buffer.write(b)
        return ut
    }

    fun les(r: ByteArray, forventet: Int = VIRKSOMHET): Melding? {
        if (r.size < 8) return null
        val lang = (r[2].toInt() and 2) != 0
        val hode = if (lang) 5 else 4
        val len = if (lang) ((r[3].toInt() and 0xFF) shl 8) or (r[4].toInt() and 0xFF) else r[3].toInt() and 0xFF
        if (r.size < hode + 4 + len) return null
        val virksomhet = ((r[hode].toInt() and 0xFF) shl 8) or (r[hode + 1].toInt() and 0xFF)
        if (virksomhet != forventet) return null
        val kommando = ((r[hode + 2].toInt() and 0xFF) shl 8) or (r[hode + 3].toInt() and 0xFF)
        return Melding(kommando, (kommando shr 7) and 3, r.copyOfRange(hode + 4, hode + 4 + len))
    }
}

class SennheiserDriver : Driver {
    override val id = "sennheiser"
    override val merke = "Sennheiser"
    override val transport = Transport.Rfcomm(Gaia.TJENESTE)
    override val moduser = listOf(Modus.STOY, Modus.LYTT, Modus.AV)
    override val enOmGangen = true
    private var anc = false
    private var lytt = false

    private val trykk = listOf(Trykk.EN, Trykk.TO, Trykk.TRE, Trykk.HOLD)
    private val handlinger = mapOf(
        0 to "Ingenting", 1 to "Spill / pause", 2 to "Neste spor", 3 to "Forrige spor", 4 to "Volum opp", 5 to "Volum ned",
        6 to "Gjennomlytting av / på", 7 to "Taleassistent", 9 to "Støydemping av / på",
    )

    override fun passer(navn: String) = navn.trim().uppercase().let { it.startsWith("MOMENTUM TW") || it.startsWith("MOMENTUM 4") || it.startsWith("MTW") }

    override fun passerTjenester(tjenester: List<String>) = Gaia.TJENESTE.toString() in tjenester

    override fun erSvar(ramme: ByteArray) = Gaia.les(ramme)?.type.let { it == 2 || it == 3 }

    override fun rammer(buffer: ByteArrayOutputStream) = Gaia.del(buffer)

    private fun knapp(side: Side) = if (side == Side.HOYRE) 0 else 1

    override fun start(t: Tilstand): List<ByteArray> {
        val ut = mutableListOf(Gaia.ramme(0x1206))
        listOf(0x03, 0x0D, 0x0C, 0x0B).forEach { ut.add(Gaia.ramme(0x0007, it)) }
        ut.addAll(oppdater(t))
        Side.entries.forEach { s -> trykk.forEachIndexed { i, _ -> ut.add(Gaia.ramme(0x1601, knapp(s), i + 1)) } }
        return ut
    }

    override fun oppdater(t: Tilstand) = listOf(Gaia.ramme(0x0603), Gaia.ramme(0x1A05), Gaia.ramme(0x1805))

    override fun settModus(t: Tilstand, m: Modus): List<ByteArray> {
        val ut = mutableListOf<ByteArray>()
        when (m) {
            Modus.STOY -> {
                if (lytt) ut.add(Gaia.ramme(0x1804, 0))
                ut.add(Gaia.ramme(0x1A00, 1, 0))
                ut.add(Gaia.ramme(0x1A04, 1))
            }
            Modus.LYTT -> ut.add(Gaia.ramme(0x1804, 1))
            Modus.AV -> {
                ut.add(Gaia.ramme(0x1804, 0))
                ut.add(Gaia.ramme(0x1A04, 0))
            }
        }
        ut.add(Gaia.ramme(0x1A05))
        ut.add(Gaia.ramme(0x1805))
        return ut
    }

    private fun prosent(b: Byte, bud: Boolean): Int? {
        val v = b.toInt() and 0xFF
        return if (v == 0xFF || (bud && v == 0) || v > 100) null else v
    }

    override fun motta(t: Tilstand, ramme: ByteArray): List<ByteArray> {
        val m = Gaia.les(ramme) ?: return emptyList()
        if (m.type == 3) {
            if (m.grunn == 0x1600) t.melding = "Øreproppene godtok ikke det valget."
            return emptyList()
        }
        if (m.type == 0) return emptyList()
        val d = m.data
        when (m.grunn) {
            0x1206 -> t.navn = String(d, Charsets.US_ASCII).trimEnd('\u0000').trim()
            0x0603 -> if (d.size >= 3) {
                t.venstre = prosent(d[0], true)
                t.hoyre = prosent(d[1], true)
                t.etui = prosent(d[2], false)
            } else if (d.size == 1) t.samlet = prosent(d[0], false)
            0x1A05 -> if (d.isNotEmpty()) anc = d[0].toInt() == 1
            0x1805 -> if (d.isNotEmpty()) lytt = d[0].toInt() == 1
            0x1601 -> if (d.size >= 3) {
                val side = if (d[0].toInt() == 0) Side.HOYRE else Side.VENSTRE
                trykk.getOrNull(d[1].toInt() - 1)?.let { t.knapper[side to it] = d[2].toInt() and 0xFF }
            }
        }
        if (m.grunn == 0x1A05 || m.grunn == 0x1805) t.modus = if (lytt) Modus.LYTT else if (anc) Modus.STOY else Modus.AV
        return emptyList()
    }

    override fun knapper(t: Tilstand) = t.knapper.keys.sortedBy { it.second.ordinal }.map { (side, tr) ->
        val lov = if (tr == Trykk.HOLD) listOf(0, 4, 5, 6, 7, 9) else listOf(0, 1, 2, 3, 6, 7, 9)
        Knapp(side, tr, lov.map { Handling(it, handlinger.getValue(it)) }, t.knapper[side to tr])
    }

    override fun settKnapp(t: Tilstand, k: Knapp, verdi: Int): List<ByteArray> {
        if (k.valg.none { it.verdi == verdi }) return emptyList()
        val p = trykk.indexOf(k.trykk) + 1
        return listOf(Gaia.ramme(0x1600, knapp(k.side), p, verdi), Gaia.ramme(0x1601, knapp(k.side), p))
    }
}
