package me.arnee.propper

import java.util.UUID

enum class Modus(val navn: String) { STOY("Støydemping"), LYTT("Gjennomlytting"), AV("Normal") }

enum class Side(val navn: String) { VENSTRE("Venstre"), HOYRE("Høyre") }

enum class Trykk(val navn: String) { EN("Ett trykk"), TO("To trykk"), TRE("Tre trykk"), HOLD("Hold inne") }

class Handling(val verdi: Int, val navn: String)

class Knapp(val side: Side, val trykk: Trykk, val valg: List<Handling>, val verdi: Int?)

class Tilstand {
    var modus: Modus? = null
    var venstre: Int? = null
    var hoyre: Int? = null
    var etui: Int? = null
    var samlet: Int? = null
    var navn = ""
    val knapper = mutableMapOf<Pair<Side, Trykk>, Int>()
    var melding: String? = null
    var adresse = ""
    var annenEnhet = false
}

sealed class Transport {
    class Ble(val skriv: UUID?, val les: List<UUID>, val sok: Boolean, val skrivHandle: Int? = null, val lesHandles: List<Int> = emptyList()) : Transport()
    class Rfcomm(val tjeneste: UUID) : Transport()
}

interface Driver {
    val id: String
    val merke: String
    val transport: Transport
    val moduser: List<Modus>
    val enOmGangen: Boolean get() = false

    fun erSvar(ramme: ByteArray): Boolean = true

    fun passer(navn: String): Boolean

    fun passerAnnonse(navn: String, tjenester: List<UUID>): Boolean = passer(navn)

    fun passerTjenester(tjenester: List<String>): Boolean = false

    fun start(t: Tilstand): List<ByteArray>

    fun oppdater(t: Tilstand): List<ByteArray> = emptyList()

    fun settModus(t: Tilstand, m: Modus): List<ByteArray>

    fun rammer(buffer: java.io.ByteArrayOutputStream): List<ByteArray> {
        val alt = buffer.toByteArray()
        buffer.reset()
        return listOf(alt)
    }

    fun motta(t: Tilstand, ramme: ByteArray): List<ByteArray>

    fun knapper(t: Tilstand): List<Knapp> = emptyList()

    fun settKnapp(t: Tilstand, k: Knapp, verdi: Int): List<ByteArray> = emptyList()
}

object Drivere {
    val alle: List<Driver> = listOf(BwDriver(), SennheiserDriver(), JabraDriver(), BoDriver())

    fun finn(id: String?) = alle.firstOrNull { it.id == id }

    fun forNavn(navn: String) = alle.firstOrNull { it.passer(navn) }
}
