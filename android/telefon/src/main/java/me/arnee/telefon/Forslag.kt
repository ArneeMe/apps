package me.arnee.telefon

object Forslag {
    private val TASTER = mapOf('2' to "abcåäæ", '3' to "defé", '4' to "ghi", '5' to "jkl", '6' to "mnoøö", '7' to "pqrs", '8' to "tuvü", '9' to "wxyz")
    private val SIFFER = TASTER.flatMap { (s, b) -> b.map { it to s } }.toMap()

    fun sifre(ord: String) = ord.lowercase().mapNotNull { SIFFER[it] ?: it.takeIf { c -> c.isDigit() } }.joinToString("")

    fun finn(tastet: String, alle: List<Kontakt>, antall: Int = 3): List<Kontakt> {
        val t = tastet.filter { it.isDigit() }
        if (t.length < 2 || tastet.any { it in "*#" }) return emptyList()
        fun poeng(k: Kontakt): Int {
            val ord = k.navn.split(' ', '-').filter { it.isNotEmpty() }.map { sifre(it) }
            val nummer = k.nummer.filter { it.isDigit() }
            return when {
                ord.firstOrNull()?.startsWith(t) == true -> 0
                ord.any { it.startsWith(t) } || ord.joinToString("").startsWith(t) -> 1
                nummer.removePrefix("47").startsWith(t) || nummer.startsWith(t) -> 2
                t.length >= 3 && t in nummer -> 3
                else -> 9
            }
        }
        return alle.map { it to poeng(it) + if (it.arkivert) 4 else 0 }.filter { it.second < 9 }.sortedBy { it.second }.map { it.first }.distinctBy { it.nummer.filter { c -> c.isDigit() }.takeLast(8) }.take(antall)
    }
}
