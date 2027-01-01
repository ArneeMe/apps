package me.arnee.telefon

object Nummertekst {
    private val KANDIDAT = Regex("""[+*#]{0,2}\(?\d[\d \t\u00a0().\-/*#]*""")
    private val DATO = Regex("""\b\d{1,2}[./]\d{1,2}[./]\d{2,4}\b""")
    private val LANDKODE = Regex("""(\+\d{1,3}[ \u00a0]?)\(0\)""")

    private fun rent(t: String): String {
        val s = t.filter { it.isDigit() || it in "+*#" }
        return if (s.startsWith("00") && s.length > 8) "+" + s.drop(2) else s
    }

    private fun poeng(s: String): Int {
        val n = s.count { it.isDigit() }
        return when {
            s.startsWith("+") && n in 7..15 -> 4
            n == 8 -> 3
            n in 5..15 -> 2
            n in 3..4 || n == 2 && s[0] in "*#" -> 1
            else -> 0
        }
    }

    fun finn(tekst: String): String? {
        val funnet = KANDIDAT.findAll(LANDKODE.replace(DATO.replace(tekst.removePrefix("tel:"), "\n"), "$1")).map { it.value }.flatMap { k ->
            val hel = rent(k)
            val deler = k.split(' ', '\t', '\u00a0').map { rent(it) }
            if (poeng(hel) > 1 && deler.none { it.length != hel.length && poeng(it) > 2 }) listOf(hel) else listOf(hel) + deler
        }.toList()
        return funnet.filter { poeng(it) > 0 }.maxByOrNull { poeng(it) }
    }
}
