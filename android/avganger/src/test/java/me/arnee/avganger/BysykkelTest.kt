package me.arnee.avganger

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BysykkelTest {
    private fun stasjon(navn: String, nord: Int, typer: String = """{"count":4,"vehicleType":{"formFactor":"BICYCLE","propulsionType":"HUMAN"}}""", ekstra: String = "\"numDocksAvailable\":6") =
        """{"name":{"translation":[{"language":"en","value":"X"},{"language":"nb","value":"$navn"}]},"lat":${59.9 + nord / 111_195.0},"lon":10.7,"isVirtualStation":false,"isInstalled":true,"isRenting":true,"isReturning":true,"vehicleTypesAvailable":[$typer],$ekstra}"""

    private fun les(vararg s: String) = Bysykkel.les(JSONObject("""{"stations":[${s.joinToString(",")}]}"""), 59.9, 10.7)

    private fun type(form: String, antall: Int, drift: String = "HUMAN") = """{"count":$antall,"vehicleType":{"formFactor":"$form","propulsionType":"$drift"}}"""

    @Test
    fun naermestForst() {
        val s = les(stasjon("C", 300), stasjon("A", 100), stasjon("B", 200), stasjon("D", 400))
        assertEquals(listOf("A" to 100, "B" to 200, "C" to 300), s.map { it.navn to it.meter })
        assertEquals(4 to 6, s[0].sykler to s[0].plasser)
    }

    @Test
    fun tarMedNaermesteMedSykler() {
        val tom = type("BICYCLE", 0)
        assertEquals(listOf("A", "B", "E"), les(stasjon("A", 100, tom), stasjon("B", 200, tom), stasjon("C", 300, tom), stasjon("D", 400, tom), stasjon("E", 500)).map { it.navn })
    }

    @Test
    fun bareBysykler() {
        assertEquals(emptyList<String>(), les(
            stasjon("Sparkesykkel", 10, type("SCOOTER_STANDING", 9)), stasjon("Bil", 10, type("CAR", 2)),
            stasjon("Voi", 10, ekstra = "\"isVirtualStation\":true").replace("\"isVirtualStation\":false,", ""), stasjon("Ukjent", 10, ""),
        ).map { it.navn })
    }

    @Test
    fun elsyklerOgStengt() {
        val s = les(stasjon("A", 10, type("BICYCLE", 3) + "," + type("BICYCLE", 2, "ELECTRIC_ASSIST"), "\"numDocksAvailable\":null")).single()
        assertEquals(5 to 2, s.sykler to s.elsykler)
        assertNull(s.plasser)
        assertEquals(0, les(stasjon("A", 10).replace("\"isRenting\":true", "\"isRenting\":false")).single().sykler)
    }

    @Test
    fun valgteStasjoner() {
        val data = JSONObject("""{"stations":[${stasjon("A", 0).replaceFirst("{", "{\"id\":\"YOS:Station:1\",\"system\":{\"name\":{\"translation\":[{\"language\":\"nb\",\"value\":\"Oslo Bysykkel\"}]}},")},null]}""")
        assertNull(Bysykkel.lesValgte(data).getValue("YOS:Station:1").meter)
        val s = Bysykkel.lesAlle(data).single()
        assertEquals("sykkel:YOS:Station:1" to "A, Oslo Bysykkel", s.id to s.navn)
        assertEquals(true, s.sykkel)
    }

    @Test
    fun sokIStasjoner() {
        val alle = listOf("Ved Aker Brygge, Oslo Bysykkel", "Aker Brygge 1, Oslo Bysykkel", "Torget, Bergen Bysykkel").map { Stopp(it, it) }
        assertEquals(listOf("Aker Brygge 1, Oslo Bysykkel", "Ved Aker Brygge, Oslo Bysykkel"), Bysykkel.treff(alle, "aker brygge").map { it.navn })
        assertEquals(1, Bysykkel.treff(alle, "bergen torget").size)
    }

    @Test
    fun ruteneHarPlass() {
        assertEquals(4 to 6, Bysykkel.ruter(4, 6))
        assertEquals(1 to 23, Bysykkel.ruter(1, 99))
        assertEquals(23 to 1, Bysykkel.ruter(99, 1))
        assertEquals(24 to 0, Bysykkel.ruter(50, 0))
    }
}
