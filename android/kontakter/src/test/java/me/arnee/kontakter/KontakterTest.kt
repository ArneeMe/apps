package me.arnee.kontakter

import java.time.LocalDate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KontakterTest {
    private val full = Person(
        fornavn = "Kari", mellomnavn = "Åse", etternavn = "Nordmann; Berg", foran = "Dr.", etter = "jr.", kallenavn = "Kaja", firma = "Fisk, Is & Sånn", avdeling = "Kjøl", stilling = "Sjef",
        rader = mapOf(
            Sort.TELEFON to listOf(Rad("+47 412 34 567", 2), Rad("22 33 44 55", 3), Rad("900 00 000", 17), Rad("911", 0, "Hytta")),
            Sort.EPOST to listOf(Rad("kari@eksempel.no", 1), Rad("k@jobb.no", 2)),
            Sort.ADRESSE to listOf(Rad("Storgata 1\n0123 Oslo", 1, adresse = Adresse("Storgata 1", "0123", "Oslo"))),
            Sort.NETTSIDE to listOf(Rad("https://eksempel.no/a,b;c", 1)),
        ),
        bursdag = "1990-02-28", notat = "Linje 1\nLinje 2 \\ med strek, komma; og en veldig lang tekst med æøå som må brettes over flere linjer 🐧🐧🐧 uten å dele tegn i to",
        annet = listOf(Annet("vnd.android.cursor.item/contact_event", listOf("2015-06-20", "1", null))), favoritt = true, grupper = listOf("Venner", "Hytte, sommer"), nokkel = "x", bilde = ByteArray(500) { it.toByte() },
    )

    @Test
    fun heltFramOgTilbake() {
        val t = Vcard.skriv(full)
        assertTrue(t.split("\r\n").all { it.toByteArray().size <= 75 })
        val p = Vcard.les(t + Vcard.skriv(Person(fornavn = "Ola"))).also { assertEquals(2, it.size) }[0]
        assertArrayEquals(full.bilde, p.bilde)
        assertTrue(Vcard.les(Vcard.skriv(full.copy(grupper = listOf(ARKIV)))).single().arkivert)
        assertEquals(full.copy(bilde = null, nokkel = ""), p.copy(bilde = null))
    }

    @Test
    fun leserFilaIBiter() {
        val alle = (1..50).map { full.copy(etternavn = "Nr $it") }
        val ut = ArrayList<Person>()
        Vcard.les(alle.joinToString("") { Vcard.skriv(it) }.byteInputStream().bufferedReader()) { ut += it }
        assertEquals(alle.map { it.etternavn to it.telefoner }, ut.map { it.etternavn to it.telefoner })
    }

    @Test
    fun kjennerIgjenDeSomFinnes() {
        val finnes = listOf(Kort(1, "a", "Kari Berg", listOf("+47 41234567", "22334455"), listOf("K@b.no"))).groupBy { it.navn.lowercase() }
        fun p(navn: String, vararg n: String) = Person(fornavn = navn, rader = mapOf(Sort.TELEFON to n.map { Rad(it, 2) }))
        assertEquals(listOf(true, true, false, false), listOf(p("Kari Berg", "412 34 567"), p("kari berg"), p("Kari Berg", "99999999"), p("Kari", "41234567")).map { Duplikater.finnes(it, finnes) })
    }

    @Test
    fun utenNavn() {
        val firma = Vcard.les(Vcard.skriv(Person(firma = "Rørlegger Hansen AS", rader = mapOf(Sort.TELEFON to listOf(Rad("22334455", 3)))))).single()
        assertEquals("" to "Rørlegger Hansen AS", firma.fornavn to firma.navn)
        val nummer = Vcard.les(Vcard.skriv(Person(rader = mapOf(Sort.TELEFON to listOf(Rad("22334455", 7)))))).single()
        assertEquals("" to "22334455", nummer.fornavn to nummer.navn)
        assertTrue(Vcard.les("tull\nBEGIN:VCARD\nVERSION:3.0\nEND:VCARD").isEmpty())
    }

    @Test
    fun andresFiler() {
        val gammel = Vcard.les("BEGIN:VCARD\r\nVERSION:2.1\r\nN;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:B=C3=B8;=C3=85se;;;\r\nTEL;CELL;PREF:41234567\r\nNOTE;ENCODING=QUOTED-PRINTABLE;CHARSET=ISO-8859-1:hei =\r\np=E5 deg=0Aigjen\r\nEND:VCARD").single()
        assertEquals(listOf("Åse", "Bø", "hei på deg\nigjen"), listOf(gammel.fornavn, gammel.etternavn, gammel.notat))
        assertEquals(2, gammel.telefoner.single().type)
        val apple = Vcard.les("BEGIN:VCARD\nVERSION:3.0\nFN:Per Hansen\nitem1.TEL;type=pref:+4741234567\nitem1.X-ABLabel:Båten\nitem2.EMAIL;type=INTERNET:a@b.no\nitem2.X-ABLabel:_\$!<Other>!\$_\nBDAY;value=date:1604-05-17\nEND:VCARD").single()
        assertEquals("Per" to "Hansen", apple.fornavn to apple.etternavn)
        assertEquals("Båten", apple.telefoner.single().etikett)
        val ny = Vcard.les("BEGIN:VCARD\nVERSION:4.0\nFN:Li Bo\nTEL;VALUE=uri;TYPE=\"voice,work\":tel:+4722334455\nBDAY:--0517\nPHOTO:data:image/jpeg;base64,AQID\nEND:VCARD").single()
        assertEquals(listOf("+4722334455", 3, "--05-17"), listOf(ny.telefoner.single().verdi, ny.telefoner.single().type, ny.bursdag))
        assertArrayEquals(byteArrayOf(1, 2, 3), ny.bilde)
    }

    @Test
    fun bareEndredeFelter() {
        val a = Rad("1", 2, ider = listOf(10, 11))
        val b = Rad("2", 2, ider = listOf(12))
        val laast = Rad("3", 2, ider = listOf(13), laast = true)
        fun e(vararg nye: Rad) = endringer(listOf(a, b, laast), nye.toList()).let { Triple(it.oppdater.map { r -> r.ider }, it.slett, it.nye.map { r -> r.verdi }) }
        assertEquals(Triple(emptyList<List<Long>>(), emptyList<Long>(), emptyList<String>()), e(a, b, laast))
        assertEquals(Triple(listOf(listOf(10L, 11L)), listOf(12L), listOf("ny")), e(a.copy(verdi = "9"), laast, Rad("ny", 1), Rad(" ", 1)))
        assertEquals(Triple(listOf(listOf(12L)), listOf(10L, 11L), emptyList<String>()), e(a.copy(verdi = ""), b.copy(type = 1), laast))
        assertEquals(emptyList<Long>(), endringer(listOf(laast), emptyList()).slett)
    }

    @Test
    fun numre() {
        assertEquals(listOf("41234567", "41234567", "41234567", "+46701234567"), listOf("+47 412 34 567", "0047 41234567", "412-34-567", "0046 70 123 45 67").map { Nummer.kjerne(it) })
        assertEquals(listOf("+47 412 34 567", "22 33 44 55", "02800", "+46 70 123"), listOf("+4741234567", "22334455", "02800", "+46 70 123").map { Nummer.pent(it) })
    }

    @Test
    fun bursdager() {
        assertEquals(listOf("1990-05-17", "--05-17", "1990-05-17", "1990-05-17", null, null, "--02-29"), listOf("17.5.1990", "17.5.", "19900517", "1990-05-17T00:00:00Z", "32.1.1990", "i går", "29.2").map { Bursdag.iso(it) })
        assertEquals(listOf("17.5.1990", "17.5.", "tull"), listOf("1990-05-17", "--05-17", "tull").map { Bursdag.vis(it) })
        val d = LocalDate.of(2026, 12, 29)
        assertEquals(listOf("Fyller 37 om 139 dager", "Fyller 36 i dag", "Bursdag i morgen"), listOf("1990-05-17", "1990-12-29", "--12-30").map { Bursdag.omtale(it, d) })
        assertEquals("Fyller 27 om 61 dager", Bursdag.omtale("2000-02-29", d))
    }

    @Test
    fun adresser() {
        assertEquals(Adresse("Storgata 1\nOppgang B", "0123", "Oslo"), Adresse.les("Storgata 1\nOppgang B\n0123 Oslo"))
        assertEquals(Adresse("Storgata 1", "0123", "Oslo", "", "Norge"), Adresse.les("Storgata 1, 0123 Oslo, Norge"))
        assertEquals(Adresse("Bak fjøset"), Adresse.les("Bak fjøset"))
        assertEquals("Storgata 1\n0123 Oslo", Adresse.les("Storgata 1\n0123 Oslo").tekst())
    }

    @Test
    fun sokOgDuplikater() {
        fun k(id: Long, navn: String, vararg n: String, e: List<String> = emptyList()) = Kort(id, "n$id", navn, n.toList(), e, "Fiskebutikken")
        val l = listOf(k(1, "Kari Nordmann", "+47 41234567"), k(2, "Kari N", "412 34 567"), k(3, "Ola Hansen", "22334455"), k(4, "ola hansen", e = listOf("O@a.no")), k(5, "Ola", e = listOf("o@a.no")), k(6, "Per", "113"), k(7, "Pål", "113"))
        assertEquals(listOf(listOf(1L, 2L), listOf(3L, 4L, 5L)), Duplikater.finn(l, emptySet()).map { g -> g.map { it.id } })
        assertEquals(1, Duplikater.finn(l + Kort(8, "n8", "Kari Arkiv", listOf("41234567"), emptyList(), arkivert = true), setOf(Duplikater.merke(l.take(2)))).size)
        assertEquals(listOf(1L, 2L), l.filter { it.treff("4123") }.map { it.id })
        assertEquals(listOf(1L), l.filter { it.treff("nord kari") }.map { it.id })
        assertEquals(listOf(4L, 5L), l.filter { it.treff("o@a") }.map { it.id })
        assertEquals(7, l.count { it.treff("fiske") })
        assertNull(l.firstOrNull { it.treff("finnes ikke") })
    }
}
