package me.arnee.chat

class Del(val tekst: String, val din: Boolean, val skjult: Boolean)

class Samtale(val id: String, val rot: J.Obj) {
    companion object {
        const val PLASS = "<tracked_info_placeholder>"
        const val EGEN = "@@@custom"
        val NOTATER = listOf("Tidslinje", "Hovedpersoner", "Bipersoner", "Steder og ting", "Åpne tråder")
        const val STATUS = "Status"
        const val GAMLE = "Personer"
        const val SAMMENDRAG = "Sammendrag"
        val AUTO = listOf(STATUS, SAMMENDRAG) + NOTATER + GAMLE

        fun ny(id: String, tittel: String, format: String?): Samtale {
            val tema = {
                J.Obj().apply {
                    listOf("storyTextColor", "storyBackgroundColor", "storyFontFamily", "italicColor").forEach { this[it] = J.Str("") }
                    this["italicItalic"] = J.Bool(true)
                    this["quoteColor"] = J.Str("")
                    this["quoteItalic"] = J.Bool(true)
                    this["actionColor"] = J.Str("")
                    this["actionItalic"] = J.Bool(true)
                    this["advancedRules"] = J.Arr()
                }
            }
            val o = J.Obj()
            if (format != null) o["format"] = J.Str(format)
            o["title"] = J.Str(tittel)
            listOf("storyOverview", "storySoFar", "whatHappensNext", "storyArcInstruction").forEach { o[it] = J.Str("") }
            o["responseStyle"] = J.Str(EGEN)
            listOf("responseStyleCustomInput", "storyWritingStyleCustomInput", "currentTrackedInfo").forEach { o[it] = J.Str("") }
            o["infoTrackingEnabled"] = J.Str("")
            o["difficultyMode"] = J.Str("")
            o["shortcutButtons"] = J.Arr()
            o["backgroundVisual"] = J.Str("")
            o["backgroundVisualMobile"] = J.Str("")
            o["backgroundVisualMobileEnabled"] = J.Bool(false)
            o["backgroundMusic"] = J.Str("")
            o["customBackgrounds"] = J.Arr()
            o["customMusic"] = J.Arr()
            o["hideDefaultBackgrounds"] = J.Bool(false)
            o["hideDefaultMusic"] = J.Bool(false)
            o["musicRepeatMode"] = J.Str("repeat")
            o["themeSettingsByScheme"] = J.Obj().apply {
                this["light"] = tema()
                this["dark"] = tema()
            }
            o["notebook"] = J.Obj().apply {
                this["tabs"] = J.Arr()
                this["activeTabId"] = J.Str("")
            }
            o["imageGuidance"] = J.Str("")
            o["keptImages"] = J.Arr()
            o["sharedIntroMessage"] = J.Str("")
            return Samtale(id, o)
        }
    }

    fun felt(navn: String) = rot.tekst(navn)

    fun sett(navn: String, verdi: String) {
        rot[navn] = J.Str(verdi)
    }

    var tittel: String
        get() = felt("title").ifBlank { "Uten navn" }
        set(v) = sett("title", v)

    var tekst: String
        get() = felt("storySoFar")
        set(v) = sett("storySoFar", v)

    val tracker get() = rot["infoTrackingEnabled"].let { it is J.Str && it.v == "1" || it is J.Bool && it.v || it is J.Num && it.raa != "0" }

    fun settTracker(pa: Boolean) {
        rot["infoTrackingEnabled"] = J.Str(if (pa) "1" else "")
    }

    var svarstil: String
        get() = if (felt("responseStyle") == EGEN) felt("responseStyleCustomInput") else felt("responseStyle")
        set(v) {
            sett("responseStyle", EGEN)
            sett("responseStyleCustomInput", v)
        }

    fun deler(): List<Del> = tekst.split("\n\n").filter { it.isNotBlank() }.map {
        Del(if (it.startsWith("> ")) it.removePrefix("> ") else it, it.startsWith("> "), it.trim() == PLASS)
    }

    val turer get() = deler().count { it.din }

    fun leggTil(handling: String) {
        val linje = "> " + handling.trim().replace("\n\n", "\n")
        tekst = if (tekst.isBlank()) linje else tekst.trimEnd('\n') + "\n\n" + linje
    }

    fun svar(svar: String) {
        val ren = svar.trim()
        if (ren.isEmpty()) return
        tekst = if (tekst.isBlank()) ren else tekst.trimEnd('\n') + "\n\n" + ren
    }

    private fun sisteHandling(): Int {
        val t = tekst
        if (t.startsWith("> ")) {
            val senere = t.lastIndexOf("\n\n> ")
            return if (senere >= 0) senere else 0
        }
        return t.lastIndexOf("\n\n> ")
    }

    fun angre(): Boolean {
        val i = sisteHandling()
        if (i < 0) return false
        tekst = tekst.substring(0, i)
        return true
    }

    fun utenSisteSvar(): String? {
        val i = sisteHandling()
        if (i < 0) return null
        val fra = if (i == 0) 0 else i + 2
        val slutt = tekst.indexOf("\n\n", fra)
        val handling = (if (slutt < 0) tekst.substring(fra) else tekst.substring(fra, slutt)).removePrefix("> ")
        tekst = if (slutt < 0) tekst else tekst.substring(0, slutt)
        return handling
    }

    private fun fanerArr(): J.Arr {
        val bok = rot["notebook"] as? J.Obj ?: J.Obj().also { rot["notebook"] = it }
        return bok["tabs"] as? J.Arr ?: J.Arr().also { bok["tabs"] = it }
    }

    fun notat(tittel: String) = fanerArr().liste.filterIsInstance<J.Obj>().firstOrNull { it.tekst("title") == tittel }?.tekst("content").orEmpty()

    fun settNotat(tittel: String, innhold: String, na: Long = System.currentTimeMillis()) {
        val fane = fanerArr().liste.filterIsInstance<J.Obj>().firstOrNull { it.tekst("title") == tittel }
        if (fane != null) {
            fane["content"] = J.Str(innhold)
            fane["lastEditedTime"] = J.Num(na.toString())
            return
        }
        if (innhold.isBlank()) return
        val ny = J.Obj()
        ny["id"] = J.Str("tab_${na}_" + (1..4).map { "abcdefghijklmnopqrstuvwxyz0123456789".random() }.joinToString(""))
        ny["title"] = J.Str(tittel)
        ny["content"] = J.Str(innhold)
        ny["lastEditedTime"] = J.Num(na.toString())
        fanerArr().liste.add(ny)
        val bok = rot["notebook"] as J.Obj
        if (bok.tekst("activeTabId").isEmpty()) bok["activeTabId"] = ny["id"]!!
    }

    fun faner(): List<J.Obj> = fanerArr().liste.filterIsInstance<J.Obj>()

    fun egneNotater() = faner().filter { it.tekst("title") !in AUTO && it.tekst("content").isNotBlank() }
        .joinToString("\n\n") { "${it.tekst("title")}:\n${it.tekst("content").trim()}" }

    fun nyFane(tittel: String, na: Long = System.currentTimeMillis()): J.Obj {
        val ny = J.Obj()
        ny["id"] = J.Str("tab_${na}_" + (1..4).map { "abcdefghijklmnopqrstuvwxyz0123456789".random() }.joinToString(""))
        ny["title"] = J.Str(tittel)
        ny["content"] = J.Str("")
        ny["lastEditedTime"] = J.Num(na.toString())
        fanerArr().liste.add(ny)
        val bok = rot["notebook"] as J.Obj
        if (bok.tekst("activeTabId").isEmpty()) bok["activeTabId"] = ny["id"]!!
        return ny
    }

    fun festNye(tittel: String, for_: String, etter: String): String {
        if (tittel !in NOTATER) return etter
        val gamle = for_.lines().map { it.trim() }.toSet()
        return etter.lines().joinToString("\n") { l ->
            val t = l.trim()
            if (t.isEmpty() || t.startsWith("* ") || t in gamle) l else "* " + t.removePrefix("- ")
        }
    }

    fun settInnhold(fane: J.Obj, tittel: String, innhold: String, na: Long = System.currentTimeMillis()) {
        if (fane.tekst("title") == tittel && fane.tekst("content") == innhold) return
        fane["title"] = J.Str(tittel)
        fane["content"] = J.Str(innhold)
        fane["lastEditedTime"] = J.Num(na.toString())
    }

    fun slettFane(fane: J.Obj) {
        fanerArr().liste.remove(fane)
        val bok = rot["notebook"] as J.Obj
        if (faner().none { it.tekst("id") == bok.tekst("activeTabId") }) bok["activeTabId"] = faner().firstOrNull()?.get("id") ?: J.Str("")
    }

    fun biter(storrelse: Int): List<String> {
        val ut = mutableListOf<String>()
        val b = StringBuilder()
        for (d in deler()) {
            if (d.skjult) continue
            if (b.length > storrelse) {
                ut.add(b.toString())
                b.setLength(0)
            }
            if (b.isNotEmpty()) b.append("\n\n")
            b.append(if (d.din) "> " else "").append(d.tekst)
        }
        if (b.isNotEmpty()) ut.add(b.toString())
        return ut
    }

    fun turerMellom(fra: Int, til: Int): String {
        var handlinger = 0
        val ut = StringBuilder()
        for (d in deler()) {
            if (d.din) handlinger++
            if (d.skjult || handlinger > til || (handlinger <= fra && !(fra == 0 && handlinger == 0))) continue
            if (ut.isNotEmpty()) ut.append("\n\n")
            ut.append(if (d.din) "> " else "").append(d.tekst)
        }
        return ut.toString()
    }

    fun eksport(medNotater: Boolean): String {
        if (medNotater) return Json.skriv(rot)
        val kopi = Json.les(Json.skriv(rot)) as J.Obj
        val bok = kopi["notebook"] as? J.Obj ?: return Json.skriv(kopi)
        val faner = bok["tabs"] as? J.Arr ?: return Json.skriv(kopi)
        faner.liste.removeAll { it is J.Obj && it.tekst("title") in AUTO }
        if (faner.liste.none { it is J.Obj && it.tekst("id") == bok.tekst("activeTabId") }) {
            bok["activeTabId"] = (faner.liste.firstOrNull() as? J.Obj)?.get("id") ?: J.Str("")
        }
        return Json.skriv(kopi)
    }
}
