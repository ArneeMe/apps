package me.arnee.propper

class BoDriver : Driver {
    override val id = "bo"
    override val merke = "Bang & Olufsen (prøve)"
    override val transport = Transport.Ble(null, emptyList(), sok = false, skrivHandle = 0x49, lesHandles = listOf(0x49, 0x55, 0x58, 0x5e))
    override val moduser = listOf(Modus.STOY, Modus.LYTT, Modus.AV)
    private var venter: Modus? = null

    override fun passer(navn: String) = navn.contains("Beoplay", ignoreCase = true) || navn.contains("Beocom", ignoreCase = true)

    override fun passerTjenester(tjenester: List<String>) = "931c7e8a-540f-4686-b798-e8df0a2ad9f7" in tjenester

    override fun start(t: Tilstand): List<ByteArray> = emptyList()

    override fun settModus(t: Tilstand, m: Modus): List<ByteArray> {
        venter = m
        t.modus = m
        val v = when (m) { Modus.STOY -> 0; Modus.LYTT -> 1; Modus.AV -> 2 }
        return listOf(byteArrayOf(0x10, v.toByte()))
    }

    override fun motta(t: Tilstand, ramme: ByteArray): List<ByteArray> = emptyList()
}
