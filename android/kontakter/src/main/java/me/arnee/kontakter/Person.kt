package me.arnee.kontakter

import java.text.Collator
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class Sort(val mime: String, val typer: List<Pair<Int, String>>, val nytt: Int) {
    TELEFON("vnd.android.cursor.item/phone_v2", listOf(2 to "Mobil", 1 to "Hjem", 3 to "Jobb", 17 to "Jobbmobil", 12 to "Hovednummer", 7 to "Annet", 5 to "Faks hjemme", 4 to "Faks jobb", 6 to "Personsøker"), 2),
    EPOST("vnd.android.cursor.item/email_v2", listOf(1 to "Hjem", 2 to "Jobb", 4 to "Mobil", 3 to "Annet"), 1),
    ADRESSE("vnd.android.cursor.item/postal-address_v2", listOf(1 to "Hjem", 2 to "Jobb", 3 to "Annet"), 1),
    NETTSIDE("vnd.android.cursor.item/website", listOf(1 to "Nettside", 2 to "Blogg", 3 to "Profil", 4 to "Hjem", 5 to "Jobb", 7 to "Annet"), 1);

    fun navn(type: Int, etikett: String?) = if (type == 0 && !etikett.isNullOrBlank()) etikett else typer.firstOrNull { it.first == type }?.second ?: "Annet"
}

data class Rad(val verdi: String, val type: Int, val etikett: String? = null, val ider: List<Long> = emptyList(), val laast: Boolean = false, val adresse: Adresse? = null) {
    fun lik(a: Rad) = verdi == a.verdi && type == a.type && etikett.orEmpty() == a.etikett.orEmpty()
}

data class Adresse(val gate: String = "", val postnummer: String = "", val sted: String = "", val fylke: String = "", val land: String = "") {
    fun tekst() = listOf(gate, listOf(postnummer, sted, fylke).filter { it.isNotBlank() }.joinToString(" "), land).filter { it.isNotBlank() }.joinToString("\n")

    companion object {
        private val POST = Regex("""(?:NO?-)?(\d{4,5}) +(\D.*)""")

        fun les(tekst: String): Adresse {
            val l = tekst.lines().flatMap { it.split(", ") }.map { it.trim() }.filter { it.isNotEmpty() }
            val i = l.indexOfLast { POST.matches(it) }
            if (i < 0) return Adresse(gate = l.joinToString("\n"))
            val (nr, sted) = POST.matchEntire(l[i])!!.destructured
            return Adresse(l.take(i).joinToString("\n"), nr, sted, "", l.drop(i + 1).joinToString("\n"))
        }
    }
}

data class Annet(val mime: String, val verdier: List<String?>)

data class Person(
    val fornavn: String = "",
    val mellomnavn: String = "",
    val etternavn: String = "",
    val foran: String = "",
    val etter: String = "",
    val visning: String = "",
    val kallenavn: String = "",
    val firma: String = "",
    val avdeling: String = "",
    val stilling: String = "",
    val rader: Map<Sort, List<Rad>> = emptyMap(),
    val bursdag: String = "",
    val notat: String = "",
    val annet: List<Annet> = emptyList(),
    val grupper: List<String> = emptyList(),
    val favoritt: Boolean = false,
    val id: Long = 0,
    val nokkel: String = "",
    val bilde: ByteArray? = null,
) {
    fun rader(s: Sort) = rader[s].orEmpty()
    val telefoner get() = rader(Sort.TELEFON)
    val eposter get() = rader(Sort.EPOST)
    val navn: String
        get() = listOf(foran, fornavn, mellomnavn, etternavn, etter).filter { it.isNotBlank() }.joinToString(" ")
            .ifEmpty { visning.ifEmpty { kallenavn.ifEmpty { firma.ifEmpty { telefoner.firstOrNull()?.verdi ?: eposter.firstOrNull()?.verdi ?: "Uten navn" } } } }
    val arkivert get() = ARKIV in grupper
    val tom get() = listOf(fornavn, mellomnavn, etternavn, kallenavn, firma, stilling, bursdag, notat).all { it.isBlank() } && rader.values.all { it.isEmpty() }
}

const val ARKIV = "Arkiv"

object Nummer {
    fun kjerne(n: String): String {
        var s = n.filter { it.isDigit() || it == '+' }
        if (s.startsWith("00")) s = "+" + s.drop(2)
        if (s.startsWith("+47") && s.length == 11) s = s.drop(3)
        return s
    }

    fun pent(n: String): String {
        val k = kjerne(n)
        val norsk = k.length == 8 && k.all { it.isDigit() }
        val foran = if (n.trim().startsWith("+47") || n.trim().startsWith("0047")) "+47 " else ""
        return when {
            !norsk -> n
            k[0] == '4' || k[0] == '9' -> foran + "${k.substring(0, 3)} ${k.substring(3, 5)} ${k.substring(5)}"
            else -> foran + k.chunked(2).joinToString(" ")
        }
    }
}

object Bursdag {
    private val FULL = Regex("""(\d{4})-(\d{2})-(\d{2}).*""")
    private val UTEN = Regex("""--(\d{2})-?(\d{2}).*""")
    private val KORT = Regex("""(\d{4})(\d{2})(\d{2})""")
    private val SKREVET = Regex("""(\d{1,2})[.\-/ ]+(\d{1,2})(?:[.\-/ ]+(\d{4}))?\.?""")

    private fun gyldig(ar: Int?, m: Int, d: Int) = runCatching { LocalDate.of(ar ?: 2000, m, d) }.isSuccess

    private fun deler(iso: String): Triple<Int?, Int, Int>? {
        val t = (FULL.matchEntire(iso) ?: KORT.matchEntire(iso))?.destructured?.let { (a, m, d) -> Triple(a.toInt() as Int?, m.toInt(), d.toInt()) }
            ?: UTEN.matchEntire(iso)?.destructured?.let { (m, d) -> Triple(null, m.toInt(), d.toInt()) }
        return t?.takeIf { gyldig(it.first, it.second, it.third) }
    }

    fun iso(tekst: String): String? {
        val t = tekst.trim()
        deler(t)?.let { (a, m, d) -> return lag(a, m, d) }
        val (d, m, a) = SKREVET.matchEntire(t)?.destructured ?: return null
        val ar = a.toIntOrNull()
        return if (gyldig(ar, m.toInt(), d.toInt())) lag(ar, m.toInt(), d.toInt()) else null
    }

    private fun lag(a: Int?, m: Int, d: Int) = (if (a == null) "-" else "%04d".format(a)) + "-%02d-%02d".format(m, d)

    fun vis(iso: String): String = deler(iso)?.let { (a, m, d) -> "$d.$m." + (a ?: "") } ?: iso

    fun omtale(iso: String, idag: LocalDate): String {
        val (a, m, d) = deler(iso) ?: return ""
        fun i(ar: Int) = LocalDate.of(ar, m, 1).let { it.withDayOfMonth(minOf(d, it.lengthOfMonth())) }
        val neste = i(idag.year).let { if (it.isBefore(idag)) i(idag.year + 1) else it }
        val om = ChronoUnit.DAYS.between(idag, neste)
        val fyller = a?.let { "Fyller ${neste.year - it}" } ?: "Bursdag"
        return when (om) {
            0L -> "$fyller i dag"
            1L -> "$fyller i morgen"
            else -> "$fyller om $om dager"
        }
    }
}

class Endring(val oppdater: List<Rad>, val slett: List<Long>, val nye: List<Rad>)

fun endringer(gamle: List<Rad>, nye: List<Rad>): Endring {
    val beholdt = nye.filter { it.verdi.isNotBlank() }
    val ider = beholdt.flatMap { it.ider }.toSet()
    val etterId = gamle.associateBy { it.ider }
    return Endring(
        beholdt.filter { r -> r.ider.isNotEmpty() && etterId[r.ider]?.lik(r) == false },
        gamle.filter { !it.laast }.flatMap { it.ider }.filter { it !in ider },
        beholdt.filter { it.ider.isEmpty() && !it.laast },
    )
}

class Kort(val id: Long, val nokkel: String, val navn: String, val numre: List<String>, val eposter: List<String>, val ekstra: String = "", val favoritt: Boolean = false, val bilde: String? = null, val arkivert: Boolean = false) {
    private val soketekst = (listOf(navn, ekstra) + eposter).joinToString(" ").lowercase()
    private val sifre = numre.joinToString(" ") { Nummer.kjerne(it) }

    fun treff(q: String): Boolean {
        val t = q.trim().lowercase()
        if (t.isEmpty()) return true
        val tall = Nummer.kjerne(t)
        if (t.none { it.isLetter() } && tall.length > 1) return tall in sifre
        return t.split(' ').all { it in soketekst }
    }
}

object Duplikater {
    fun finn(alle: List<Kort>, ikke: Set<String>): List<List<Kort>> {
        val far = HashMap<Long, Long>()
        fun rot(a: Long): Long = far[a]?.takeIf { it != a }?.let { rot(it) } ?: a
        val like = HashMap<String, ArrayList<Kort>>()
        val aktive = alle.filter { !it.arkivert }
        for (k in aktive) {
            val navn = k.navn.lowercase().filter { it.isLetterOrDigit() || it == ' ' }.trim()
            val nokler = k.numre.map { Nummer.kjerne(it) }.filter { it.length >= 8 } + k.eposter.map { it.lowercase() } + listOfNotNull(navn.takeIf { ' ' in it }?.let { "navn:$it" })
            for (n in nokler.toSet()) like.getOrPut(n) { ArrayList() } += k
        }
        for (l in like.values) if (l.size in 2..5) for (k in l.drop(1)) far[rot(k.id)] = rot(l[0].id)
        return aktive.groupBy { rot(it.id) }.values.filter { it.size > 1 && merke(it) !in ikke }
    }

    fun finnes(p: Person, medNavn: Map<String, List<Kort>>) = medNavn[p.navn.trim().lowercase()].orEmpty().any { k ->
        k.numre.map { Nummer.kjerne(it) }.containsAll(p.telefoner.map { Nummer.kjerne(it.verdi) }) && k.eposter.map { it.lowercase() }.containsAll(p.eposter.map { it.verdi.lowercase() })
    }

    fun merke(l: List<Kort>) = l.map { it.nokkel }.sorted().joinToString("|")
}

val norsk: Collator by lazy { Collator.getInstance(Locale.forLanguageTag("nb-NO")) }
