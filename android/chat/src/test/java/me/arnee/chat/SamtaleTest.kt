package me.arnee.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SamtaleTest {
    private fun fil() = javaClass.getResource("/samtale.json")!!.readText()

    private fun samtale() = Samtale("t", Json.les(fil()) as J.Obj)

    @Test
    fun eksportErLikFilaSomBleLestInn() {
        assertEquals(fil(), samtale().eksport(true))
        assertEquals(fil(), samtale().eksport(false))
    }

    @Test
    fun delerTekstenITurer() {
        val d = samtale().deler()
        assertEquals(6, d.size)
        assertTrue(d[1].din)
        assertEquals("Jeg åpner konvolutten", d[1].tekst)
        assertTrue(d[3].skjult)
        assertEquals(2, samtale().turer)
    }

    @Test
    fun nyTurLeggesTilSomIFila() {
        val s = samtale()
        s.svar("Mira smiler.")
        s.leggTil("Jeg går mot fyret")
        s.svar("Stien er gjørmete.")
        assertTrue(s.tekst.endsWith("> Takk, Mira\n\nMira smiler.\n\n> Jeg går mot fyret\n\nStien er gjørmete."))
        assertTrue(s.tekst.contains("\n\n<tracked_info_placeholder>\n\n"))
    }

    @Test
    fun angreFjernerSisteHandlingOgSvar() {
        val s = samtale()
        val for_ = s.tekst
        s.leggTil("Jeg hopper i sjøen")
        s.svar("Vannet er kaldt.")
        assertTrue(s.angre())
        assertEquals(for_, s.tekst)
    }

    @Test
    fun provIgjenBeholderHandlingen() {
        val s = samtale()
        s.leggTil("Jeg banker på")
        s.svar("Ingen svarer.")
        assertEquals("Jeg banker på", s.utenSisteSvar())
        assertTrue(s.tekst.endsWith("> Jeg banker på"))
    }

    @Test
    fun notaterLagresIFanerOgKanUtelates() {
        val s = samtale()
        val svar = "## Tidslinje\n- Fikk kart og nøkkel av Mira\n## Personer\n- Mira: gul jakke, hjelper deg\n## Steder og ting\n- Fyret: stengt, dør på baksiden\n## Åpne tråder\n- Hva er i fyret?"
        assertTrue(Motor.lesNotater(s, svar))
        assertEquals("- Mira: gul jakke, hjelper deg", s.notat("Personer"))
        val med = Json.les(s.eksport(true)) as J.Obj
        assertEquals(5, ((med["notebook"] as J.Obj)["tabs"] as J.Arr).liste.size)
        val uten = s.eksport(false)
        assertFalse(uten.contains("Tidslinje"))
        assertEquals(fil(), uten)
    }

    @Test
    fun festeLinjerOverlever() {
        val s = samtale()
        s.settNotat("Personer", "* Mira: søsteren din")
        Motor.lesNotater(s, "## Tidslinje\n- Noe skjedde\n## Personer\n- Ola: fergemann")
        assertTrue(s.notat("Personer").startsWith("* Mira: søsteren din"))
    }

    @Test
    fun meldingeneHarOppsettOgRelevanteNotater() {
        val s = samtale()
        s.settNotat("Personer", "- Mira: gul jakke\n- Ola: fergemann")
        val m = Motor.meldinger(s, true)
        assertEquals("system", m[0].rolle)
        assertTrue(m[0].tekst.contains("Kort, maks tre setninger"))
        assertTrue(m[0].tekst.contains("Har: kart, nøkkel"))
        assertTrue(m[0].tekst.contains("Mira: gul jakke"))
        assertFalse(m[0].tekst.contains("Ola"))
        assertEquals("user", m.last().rolle)
        assertEquals("Takk, Mira", m.last().tekst)
        assertFalse(m.any { it.tekst.contains("tracked_info") })
    }

    @Test
    fun nySamtaleKanLesesInnIgjen() {
        val s = Samtale.ny("n", "Test", "eksempel-v1")
        s.leggTil("Hei")
        val tekst = s.eksport(true)
        assertEquals(tekst, Json.skriv(Json.les(tekst)))
        assertEquals("eksempel-v1", (Json.les(tekst) as J.Obj).tekst("format"))
    }

    @Test
    fun adresseFaarStandardport() {
        assertEquals("http://192.168.1.50:11434", Ollama.adresse("192.168.1.50"))
        assertEquals("http://192.168.1.50:8080", Ollama.adresse("http://192.168.1.50:8080/"))
    }
}
