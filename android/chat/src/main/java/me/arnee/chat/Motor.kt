package me.arnee.chat

object Motor {
    private const val HISTORIKK = 14_000
    const val NOTAT_HVER = 6
    private const val MAKS_NOTAT = 6_000

    private val GRUNN = """
        You are the narrator of an interactive story. The reader writes what they do or say. Continue the story from there: describe what happens next and how the world and the other characters respond.
        Write in second person ("you") and in the language the reader uses. Never decide the reader's next action or speak for them. Stop at a point where the reader can act.
    """.trimIndent()

    fun meldinger(s: Samtale, notater: Boolean, lengde: String = "", instruks: String = ""): List<Melding> {
        val deler = s.deler().filter { !it.skjult }
        val nylig = deler.takeLast(6).joinToString("\n") { it.tekst }.lowercase()
        val system = StringBuilder(GRUNN)
        fun bolk(tittel: String, innhold: String) {
            if (innhold.isNotBlank()) system.append("\n\n## ").append(tittel).append('\n').append(innhold.trim())
        }
        bolk("Always", instruks)
        bolk("Premise", s.felt("storyOverview"))
        bolk("Writing style", s.felt("storyWritingStyleCustomInput"))
        bolk("Response style", s.svarstil)
        bolk("Response length", when (lengde) {
            "kort" -> "Exactly one paragraph of at most four sentences. Never write a second paragraph."
            "middels" -> "Medium: about two paragraphs."
            "lang" -> "Long: three to five paragraphs."
            else -> ""
        })
        bolk("Where the story should go", s.felt("storyArcInstruction"))
        bolk("What should happen in the next response", s.felt("whatHappensNext"))
        if (s.tracker) bolk("Tracked info", s.felt("currentTrackedInfo"))
        bolk("The reader's own notes", s.egneNotater().take(3_000))
        if (notater) {
            bolk("Timeline so far", s.notat("Tidslinje").lines().filter { it.isNotBlank() }.takeLast(12).joinToString("\n"))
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
        if (lengde == "kort") historikk[historikk.size - 1] = historikk.last().let { Melding(it.rolle, it.tekst + "\n\n(Answer with one paragraph only.)") }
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

    private const val BIT = 12_000

    fun nesteNotat(s: Samtale, notert: Int, alle: Boolean): Int? {
        val deler = s.deler()
        val turer = deler.count { it.din }
        if (turer - notert < (if (alle) 1 else NOTAT_HVER)) return null
        var handlinger = 0
        var lengde = 0
        for (d in deler) {
            if (d.din) {
                if (handlinger >= notert && lengde > BIT) return handlinger
                handlinger++
            }
            if ((handlinger > notert || notert == 0 && handlinger == 0) && !d.skjult) lengde += d.tekst.length
        }
        return turer
    }

    fun notatMeldinger(s: Samtale, fra: Int, til: Int): List<Melding> {
        val nytt = s.turerMellom(fra, til).takeLast(BIT + 4_000)
        val system = """
            You keep the notes for a long story so the narrator remembers what really happened. Update the notes with the new part of the story.
            - Tidslinje: the big picture only, oldest first, each line starting with "- ". One line per chapter or turning point of the story (a new place, a goal reached or lost, a death, a betrayal, a big reveal), never single actions or conversations. At most 12 lines: when it grows past that, merge the oldest lines into broader ones.
            - Personer: one entry per person who matters: "- Name: who they are; what they want; how they relate to the reader; status and where last seen". At most two lines each.
            - Steder og ting: only places and things that still matter for the story ahead, "- Name: what it is and why it matters", one short line each, at most 10 lines. Skip places that were only passed through and things that are used up or forgotten.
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

    fun trackerMeldinger(s: Samtale): List<Melding> {
        val nylig = s.deler().filter { !it.skjult }.takeLast(6).joinToString("\n\n") { (if (it.din) "> " else "") + it.tekst }
        return listOf(
            Melding("system", "You keep the tracked info for an interactive story up to date. Update it so it matches the latest events: stats, items, places, relationships, time and anything else it tracks. Keep its format, headings and order, and change only what the story changed. Answer with the updated tracked info only, nothing else."),
            Melding("user", "Tracked info:\n\n${s.felt("currentTrackedInfo").trim()}\n\nLatest part of the story:\n\n$nylig"),
        )
    }

    fun malMeldinger(s: Samtale): List<Melding> {
        val start = s.felt("storyOverview")
        val nylig = s.tekst.takeLast(6_000)
        return listOf(
            Melding("system", "Make a short template for tracking the important facts of an interactive story: the main character's state, inventory, the people they have met, quests or goals, and anything else this story needs. Fill in what is already known. Plain text with short lines, like \"Level: 1\" or \"Inventory:\" followed by \" - item\". Answer with the template only, in the language of the story."),
            Melding("user", "Premise:\n$start\n\nStory so far (end):\n$nylig"),
        )
    }

    fun rens(svar: String) = svar.trim().removePrefix("```").removeSuffix("```").trim()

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
            s.settNotat(navn, (faste + ny.lines()).joinToString("\n").trim().take(if (navn == "Tidslinje") MAKS_NOTAT / 4 else MAKS_NOTAT))
        }
        return true
    }
}
