package me.arnee.chat

object Motor {
    private const val HISTORIKK = 14_000
    const val NOTAT_HVER = 6
    private const val MAKS_NOTAT = 6_000

    private val GRUNN = """
        You are the narrator of an interactive story. The reader writes what they do or say. Continue the story from there: describe what happens next and how the world and the other characters respond.
        Write in second person ("you") and in the language the reader uses. Never decide the reader's next action or speak for them. Stop at a point where the reader can act.
    """.trimIndent()

    fun meldinger(s: Samtale, notater: Boolean): List<Melding> {
        val deler = s.deler().filter { !it.skjult }
        val nylig = deler.takeLast(6).joinToString("\n") { it.tekst }.lowercase()
        val system = StringBuilder(GRUNN)
        fun bolk(tittel: String, innhold: String) {
            if (innhold.isNotBlank()) system.append("\n\n## ").append(tittel).append('\n').append(innhold.trim())
        }
        bolk("Premise", s.felt("storyOverview"))
        bolk("Writing style", s.felt("storyWritingStyleCustomInput"))
        bolk("Response style", s.svarstil)
        bolk("Where the story should go", s.felt("storyArcInstruction"))
        bolk("What should happen in the next response", s.felt("whatHappensNext"))
        if (s.tracker) bolk("Tracked info", s.felt("currentTrackedInfo"))
        if (notater) {
            bolk("Timeline so far", s.notat("Tidslinje").lines().filter { it.isNotBlank() }.takeLast(25).joinToString("\n"))
            bolk("People in this scene", kort(s.notat("Personer"), nylig))
            bolk("Places and things in this scene", kort(s.notat("Steder og ting"), nylig))
            bolk("Open threads", s.notat("Åpne tråder").take(1_500))
        }
        val ut = mutableListOf(Melding("system", system.toString()))
        val historikk = mutableListOf<Melding>()
        var brukt = 0
        var kuttet = false
        for (d in deler.asReversed()) {
            if (brukt + d.tekst.length > HISTORIKK && historikk.isNotEmpty()) {
                kuttet = true
                break
            }
            brukt += d.tekst.length
            val rolle = if (d.din) "user" else "assistant"
            val forrige = historikk.firstOrNull()
            if (forrige != null && forrige.rolle == rolle) historikk[0] = Melding(rolle, d.tekst + "\n\n" + forrige.tekst)
            else historikk.add(0, Melding(rolle, d.tekst))
        }
        if (historikk.firstOrNull()?.rolle == "assistant" && kuttet) {
            historikk.add(0, Melding("user", "(The story continues from earlier.)"))
        }
        if (historikk.lastOrNull()?.rolle != "user") historikk.add(Melding("user", "(Continue the story.)"))
        return ut + historikk
    }

    private fun kort(notat: String, nylig: String): String {
        val linjer = notat.lines()
        val valgt = mutableListOf<String>()
        var i = 0
        while (i < linjer.size) {
            val l = linjer[i]
            val navn = l.removePrefix("* ").removePrefix("- ").substringBefore(":").trim()
            val bolk = mutableListOf(l)
            while (i + 1 < linjer.size && linjer[i + 1].startsWith("  ")) bolk.add(linjer[++i])
            if (navn.length >= 2 && nylig.contains(navn.lowercase())) valgt.add(bolk.joinToString("\n"))
            i++
        }
        return valgt.take(8).joinToString("\n")
    }

    fun trengerNotater(s: Samtale, notert: Int) = s.turer - notert >= NOTAT_HVER

    fun notatMeldinger(s: Samtale, notert: Int): List<Melding> {
        val deler = s.deler().filter { !it.skjult }
        var handlinger = 0
        val start = deler.indexOfFirst { it.din && ++handlinger > notert }.let { if (it < 0) 0 else it }
        val nytt = deler.drop(start).joinToString("\n\n") { (if (it.din) "> " else "") + it.tekst }.takeLast(HISTORIKK)
        val system = """
            You keep the notes for a long story so the narrator remembers what really happened. Update the notes with the new part of the story.
            - Tidslinje: one short line per important event, oldest first, each starting with "- ". Keep names, deaths, betrayals, promises, discoveries and changes in relationships. Skip small talk and repeats. When there are more than 40 lines, merge the oldest ones into one-line chapter summaries.
            - Personer: one entry per person who matters: "- Name: who they are; what they want; how they relate to the reader; status and where last seen". At most two lines each.
            - Steder og ting: "- Name: what it is and why it matters", including what the reader carries.
            - Åpne tråder: unresolved promises, mysteries and conflicts, each starting with "- ". Remove the ones that are resolved.
            Keep every fact that is still true, and change a fact only when the story changed it. Never change or remove lines that start with "* ". Not too much, not too little: short lines, only what matters later. Write in the language of the story.
            Answer with exactly these four headings and the notes under them, nothing else:
            ## Tidslinje
            ## Personer
            ## Steder og ting
            ## Åpne tråder
        """.trimIndent()
        val na = Samtale.NOTATER.joinToString("\n\n") { "## $it\n" + s.notat(it).trim() }
        return listOf(
            Melding("system", system),
            Melding("user", "Current notes:\n\n$na\n\nNew part of the story:\n\n$nytt"),
        )
    }

    fun lesNotater(s: Samtale, svar: String): Boolean {
        val bolker = mutableMapOf<String, StringBuilder>()
        var gjeldende: StringBuilder? = null
        for (l in svar.lines()) {
            val overskrift = l.trim().removePrefix("#").removePrefix("#").trim().trimEnd(':')
            val navn = Samtale.NOTATER.firstOrNull { it.equals(overskrift, ignoreCase = true) && l.trimStart().startsWith("#") }
            if (navn != null) {
                gjeldende = StringBuilder().also { bolker[navn] = it }
                continue
            }
            gjeldende?.append(l)?.append('\n')
        }
        if (bolker.size < 2) return false
        for (navn in Samtale.NOTATER) {
            val ny = bolker[navn]?.toString()?.trim() ?: continue
            val faste = s.notat(navn).lines().filter { it.startsWith("* ") && !ny.contains(it) }
            s.settNotat(navn, (faste + ny.lines()).joinToString("\n").trim().take(MAKS_NOTAT))
        }
        return true
    }
}
