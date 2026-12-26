package me.arnee.propper

import java.io.ByteArrayOutputStream
import java.util.UUID

class BoDriver : Driver {
    override val id = "bo"
    override val merke = "Bang & Olufsen (prøve)"
    override val transport = Transport.Rfcomm(UUID.fromString("931c7e8a-540f-4686-b798-e8df0a2ad9f7"))
    override val moduser = listOf(Modus.STOY, Modus.AV)
    override val enOmGangen = true
    private val qualcomm = 0x001D
    private val tillatt = setOf(0x0000, 0x0001, 0x0007, 0x0401, 0x0402, 0x0403, 0x0404, 0x1A00, 0x1A01)

    private fun ramme(kommando: Int, vararg data: Int): ByteArray {
        require(kommando in tillatt)
        return byteArrayOf(0xFF.toByte(), 3, 0, data.size.toByte(), (qualcomm shr 8).toByte(), qualcomm.toByte(), (kommando shr 8).toByte(), kommando.toByte()) +
            ByteArray(data.size) { data[it].toByte() }
    }

    override fun passer(navn: String) = navn.contains("Beoplay", ignoreCase = true) || navn.contains("Beocom", ignoreCase = true)

    override fun passerTjenester(tjenester: List<String>) = transport.tjeneste.toString() in tjenester

    override fun erSvar(ramme: ByteArray) = Gaia.les(ramme, qualcomm)?.type.let { it == 2 || it == 3 } || Gaia.les(ramme, qualcomm) == null

    override fun rammer(buffer: ByteArrayOutputStream) = Gaia.del(buffer)

    private val gaia1 = byteArrayOf(0xFF.toByte(), 1, 0, 0, 0, 0x0A, 3, 0)

    override fun start(t: Tilstand) = listOf(
        gaia1,
        ramme(0x0000), ramme(0x0001), ramme(0x0007, 0x02), ramme(0x0007, 0x0D),
        ramme(0x1A00), ramme(0x0403), ramme(0x0404),
    ) + oppdater(t)

    override fun oppdater(t: Tilstand) = listOf(ramme(0x0401), ramme(0x1A01, 1, 2, 3))

    override fun settModus(t: Tilstand, m: Modus) = listOf(ramme(0x0402, if (m == Modus.STOY) 1 else 0), ramme(0x0401))

    override fun motta(t: Tilstand, ramme: ByteArray): List<ByteArray> {
        val m = Gaia.les(ramme, qualcomm) ?: return emptyList()
        if (m.type == 3 || m.type == 0) return emptyList()
        val d = m.data.map { it.toInt() and 0xFF }
        when (m.grunn) {
            0x0401 -> d.firstOrNull()?.let { t.modus = if (it == 1) Modus.STOY else Modus.AV }
            0x1A01 -> d.chunked(2).filter { it.size == 2 }.forEach { (del, niva) ->
                val v = niva.takeIf { it in 0..100 }
                when (del) {
                    0 -> t.samlet = v
                    1 -> t.venstre = v
                    2 -> t.hoyre = v
                    3 -> t.etui = v
                }
            }
        }
        return emptyList()
    }
}
