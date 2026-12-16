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
        val svar = "## Tidslinje\n- Fikk kart og nøkkel av Mira\n## Hovedpersoner\n- Mira: gul jakke, hjelper deg\n## Bipersoner\n- Ola: fergemann\n## Steder og ting\n- Fyret: stengt, dør på baksiden\n## Åpne tråder\n- Hva er i fyret?"
        assertTrue(Motor.lesNotater(s, svar))
        assertEquals("- Mira: gul jakke, hjelper deg", s.notat("Hovedpersoner"))
        val med = Json.les(s.eksport(true)) as J.Obj
        assertEquals(6, ((med["notebook"] as J.Obj)["tabs"] as J.Arr).liste.size)
        val uten = s.eksport(false)
        assertFalse(uten.contains("Tidslinje"))
        assertEquals(fil(), uten)
    }

    @Test
    fun festeLinjerOverlever() {
        val s = samtale()
        s.settNotat("Personer", "* Mira: søsteren din\n- Ola: fergemann")
        Motor.lesNotater(s, "## Tidslinje\n- Noe skjedde\n## Hovedpersoner\n- Ola: fergemann")
        assertTrue(s.notat("Bipersoner").contains("* Mira: søsteren din"))
        assertEquals("", s.notat("Personer"))
    }

    @Test
    fun meldingeneHarOppsettOgRelevanteNotater() {
        val s = samtale()
        s.settNotat("Hovedpersoner", "- Mira: gul jakke\n- Ola: fergemann")
        val m = Motor.meldinger(s, true)
        assertEquals("system", m[0].rolle)
        assertTrue(m[0].tekst.contains("Kort, maks tre setninger"))
        assertTrue(m.last().tekst.contains("Har: kart, nøkkel"))
        assertTrue(m.last().tekst.contains("Mira: gul jakke"))
        assertTrue(m.last().tekst.contains("Ola: fergemann"))
        assertEquals("user", m.last().rolle)
        assertTrue(m.last().tekst.startsWith("Takk, Mira\n\n---\nNotes for this reply:"))
        assertFalse(m.any { it.tekst.contains("tracked_info") })
        assertEquals(m.dropLast(1).map { it.tekst }, Motor.varmMeldinger(s, "").dropLast(2).map { it.tekst })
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

    @Test
    fun notaterBygesFraHeleHistorienIBiter() {
        val s = samtale()
        assertEquals(2, Motor.nesteNotat(s, 0, true))
        val tekst = s.turerMellom(0, 2)
        assertTrue(tekst.startsWith("Du står ved bryggen"))
        assertTrue(tekst.endsWith("> Takk, Mira"))
        assertFalse(tekst.contains("tracked_info"))
        assertEquals(null, Motor.nesteNotat(s, 2, true))
        assertEquals(null, Motor.nesteNotat(s, 0, false))
    }

    @Test
    fun egneFanerFolgerMedTilModellen() {
        val s = samtale()
        assertTrue(Motor.meldinger(s, true).last().tekst.contains("Egne notater"))
        val ny = s.nyFane("Plan")
        s.settInnhold(ny, "Plan", "Finn skatten")
        assertTrue(s.egneNotater().contains("Plan:\nFinn skatten"))
        s.slettFane(ny)
        assertFalse(s.egneNotater().contains("Plan"))
        assertEquals(fil(), s.eksport(true))
    }

    @Test
    fun lengdeOgFastInstruksSendesMed() {
        val m = Motor.meldinger(samtale(), true, "kort", "Bruk mye dialog")
        assertTrue(m.last().tekst.contains("one paragraph of at most about 80 words"))
        assertTrue(m[0].tekst.contains("Bruk mye dialog"))
    }

    @Test
    fun utenNotaterErDetEnVanligChat() {
        val m = Motor.meldinger(samtale(), false, "", "Bruk mye dialog")
        assertTrue(m[0].tekst.startsWith("You are a helpful assistant."))
        assertFalse(m.any { it.tekst.contains("Bruk mye dialog") || it.tekst.contains("Notes for this reply") })
        assertEquals("Takk, Mira", m.last().tekst)
    }

    @Test
    fun sammendragDekkerDetSomFallerUtAvHistorikken() {
        val s = samtale()
        s.tekst = ""
        repeat(60) { s.leggTil("Gjør ting $it"); s.svar("Svar nummer $it. " + "x".repeat(800)) }
        assertEquals(0 to 10, Motor.nesteSammendrag(s))
        Motor.settSammendrag(s, listOf(Motor.Bit(1, 10, "Mira ga deg kartet.")))
        assertEquals(10 to 20, Motor.nesteSammendrag(s))
        assertTrue(Motor.skjulte(s) > 10)
        val m = Motor.meldinger(s, true)
        assertTrue(m[1].tekst.startsWith("Earlier in the story"))
        assertTrue(m[1].tekst.contains("Mira ga deg kartet."))
        Motor.settSammendrag(s, (0 until 5).map { Motor.Bit(it * 9 + 1, it * 9 + 9, "y".repeat(1_200)) })
        assertTrue(Motor.slaSammenMeldinger(s) != null)
        assertTrue(Motor.lesSlaSammen(s, "Kort."))
        assertEquals(listOf(1 to 36, 37 to 45), Motor.sammendrag(s).map { it.fra to it.til })
    }

    @Test
    fun gamleAvsnittVelgesEtterLikhet() {
        val s = samtale()
        s.tekst = ""
        repeat(60) { s.leggTil("Gjør ting $it"); s.svar("Svar nummer $it. " + "x".repeat(800)) }
        val p = Motor.passasjer(s)
        val v = p.associate { Motor.nokkel(it.second) to floatArrayOf(if (it.first == 3) 1f else 0f, 1f) }
        assertTrue(Motor.velg(s, v, floatArrayOf(1f, 0f), 1).single().contains("Gjør ting 2"))
    }

    @Test
    fun kortSvarKuttesIkkeEtterEnReplikk() {
        val replikk = "\"Hei,\" sier hun.\n\n\"Hva skjer?\""
        assertEquals(replikk.length to false, Motor.kortSlutt(replikk))
        val langt = "Hun ser på deg. ".repeat(25).trim() + "\n\nNeste avsnitt"
        assertEquals(langt.indexOf("\n\n") to true, Motor.kortSlutt(langt))
        assertEquals(5 to false, Motor.kortSlutt("Hei.\n\n".let { "x" + it }))
    }

    @Test
    fun handlingenGjentasEtterNotatene() {
        val s = samtale()
        s.leggTil("Jeg åpner døra")
        assertTrue(Motor.meldinger(s, true).last().tekst.contains("respond to this)\nJeg åpner døra\n\nBefore the reply"))
    }

    @Test
    fun festeLinjerMedStrekBeholdes() {
        val s = samtale()
        Motor.lesNotater(s, "## Tidslinje\n- * Mira kom\n- Noe skjedde\n## Åpne tråder\n" + (1..10).joinToString("\n") { "- Tråd $it" })
        assertTrue(s.notat("Tidslinje").startsWith("* Mira kom"))
        assertEquals(8, s.notat("Åpne tråder").lines().size)
        assertTrue(s.notat("Åpne tråder").endsWith("Tråd 10"))
    }

    @Test
    fun planenVisesIkke() {
        assertEquals("", Motor.utenPlan("<pl"))
        assertEquals("", Motor.utenPlan("<plan>Hun mente"))
        assertEquals("Hei", Motor.utenPlan("<plan>Hun mente noe</plan>\n\nHei"))
        assertEquals("Hei", Motor.utenPlan("Hei"))
    }
}
