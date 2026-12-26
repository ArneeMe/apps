package me.arnee.propper

import java.io.ByteArrayOutputStream
import java.util.UUID

object Gnp {
    val TJENESTE: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb")
    private const val PROPP = 0x04
    private const val APP = 0x09
    private val TILLATT = setOf(0x13 to 0xBE, 0x13 to 0x9A, 0x12 to 0x02, 0x02 to 0x00)
    private var nr = 0

    fun les(hoved: Int, under: Int, vararg data: Int) = ramme(1, hoved, under, data)

    fun skriv(hoved: Int, under: Int, vararg data: Int) = ramme(2, hoved, under, data)

    private fun ramme(klasse: Int, hoved: Int, under: Int, data: IntArray): ByteArray {
        require(hoved to under in TILLATT)
        nr = nr % 255 + 1
        val len = 6 + data.size
        return byteArrayOf(PROPP.toByte(), APP.toByte(), nr.toByte(), ((klasse shl 6) or len).toByte(), hoved.toByte(), under.toByte()) +
            ByteArray(data.size) { data[it].toByte() }
    }

    fun del(buffer: ByteArrayOutputStream): List<ByteArray> {
        var b = buffer.toByteArray()
        val ut = mutableListOf<ByteArray>()
        while (b.size >= 4) {
            val len = b[3].toInt() and 0x3F
            if (len < 5 || b[0].toInt() != APP) {
                b = b.copyOfRange(1, b.size)
                continue
            }
            if (b.size < len) break
            ut.add(b.copyOfRange(0, len))
            b = b.copyOfRange(len, b.size)
        }
        buffer.reset()
        buffer.write(b)
        return ut
    }

    fun klasse(r: ByteArray) = if (r.size >= 4) (r[3].toInt() and 0xFF) shr 6 else -1
}

class JabraDriver : Driver {
    override val id = "jabra"
    override val merke = "Jabra"
    override val transport = Transport.Rfcomm(Gnp.TJENESTE)
    override val moduser = listOf(Modus.STOY, Modus.LYTT, Modus.AV)
    override val enOmGangen = true

    private val trykk = listOf(Trykk.EN, Trykk.TO, Trykk.TRE)
    private val handlinger = listOf(
        Handling(0, "Ingenting"), Handling(1, "Spill / pause"), Handling(2, "Neste spor"),
        Handling(3, "Forrige spor"), Handling(4, "Taleassistent"), Handling(5, "Bytt lydmodus"),
    )

    override fun passer(navn: String) = navn.contains("Jabra", ignoreCase = true)

    override fun erSvar(ramme: ByteArray) = Gnp.klasse(ramme) == 3

    override fun rammer(buffer: ByteArrayOutputStream) = Gnp.del(buffer)

    private fun knapp(side: Side) = if (side == Side.VENSTRE) 0 else 1

    override fun start(t: Tilstand): List<ByteArray> {
        val ut = mutableListOf(Gnp.les(0x02, 0x00))
        ut.addAll(oppdater(t))
        Side.entries.forEach { s -> trykk.indices.forEach { g -> ut.add(Gnp.les(0x13, 0x9A, 0, knapp(s), g)) } }
        return ut
    }

    override fun oppdater(t: Tilstand) = listOf(Gnp.les(0x13, 0xBE, 0x01), Gnp.les(0x12, 0x02))

    override fun settModus(t: Tilstand, m: Modus): List<ByteArray> {
        val v = when (m) { Modus.AV -> 0x01; Modus.LYTT -> 0x02; Modus.STOY -> 0x04 }
        return listOf(Gnp.skriv(0x13, 0xBE, 0x01, v), Gnp.les(0x13, 0xBE, 0x01))
    }

    override fun motta(t: Tilstand, ramme: ByteArray): List<ByteArray> {
        if (ramme.size < 6) return emptyList()
        val klasse = Gnp.klasse(ramme)
        val hoved = ramme[4].toInt() and 0xFF
        val under = ramme[5].toInt() and 0xFF
        val d = ramme.copyOfRange(6, ramme.size).map { it.toInt() and 0xFF }
        if (hoved == 0xFE) {
            t.melding = "Øreproppene godtok ikke det valget."
            return emptyList()
        }
        if (klasse == 0) return listOf(Gnp.les(0x13, 0xBE, 0x01))
        if (klasse != 3) return emptyList()
        when (hoved to under) {
            0x13 to 0xBE -> when (d.firstOrNull()) {
                0x01 -> t.modus = Modus.AV
                0x02 -> t.modus = Modus.LYTT
                0x04 -> t.modus = Modus.STOY
            }
            0x13 to 0x9A -> if (d.size >= 4 && d[0] == 0) {
                val side = if (d[1] == 0) Side.VENSTRE else Side.HOYRE
                trykk.getOrNull(d[2])?.let { t.knapper[side to it] = d[3] }
            }
            0x12 to 0x02 -> if (d.size >= 5) {
                var egen: Int? = d[1].takeIf { it in 0..100 }
                var hoyre: Int? = null
                var venstre: Int? = null
                for (i in 0 until d[4]) {
                    val p = 5 + i * 3
                    if (p + 2 >= d.size) break
                    val niva = d[p + 2].takeIf { it in 0..100 }
                    when (d[p]) {
                        0x15 -> t.etui = niva
                        0x04 -> { hoyre = niva; venstre = egen; egen = null }
                        0x05 -> { venstre = niva; hoyre = egen; egen = null }
                    }
                }
                if (egen != null) {
                    t.samlet = egen
                    t.venstre = null
                    t.hoyre = null
                } else {
                    t.samlet = null
                    t.venstre = venstre
                    t.hoyre = hoyre
                }
            }
            0x02 to 0x00 -> if (d.isNotEmpty()) t.navn = String(ByteArray(minOf(d[0], d.size - 1)) { d[it + 1].toByte() }, Charsets.UTF_8).trim()
        }
        return emptyList()
    }

    override fun knapper(t: Tilstand) = t.knapper.keys.sortedBy { it.second.ordinal }.map { (side, tr) -> Knapp(side, tr, handlinger, t.knapper[side to tr]) }

    override fun settKnapp(t: Tilstand, k: Knapp, verdi: Int): List<ByteArray> {
        if (handlinger.none { it.verdi == verdi } || k.trykk == Trykk.HOLD) return emptyList()
        val g = trykk.indexOf(k.trykk)
        return listOf(Gnp.skriv(0x13, 0x9A, 0, knapp(k.side), g, verdi), Gnp.les(0x13, 0x9A, 0, knapp(k.side), g))
    }
}
