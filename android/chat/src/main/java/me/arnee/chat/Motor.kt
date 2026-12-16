package me.arnee.chat

object Motor {
    private const val HISTORIKK = 22_000
    const val SAMMENDRAGBIT = 8_000
    private const val SAMMENDRAG_MAKS = 5_000
    private const val MINNER = 3_500
    const val NOTAT_HVER = 6
    private const val MAKS_NOTAT = 6_000
    private val MAKS_LINJER = mapOf("Tidslinje" to 25, "Bipersoner" to 15, "Steder og ting" to 16, "Åpne tråder" to 8)
    private const val KORT = 300
    private const val PLAN = "\n\nBefore the reply, write a short private plan inside <plan></plan>, in two or three short lines: what the reader meant, who is present right now, and what happens next. The reader never sees it. Then write the reply itself, following the notes above."

    fun utenPlan(t: String): String {
        val s = t.trimStart()
        if (s.isEmpty() || "<plan>".startsWith(s, ignoreCase = true)) return ""
        if (!s.startsWith("<plan>", ignoreCase = true)) return s
        val e = s.indexOf("</plan>", ignoreCase = true)
        return if (e < 0) "" else s.substring(e + 7).trimStart()
    }

    fun kortSlutt(alt: String): Pair<Int, Boolean> {
        var i = alt.indexOf("\n\n")
        while (i >= 0) {
            if (i >= KORT && alt[i - 1] in ".!?\"”»…*)") return i to true
            i = alt.indexOf("\n\n", i + 2)
        }
        return alt.trimEnd('\n').length to false
    }

    private val GRUNN = """
        You are the narrator of an interactive story. The reader writes what they do or say. Continue the story from there: describe what happens next and how the world and the other characters respond.
        Write in second person ("you") and in the language the reader uses. Never decide the reader's next action or speak for them. Stop at a point where the reader can act.
        What the reader writes happens exactly as written, including how others look or feel when the reader says so. Never repeat or rephrase the reader's words, and never give the reader's idea to another character: the others react to it with their own thoughts, feelings and opinions, and may disagree.
        The reader types fast on a phone, with typos, missing words and run-together sentences. Work out what they mean, not what they literally typed ("sicn" is "sick", "ywars" is "years"). "I ..." is what the reader does, and their words in quotes or plain speech are what they say.
        Move the story forward in every reply with something new. Do not reuse phrases, gestures or descriptions from your earlier replies (like the same look or the same opening), and keep names, places and facts exactly as they are in the story and the notes.
    """.trimIndent()

    private fun fast(s: Samtale, instruks: String): String {
        val system = StringBuilder(GRUNN)
        fun bolk(tittel: String, innhold: String) {
            if (innhold.isNotBlank()) system.append("\n\n## ").append(tittel).append('\n').append(innhold.trim())
        }
        bolk("Always", instruks)
        bolk("Premise", s.felt("storyOverview"))
        bolk("Writing style", s.felt("storyWritingStyleCustomInput"))
        bolk("Response style", s.svarstil)
        system.append("\n\nEach message from the reader may end with notes for that reply (tracked info, story notes, length). Use them, but never mention them.")
        return system.toString()
    }

    private fun kutt(deler: List<Del>): Int {
        val total = deler.sumOf { it.tekst.length }
        val steg = HISTORIKK / 2
        val kutt = if (total <= HISTORIKK) 0 else ((total - HISTORIKK) / steg + 1) * steg
        var sum = 0
        var start = 0
        while (start < deler.size && sum < kutt) sum += deler[start++].tekst.length
        return start
    }

    fun skjulte(s: Samtale): Int {
        val deler = s.deler().filter { !it.skjult }
        return deler.take(kutt(deler)).count { it.din }
    }

    private fun historikk(deler: List<Del>): MutableList<Melding> {
        val start = kutt(deler)
        val ut = mutableListOf<Melding>()
        for (d in deler.drop(start)) {
            val rolle = if (d.din) "user" else "assistant"
            val forrige = ut.lastOrNull()
            if (forrige != null && forrige.rolle == rolle) ut[ut.size - 1] = Melding(rolle, forrige.tekst + "\n\n" + d.tekst)
            else ut.add(Melding(rolle, d.tekst))
        }
        if (start > 0 && ut.firstOrNull()?.rolle == "assistant") ut.add(0, Melding("user", "(The story continues from earlier.)"))
        return ut
    }

    private val VANLIG = "You are a helpful assistant. Answer clearly and directly, in the language the user writes in."

    fun vanlig(s: Samtale, lengde: String): List<Melding> {
        val system = StringBuilder(VANLIG)
        fun bolk(tittel: String, innhold: String) {
            if (innhold.isNotBlank()) system.append("\n\n## ").append(tittel).append('\n').append(innhold.trim())
        }
        bolk("About this conversation", s.felt("storyOverview"))
        if (s.tracker) bolk("Facts to remember", s.felt("currentTrackedInfo"))
        bolk("The user's notes", s.egneNotater().take(6_000))
        bolk("Length", when (lengde) {
            "kort" -> "Keep answers short: one paragraph."
            "middels" -> "Medium length answers."
            "lang" -> "Long, detailed answers."
            else -> ""
        })
        val historikk = historikk(s.deler().filter { !it.skjult })
        if (historikk.isEmpty() || historikk.last().rolle == "assistant") historikk.add(Melding("user", "Continue."))
        return listOf(Melding("system", system.toString())) + historikk
    }

    private fun forlop(s: Samtale, deler: List<Del>): MutableList<Melding> {
        val historikk = historikk(deler)
        val skjulte = deler.take(kutt(deler)).count { it.din }
        val tidligere = sammendrag(s).filter { it.fra <= skjulte }.joinToString("\n\n") { it.tekst }
        if (tidligere.isEmpty()) return historikk
        val inn = "Earlier in the story, before the part below (summaries, oldest first):\n\n$tidligere\n\n---\n\n"
        if (historikk.firstOrNull()?.rolle == "user") historikk[0] = Melding("user", inn + historikk[0].tekst)
        else historikk.add(0, Melding("user", inn + "(The story continues.)"))
        return historikk
    }

    fun meldinger(s: Samtale, notater: Boolean, lengde: String = "", instruks: String = "", minner: List<String> = emptyList()): List<Melding> {
        if (!notater) return vanlig(s, lengde)
        val deler = s.deler().filter { !it.skjult }
        val notat = StringBuilder()
        fun bolk(tittel: String, innhold: String) {
            if (innhold.isNotBlank()) notat.append("\n\n## ").append(tittel).append('\n').append(innhold.trim())
        }
        bolk("Status of the story", s.notat(Samtale.STATUS))
        if (s.tracker) bolk("Tracked info", s.felt("currentTrackedInfo"))
        bolk("The reader's own notes (always true, never contradict them)", s.egneNotater().take(6_000))
        if (notater) {
            bolk("Timeline so far", s.notat("Tidslinje").lines().filter { it.isNotBlank() }.takeLast(25).joinToString("\n"))
            bolk("Main characters", s.notat("Hovedpersoner").take(2_500))
            bolk("Side characters", (s.notat("Bipersoner") + "\n" + s.notat(Samtale.GAMLE)).trim().take(2_000))
            bolk("Places and things", s.notat("Steder og ting").take(2_500))
            bolk("Open threads", s.notat("Åpne tråder").take(1_500))
        }
        var plass = MINNER
        bolk("Earlier moments that may matter now (exact excerpts from the story)", minner.filter { plass > 0 }.map { it.take(plass).also { t -> plass -= t.length } }.joinToString("\n\n[…]\n\n"))
        bolk("Where the story should go", s.felt("storyArcInstruction"))
        bolk("What should happen in this reply", s.felt("whatHappensNext"))
        bolk("Length", when (lengde) {
            "kort" -> "Short: one paragraph of at most about 80 words. Lines of dialogue go inside that one paragraph."
            "middels" -> "About two paragraphs."
            "lang" -> "Three to five paragraphs."
            else -> ""
        })
        val ut = mutableListOf(Melding("system", fast(s, instruks)))
        val historikk = forlop(s, deler)
        val siste = historikk.indexOfLast { it.rolle == "user" }
        if (historikk.lastOrNull()?.rolle == "assistant") {
            if (siste >= 0 && notat.isNotEmpty()) historikk[siste] = historikk[siste].let { Melding(it.rolle, it.tekst + "\n\n---\nNotes for this reply:" + notat) }
            if (siste < 0) historikk.add(0, Melding("user", "(Begin.)" + if (notat.isNotEmpty()) "\n\n---\nNotes for this reply:$notat" else ""))
            historikk[historikk.size - 1] = historikk.last().let { Melding(it.rolle, it.tekst + "\n\n") }
            return ut + historikk
        }
        if (historikk.isEmpty()) historikk.add(Melding("user", "(Begin the story.)"))
        val handling = deler.lastOrNull()?.takeIf { it.din }?.tekst
        if (notat.isNotEmpty()) historikk[historikk.size - 1] = historikk.last().let { Melding(it.rolle, it.tekst + "\n\n---\nNotes for this reply:" + notat + (if (handling != null) "\n\n## What the reader just wrote (respond to this)\n$handling" else "") + PLAN) }
        return ut + historikk
    }

    fun varmMeldinger(s: Samtale, instruks: String): List<Melding> {
        val historikk = forlop(s, s.deler().filter { !it.skjult })
        historikk.add(Melding("user", "(Wait.)"))
        return listOf(Melding("system", fast(s, instruks))) + historikk
    }

    private const val BIT = 12_000

    fun nesteNotat(s: Samtale, notert: Int, alle: Boolean): Int? {
        val turer = s.turer
        if (turer - notert < (if (alle) 1 else NOTAT_HVER)) return null
        return ferdigBit(s, notert, BIT) ?: turer
    }

    private fun ferdigBit(s: Samtale, notert: Int, bit: Int): Int? {
        val deler = s.deler()
        var handlinger = 0
        var lengde = 0
        for (d in deler) {
            if (d.din) {
                if (handlinger >= notert && lengde > bit) return handlinger
                handlinger++
            }
            if ((handlinger > notert || notert == 0 && handlinger == 0) && !d.skjult) lengde += d.tekst.length
        }
        return null
    }

    class Bit(val fra: Int, val til: Int, val tekst: String)

    fun sammendrag(s: Samtale): List<Bit> {
        val ut = mutableListOf<Bit>()
        var fra = -1
        var til = 0
        val b = StringBuilder()
        fun ferdig() {
            if (fra >= 0 && b.isNotBlank()) ut.add(Bit(fra, til, b.toString().trim()))
            b.setLength(0)
        }
        for (l in s.notat(Samtale.SAMMENDRAG).lines()) {
            val m = Regex("^###\\s*(\\d+)\\s*-\\s*(\\d+)\\s*$").find(l.trim())
            if (m != null) {
                ferdig()
                fra = m.groupValues[1].toInt()
                til = m.groupValues[2].toInt()
            } else b.append(l).append('\n')
        }
        ferdig()
        return ut
    }

    fun settSammendrag(s: Samtale, biter: List<Bit>) =
        s.settNotat(Samtale.SAMMENDRAG, biter.joinToString("\n\n") { "### ${it.fra}-${it.til}\n${it.tekst.trim()}" })

    fun nesteSammendrag(s: Samtale): Pair<Int, Int>? {
        val fra = sammendrag(s).lastOrNull()?.til ?: 0
        val til = ferdigBit(s, fra, SAMMENDRAGBIT) ?: return null
        return if (til > fra) fra to til else null
    }

    fun sammendragMeldinger(s: Samtale, fra: Int, til: Int): List<Melding> {
        val for_ = sammendrag(s).lastOrNull()?.tekst.orEmpty()
        return listOf(
            Melding("system", "You summarize one part of a long story so the narrator can remember it later. Write a dense summary of what happens in this part, in order: events, decisions, discoveries, what people said that matters, the names of people and places, things gained or lost, promises and changes in relationships. Keep concrete details that may come back later, like names, numbers, descriptions and where things are. 100 to 200 words, past tense, in the language of the story. Answer with the summary only."),
            Melding("user", "What came just before (for context only):\n\n${for_.ifBlank { "(this is the beginning)" }}\n\nPart to summarize:\n\n${s.turerMellom(fra, til).take(SAMMENDRAGBIT + 6_000)}"),
        )
    }

    fun slaSammenMeldinger(s: Samtale): List<Melding>? {
        val biter = sammendrag(s)
        if (biter.size < 2 || biter.sumOf { it.tekst.length } <= SAMMENDRAG_MAKS) return null
        val eldste = biter.take(4)
        return listOf(
            Melding("system", "You combine summaries of consecutive parts of a long story into one shorter summary of the whole stretch, oldest first. Keep what matters for the rest of the story: turning points, decisions, discoveries, who people are, where things are, promises and open conflicts. Drop small details. At most 250 words, past tense, in the language of the story. Answer with the summary only."),
            Melding("user", eldste.joinToString("\n\n") { "Part ${it.fra}-${it.til}:\n${it.tekst}" }),
        )
    }

    fun lesSlaSammen(s: Samtale, svar: String): Boolean {
        val ny = rens(svar)
        val biter = sammendrag(s)
        if (ny.isEmpty() || biter.size < 2) return false
        val eldste = biter.take(4)
        settSammendrag(s, listOf(Bit(eldste.first().fra, eldste.last().til, ny)) + biter.drop(4))
        return true
    }

    fun passasjer(s: Samtale): List<Pair<Int, String>> {
        val ut = mutableListOf<Pair<Int, String>>()
        var tur = 0
        val b = StringBuilder()
        fun ferdig() {
            if (b.isNotBlank()) ut.add(tur to b.toString())
            b.setLength(0)
        }
        for (d in s.deler()) {
            if (d.skjult) continue
            if (d.din) {
                ferdig()
                tur++
            } else if (b.length > 1_200) ferdig()
            if (b.isNotEmpty()) b.append("\n\n")
            b.append(if (d.din) "> " else "").append(d.tekst)
        }
        ferdig()
        return ut
    }

    fun nokkel(t: String) = "${t.hashCode()}_${t.length}"

    fun velg(s: Samtale, vektorer: Map<String, FloatArray>, sporsmal: FloatArray, antall: Int = 4): List<String> {
        val skjulte = skjulte(s)
        return passasjer(s).filter { it.first < skjulte }.mapNotNull { (tur, t) -> vektorer[nokkel(t)]?.let { Triple(tur, t, likhet(it, sporsmal)) } }
            .sortedByDescending { it.third }.take(antall).sortedBy { it.first }.map { it.second }
    }

    private fun likhet(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size) return -1f
        var ab = 0f
        var aa = 0f
        var bb = 0f
        for (i in a.indices) {
            ab += a[i] * b[i]
            aa += a[i] * a[i]
            bb += b[i] * b[i]
        }
        return if (aa == 0f || bb == 0f) -1f else ab / Math.sqrt((aa * bb).toDouble()).toFloat()
    }

    fun notatMeldinger(s: Samtale, fra: Int, til: Int): List<Melding> {
        val nytt = s.turerMellom(fra, til).takeLast(BIT + 4_000)
        val system = """
            You keep the notes for a long story so the storyteller remembers what really happened. Update the notes with the new part of the story.
            The reader is the main character, written as "you" in the story (their actions start with "> "). In the notes, call them by their name if the story gives one, otherwise "you". Never call them "the narrator", and never list them under Hovedpersoner or Bipersoner.
            - Tidslinje: the important things that happened, oldest first, each line starting with "- ". One line per event that matters later: turning points, discoveries, decisions, deaths, betrayals, promises, fights won or lost, changes in relationships. Give the key detail in the line (who, what, why), but skip small talk and everyday actions. At most 25 lines: when it grows past that, merge the oldest lines into short chapter summaries.
            - Hovedpersoner: the few main characters the story is about besides the reader, at most 4. For each: "- Name: who they are, what they want, how they relate to the reader, and where they are now", up to four lines.
            - Bipersoner: everyone else who still matters, at most 15, one short line each: "- Name: who they are". Move someone to Hovedpersoner if they become central, and drop people who are gone for good or no longer matter.
            - Steder og ting: the important places and things only, at most 8. For a place: "- Name: what it looks and feels like, what is there, and why it matters", up to two lines. For a thing: one line on what it is, who has it and why it matters. Skip places that were only passed through and things that no longer matter.
            - Åpne tråder: unresolved promises, mysteries and conflicts that still matter, one short line each starting with "- ", at most 8. Remove the ones that are resolved.
            Recent small events do not belong in the notes: put a turning point in Tidslinje, and let everything else go. Keep the notes short and keep every fact that still matters, changing a fact only when the story changed it. Never change or remove lines that start with "* ". Not too much, not too little: short lines, only what matters later. Write in the language of the story.
            Answer with exactly these five headings and the notes under them, nothing else:
            ## Tidslinje
            ## Hovedpersoner
            ## Bipersoner
            ## Steder og ting
            ## Åpne tråder
        """.trimIndent()
        val gamle = s.notat(Samtale.GAMLE).trim()
        val na = Samtale.NOTATER.joinToString("\n\n") { "## $it\n" + s.notat(it).trim() } +
            if (gamle.isEmpty()) "" else "\n\n## Personer (old list: sort these into Hovedpersoner and Bipersoner)\n$gamle"
        return listOf(
            Melding("system", system),
            Melding("user", "Current notes:\n\n$na\n\nNew part of the story:\n\n$nytt"),
        )
    }

    const val STATUSBIT = 20_000

    fun statusMeldinger(sammendrag: String, del: String, nr: Int, av: Int): List<Melding> = listOf(
        Melding("system", """
            You write the status of a long interactive story: the summary a narrator reads to remember what matters. You get the status so far and the next part of the story (part $nr of $av), and you answer with the updated status.
            Write it in a few short paragraphs, in this order: what the story is about and the main things that have happened; where the reader is now and what is going on; the people who matter most and how they relate to the reader; goals, open questions and what is at stake.
            Only what matters for the story: big events, decisions, discoveries, relationships and conflicts. Leave out small talk, everyday actions and side details. At most 400 words. Write in the language of the story. Answer with the status only.
        """.trimIndent()),
        Melding("user", "Status so far:\n\n${sammendrag.ifBlank { "(none yet)" }}\n\nNext part of the story:\n\n$del"),
    )

    fun trackerMeldinger(s: Samtale): List<Melding> {
        val nylig = s.deler().filter { !it.skjult }.takeLast(6).joinToString("\n\n") { (if (it.din) "> " else "") + it.tekst }
        return listOf(
            Melding("system", "You keep the tracked info for an interactive story up to date. It describes the current state only: stats, items, place, relationships, time and anything else it tracks. Change only what the story changed, keep its format, headings and order, and never add a log or list of events. It must not grow: remove what no longer matters. Answer with the updated tracked info only, nothing else."),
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
        val gamle = s.notat(Samtale.GAMLE)
        if (gamle.isNotBlank()) {
            val faste = gamle.lines().filter { it.trim().startsWith("* ") }
            if (faste.isNotEmpty()) bolker.getOrPut("Bipersoner") { StringBuilder() }.append('\n').append(faste.joinToString("\n"))
            s.faner().firstOrNull { it.tekst("title") == Samtale.GAMLE }?.let { s.slettFane(it) }
        }
        for (navn in Samtale.NOTATER) {
            val linjer = bolker[navn]?.toString()?.trim()?.lines()?.map { it.replace(Regex("^\\s*[-•]\\s*\\*\\s+"), "* ") } ?: continue
            val ny = linjer.joinToString("\n")
            val faste = s.notat(navn).lines().filter { it.startsWith("* ") && !ny.contains(it) }
            val vanlige = linjer.filter { it.isNotBlank() && !it.startsWith("* ") }
            val maks = MAKS_LINJER[navn] ?: vanlige.size
            val beholdt = if (navn == "Tidslinje" || navn == "Åpne tråder") vanlige.takeLast(maks) else vanlige.take(maks)
            val alle = faste + linjer.filter { it.startsWith("* ") || it in beholdt }
            s.settNotat(navn, alle.joinToString("\n").trim().take(if (navn == "Tidslinje") MAKS_NOTAT / 2 else MAKS_NOTAT / 3))
        }
        return true
    }
}
