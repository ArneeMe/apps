package me.arnee.sms

object Engangskode {
    private val ORD = Regex("""kode|code|passord|otp|\bpin\b|verifi|bekreft|engangs|innlogging|log ?in""", RegexOption.IGNORE_CASE)
    private val TALL = Regex("""(?<![\d+.,/:\-])(?:[A-Z]{1,2}-)?(\d{4,8}|\d{3}[ -]\d{3})(?![\d/:]|[.,]\d|[ -]\d| ?kr)""")

    fun finn(tekst: String): String? {
        val ord = ORD.findAll(tekst).map { it.range.first }.toList().ifEmpty { return null }
        return TALL.findAll(tekst).map { it.groupValues[1].filter { c -> c.isDigit() } to it.range.first }
            .filter { (t, _) -> !(t.length == 4 && t.take(2) in listOf("19", "20") && ord.size < 2 && TALL.findAll(tekst).count() > 1) }
            .minByOrNull { (_, p) -> ord.minOf { kotlin.math.abs(it - p) } }?.first
    }
}

object Utdrag {
    fun rundt(tekst: String, q: String): String {
        val en = tekst.replace(Regex("\\s+"), " ").trim()
        val i = en.indexOf(q, ignoreCase = true)
        return if (i < 30) en else "…" + en.substring(en.indexOf(' ', i - 25) + 1)
    }
}
