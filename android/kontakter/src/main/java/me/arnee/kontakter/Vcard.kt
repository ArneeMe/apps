package me.arnee.kontakter

import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.Base64
import java.util.UUID

object Vcard {
    private val TYPER = mapOf(
        Sort.TELEFON to mapOf(2 to "CELL", 1 to "HOME", 3 to "WORK", 17 to "WORK,CELL", 12 to "MAIN", 5 to "HOME,FAX", 4 to "WORK,FAX", 6 to "PAGER", 7 to "VOICE"),
        Sort.EPOST to mapOf(1 to "HOME", 2 to "WORK", 4 to "CELL", 3 to "INTERNET"),
        Sort.ADRESSE to mapOf(1 to "HOME", 2 to "WORK", 3 to "POSTAL"),
    )

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\r\n", "\n").replace("\n", "\\n").replace(",", "\\,").replace(";", "\\;")

    private fun brett(linje: String): String {
        val ut = StringBuilder()
        var plass = 75
        var brukt = 0
        var i = 0
        while (i < linje.length) {
            val c = linje.codePointAt(i)
            val b = if (c < 0x80) 1 else if (c < 0x800) 2 else if (c < 0x10000) 3 else 4
            if (brukt + b > plass) {
                ut.append("\r\n ")
                plass = 74
                brukt = 0
            }
            ut.appendCodePoint(c)
            brukt += b
            i += Character.charCount(c)
        }
        return ut.append("\r\n").toString()
    }

    fun skriv(p: Person): String {
        val ut = StringBuilder()
        fun l(s: String) = ut.append(brett(s))
        var gruppe = 0
        fun merket(navn: String, etikett: String, verdi: String) {
            gruppe++
            l("item$gruppe.$navn:$verdi")
            l("item$gruppe.X-ABLabel:${esc(etikett)}")
        }
        l("BEGIN:VCARD")
        l("VERSION:3.0")
        l("PRODID:-//arnee//Kontakter//NO")
        if (p.nokkel.isNotEmpty()) l("UID:urn:uuid:${UUID.nameUUIDFromBytes(p.nokkel.toByteArray())}")
        l("N:" + listOf(p.etternavn, p.fornavn, p.mellomnavn, p.foran, p.etter).joinToString(";") { esc(it) })
        l("FN:${esc(p.navn)}")
        if (p.kallenavn.isNotBlank()) l("NICKNAME:${esc(p.kallenavn)}")
        if (p.firma.isNotBlank() || p.avdeling.isNotBlank()) l("ORG:${esc(p.firma)}" + if (p.avdeling.isNotBlank()) ";${esc(p.avdeling)}" else "")
        if (p.stilling.isNotBlank()) l("TITLE:${esc(p.stilling)}")
        for ((sort, navn) in listOf(Sort.TELEFON to "TEL", Sort.EPOST to "EMAIL", Sort.ADRESSE to "ADR")) for (r in p.rader(sort)) {
            val verdi = if (sort == Sort.ADRESSE) (r.adresse ?: Adresse.les(r.verdi)).let { a -> listOf("", "", a.gate, a.sted, a.fylke, a.postnummer, a.land).joinToString(";") { esc(it) } } else esc(r.verdi)
            val type = TYPER.getValue(sort)[r.type]
            if (type == null) merket(navn, sort.navn(r.type, r.etikett), verdi) else l("$navn;" + type.split(",").joinToString(";") { "TYPE=$it" } + ":$verdi")
        }
        for (r in p.rader(Sort.NETTSIDE)) l("URL:${esc(r.verdi)}")
        if (p.bursdag.isNotBlank()) l("BDAY:${p.bursdag}")
        if (p.notat.isNotBlank()) l("NOTE:${esc(p.notat)}")
        if (p.grupper.isNotEmpty()) l("CATEGORIES:" + p.grupper.joinToString(",") { esc(it) })
        if (p.favoritt) l("X-ANDROID-STARRED:1")
        for (a in p.annet) l("X-ANDROID-CUSTOM:${a.mime};" + a.verdier.joinToString(";") { esc(it.orEmpty()) })
        p.bilde?.let { l("PHOTO;ENCODING=b;TYPE=JPEG:" + Base64.getEncoder().encodeToString(it)) }
        l("END:VCARD")
        return ut.toString()
    }

    private class Linje(val gruppe: String, val navn: String, val typer: Set<String>, val ra: String, private val koding: String, private val tegnsett: String) {
        fun tekst(): String = if (koding == "QUOTED-PRINTABLE") qp(ra, tegnsett) else ra
        fun bytes(): ByteArray? = runCatching {
            if (ra.startsWith("data:")) Base64.getMimeDecoder().decode(ra.substringAfter("base64,")) else if (koding == "B" || koding == "BASE64") Base64.getMimeDecoder().decode(ra) else null
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    private fun qp(s: String, tegnsett: String): String {
        val ut = ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val tall = if (s[i] == '=' && i + 2 < s.length + 0 && i + 2 <= s.length - 1) s.substring(i + 1, i + 3).toIntOrNull(16) else null
            if (tall != null) {
                ut.write(tall)
                i += 3
            } else {
                ut.write(s[i].toString().toByteArray())
                i++
            }
        }
        return String(ut.toByteArray(), runCatching { Charset.forName(tegnsett) }.getOrDefault(Charsets.UTF_8))
    }

    private fun del(s: String, skille: Char): List<String> {
        val ut = ArrayList<String>()
        val b = StringBuilder()
        var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && i + 1 < s.length) {
                b.append(when (s[i + 1]) { 'n', 'N' -> '\n'; else -> s[i + 1] })
                i += 2
                continue
            }
            if (s[i] == skille) {
                ut += b.toString()
                b.clear()
            } else b.append(s[i])
            i++
        }
        return ut + b.toString()
    }

    private fun ren(s: String) = del(s, '\u0000')[0].trim()

    private fun linje(l: String): Linje? {
        var hermet = false
        val kolon = l.indices.firstOrNull { i ->
            if (l[i] == '"') hermet = !hermet
            l[i] == ':' && !hermet
        } ?: return null
        val hode = l.substring(0, kolon).split(';')
        val typer = LinkedHashSet<String>()
        var koding = ""
        var tegnsett = "UTF-8"
        for (q in hode.drop(1)) {
            val n = q.substringBefore('=', "").uppercase()
            val v = q.substringAfter('=').replace("\"", "")
            when {
                n == "ENCODING" -> koding = v.uppercase()
                n == "CHARSET" -> tegnsett = v
                n == "" && v.uppercase() in setOf("QUOTED-PRINTABLE", "BASE64") -> koding = v.uppercase()
                n == "TYPE" || n == "" -> typer += v.uppercase().split(',')
            }
        }
        return Linje(hode[0].substringBeforeLast('.', ""), hode[0].substringAfterLast('.').uppercase(), typer, l.substring(kolon + 1), koding, tegnsett)
    }

    fun les(tekst: String): List<Person> {
        val ut = ArrayList<Person>()
        var kort: ArrayList<Linje>? = null
        val linjer = ArrayList<String>()
        for (l in tekst.removePrefix("\uFEFF").lineSequence().map { it.removeSuffix("\r") }) {
            val siste = linjer.lastOrNull()
            when {
                siste != null && (l.startsWith(" ") || l.startsWith("\t")) -> linjer[linjer.size - 1] = siste + l.drop(1)
                siste != null && siste.endsWith("=") && siste.substringBefore(':').contains("QUOTED-PRINTABLE", true) -> linjer[linjer.size - 1] = siste.dropLast(1) + l
                else -> linjer += l
            }
        }
        for (l in linjer) {
            val d = linje(l) ?: continue
            when {
                d.navn == "BEGIN" && d.ra.trim().equals("VCARD", true) -> kort = ArrayList()
                d.navn == "END" && kort != null -> {
                    person(kort).takeIf { !it.tom }?.let { ut += it }
                    kort = null
                }
                else -> kort?.add(d)
            }
        }
        return ut
    }

    fun les(fil: BufferedReader, hver: (Person) -> Unit) {
        val bunke = StringBuilder()
        for (l in fil.lineSequence()) {
            bunke.append(l).append('\n')
            if (l.trim().equals("END:VCARD", true)) {
                les(bunke.toString()).forEach(hver)
                bunke.clear()
            }
        }
    }

    private fun type(s: Sort, d: Linje): Int {
        val t = d.typer
        val jobb = "WORK" in t
        return when (s) {
            Sort.TELEFON -> when {
                "FAX" in t -> if (jobb) 4 else 5
                "PAGER" in t -> 6
                "CELL" in t || "MOBILE" in t -> if (jobb) 17 else 2
                jobb -> 3
                "HOME" in t -> 1
                "MAIN" in t -> 12
                else -> 7
            }
            Sort.EPOST -> if (jobb) 2 else if ("HOME" in t) 1 else if ("CELL" in t) 4 else 3
            else -> if (jobb) 2 else if ("HOME" in t) 1 else 3
        }
    }

    private fun person(l: List<Linje>): Person {
        fun en(n: String) = l.firstOrNull { it.navn == n }?.tekst()
        val etiketter = l.filter { it.navn == "X-ABLABEL" && it.gruppe.isNotEmpty() }.associate { it.gruppe to ren(it.tekst()).removeSurrounding("_\$!<", ">!\$_") }
        fun rad(s: Sort, d: Linje, verdi: String, a: Adresse? = null): Rad {
            val e = etiketter[d.gruppe]
            val kjent = s.typer.firstOrNull { it.second.equals(e, true) }?.first
            return if (e != null && kjent == null) Rad(verdi, 0, e, adresse = a) else Rad(verdi, kjent ?: type(s, d), adresse = a)
        }
        val n = del(en("N").orEmpty(), ';').map { it.trim() }
        val org = del(en("ORG").orEmpty(), ';').map { it.trim() }
        val fn = ren(en("FN").orEmpty())
        val harNavn = n.any { it.isNotEmpty() }
        val kallenavn = ren(en("NICKNAME").orEmpty())
        val somFirma = !harNavn && fn == org[0]
        val rader = HashMap<Sort, List<Rad>>()
        rader[Sort.TELEFON] = l.filter { it.navn == "TEL" }.map { d -> rad(Sort.TELEFON, d, ren(d.tekst()).removePrefix("tel:")) }
        rader[Sort.EPOST] = l.filter { it.navn == "EMAIL" }.map { d -> rad(Sort.EPOST, d, ren(d.tekst()).removePrefix("mailto:")) }
        rader[Sort.ADRESSE] = l.filter { it.navn == "ADR" }.map { d ->
            val a = del(d.tekst(), ';').map { it.trim() } + List(7) { "" }
            val adr = Adresse(listOf(a[0], a[1], a[2]).filter { it.isNotEmpty() }.joinToString("\n"), a[5], a[3], a[4], a[6])
            rad(Sort.ADRESSE, d, adr.tekst(), adr)
        }
        rader[Sort.NETTSIDE] = l.filter { it.navn == "URL" }.map { Rad(ren(it.tekst()), 1) }
        val eget = harNavn || fn.isEmpty() || somFirma || fn == kallenavn || rader.getValue(Sort.TELEFON).any { it.verdi == fn } || rader.getValue(Sort.EPOST).any { it.verdi == fn }
        return Person(
            fornavn = if (harNavn) n.getOrElse(1) { "" } else if (eget) "" else fn.substringBeforeLast(' '),
            etternavn = if (harNavn) n[0] else if (eget) "" else fn.substringAfterLast(' ', ""),
            mellomnavn = n.getOrElse(2) { "" },
            foran = n.getOrElse(3) { "" },
            etter = n.getOrElse(4) { "" },
            kallenavn = kallenavn,
            firma = org[0],
            avdeling = org.drop(1).filter { it.isNotEmpty() }.joinToString(", "),
            stilling = ren(en("TITLE").orEmpty()),
            rader = rader.mapValues { (_, r) -> r.filter { it.verdi.isNotBlank() }.distinctBy { it.verdi } },
            bursdag = en("BDAY")?.let { Bursdag.iso(it.trim()) }.orEmpty(),
            notat = l.filter { it.navn == "NOTE" }.joinToString("\n") { ren(it.tekst()) },
            annet = l.filter { it.navn == "X-ANDROID-CUSTOM" }.mapNotNull { d -> del(d.tekst(), ';').let { v -> if (v.size > 1 && v[0].startsWith("vnd.")) Annet(v[0], v.drop(1).map { x -> x.ifEmpty { null } }) else null } },
            favoritt = en("X-ANDROID-STARRED")?.trim() == "1",
            grupper = l.filter { it.navn == "CATEGORIES" }.flatMap { del(it.tekst(), ',') }.map { it.trim() }.filter { it.isNotEmpty() },
            bilde = l.firstOrNull { it.navn == "PHOTO" }?.bytes(),
        )
    }
}
