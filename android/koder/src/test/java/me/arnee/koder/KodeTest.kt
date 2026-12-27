package me.arnee.koder

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KodeTest {
    private val hemmelig = "JBSWY3DPEHPK3PXP"

    @Test
    fun rfc6238() {
        val fro = mapOf("SHA1" to 20, "SHA256" to 32, "SHA512" to 64).mapValues { (_, n) -> ByteArray(n) { ('0' + (it + 1) % 10).code.toByte() } }
        val fasit = mapOf(
            59L to listOf("94287082", "46119246", "90693936"),
            1111111109L to listOf("07081804", "68084774", "25091201"),
            1111111111L to listOf("14050471", "67062674", "99943326"),
            1234567890L to listOf("89005924", "91819424", "93441116"),
            2000000000L to listOf("69279037", "90698825", "38618901"),
            20000000000L to listOf("65353130", "77737706", "47863826"),
        )
        fasit.forEach { (tid, svar) ->
            assertEquals(svar, Kode.ALGORITMER.map { Kode("T", "", fro.getValue(it), it, 8).kode(tid) })
        }
    }

    @Test
    fun nedtelling() {
        val k = Kode("T", "", byteArrayOf(1))
        assertEquals(30, k.igjen(60))
        assertEquals(1, k.igjen(89))
    }

    @Test
    fun base32() {
        assertArrayEquals("foobar".toByteArray(), Base32.les("mzxw 6ytb-oi======"))
        assertEquals("MZXW6YTBOI", Base32.skriv("foobar".toByteArray()))
        (1..70).forEach { n -> ByteArray(n) { (it * 37 + n).toByte() }.let { assertArrayEquals(it, Base32.les(Base32.skriv(it))) } }
        assertNull(Base32.les("0189"))
        assertNull(Base32.les(""))
    }

    @Test
    fun lesLenke() {
        val k = Lenke.les("otpauth://totp/GitHub%20AS:arne%2Btest%40eksempel.no?secret=$hemmelig&issuer=GitHub%20AS&algorithm=SHA256&digits=8&period=60").koder.single()
        assertEquals(listOf("GitHub AS", "arne+test@eksempel.no", "SHA256", 8, 60), listOf(k.tjeneste, k.konto, k.algoritme, k.siffer, k.periode))
        val enkel = Lenke.les("otpauth://totp/Bank:meg?secret=$hemmelig").koder.single()
        assertEquals(listOf("Bank", "meg", "SHA1", 6, 30), listOf(enkel.tjeneste, enkel.konto, enkel.algoritme, enkel.siffer, enkel.periode))
    }

    @Test
    fun avviserUgyldig() {
        listOf(
            "otpauth://hotp/A?secret=$hemmelig&counter=1", "otpauth://totp/A", "otpauth://totp/A?secret=1", "otpauth://totp/A?secret=$hemmelig&digits=40",
            "otpauth://totp/A?secret=$hemmelig&period=0", "otpauth://totp/A?secret=$hemmelig&algorithm=MD5", "otpauth-migration://offline?data=%%%", "otpauth-migration://offline?data=CgU", "https://eksempel.no",
        ).forEach { l -> Lenke.les(l).let { assertEquals(l, 0 to 1, it.koder.size to it.hoppetOver) } }
    }

    @Test
    fun googleFlytting() {
        fun felt(nr: Int, d: ByteArray) = byteArrayOf((nr shl 3 or 2).toByte(), d.size.toByte()) + d
        fun tall(nr: Int, v: Int) = byteArrayOf((nr shl 3).toByte(), v.toByte())
        val totp = felt(1, "nokkel".toByteArray()) + felt(2, "Google:meg@eksempel.no".toByteArray()) + felt(3, "Google".toByteArray()) + tall(4, 1) + tall(5, 1) + tall(6, 2)
        val hotp = felt(1, "x".toByteArray()) + felt(2, "Y".toByteArray()) + tall(4, 1) + tall(5, 1) + tall(6, 1) + tall(7, 3)
        val data = java.net.URLEncoder.encode(java.util.Base64.getEncoder().encodeToString(felt(1, totp) + felt(1, hotp) + tall(2, 1)), "UTF-8")
        val inn = Lenke.les("otpauth-migration://offline?data=$data")
        assertEquals(1, inn.hoppetOver)
        val k = inn.koder.single()
        assertEquals("Google" to "meg@eksempel.no", k.tjeneste to k.konto)
        assertArrayEquals("nokkel".toByteArray(), k.nokkel)
    }

    @Test
    fun lesFil() {
        val json = """{"version":1,"entries":[{"id":"1","content":{"uri":"otpauth:\/\/totp\/A?secret=$hemmelig&issuer=A","entry_type":"Totp"},"note":null},{"content":{"uri":"steam://$hemmelig","entry_type":"Steam"}}]}"""
        Lenke.fil(json).let { assertEquals(1 to 1, it.koder.size to it.hoppetOver) }
        Lenke.fil("otpauth://totp/A?secret=$hemmelig\r\n\r\notpauth://totp/B?secret=$hemmelig\n").let { assertEquals(listOf("A", "B"), it.koder.map { k -> k.tjeneste }) }
    }

    @Test
    fun likeKoderLeggesIkkeTilToGanger() {
        val a = Kode("A", "x", byteArrayOf(1))
        assertEquals(2, Kode.slaSammen(listOf(a), listOf(Kode("a", "X", byteArrayOf(1)), Kode("A", "x", byteArrayOf(2)))).size)
    }

    @Test
    fun kopiFramOgTilbake() {
        val koder = listOf(Kode("Blåbær", "meg", byteArrayOf(1, 2, 3), "SHA512", 8, 60), Kode("B", "", byteArrayOf(-1)))
        val fil = Kopi.lukk(koder, Kopi.nyNokkel("et langt passord"))
        assertTrue(Kopi.er(fil))
        assertFalse(fil.contains("Blåbær"))
        val lest = Kopi.apne(fil, "et langt passord")!!
        assertEquals(koder.map { it.json().toString() }, lest.map { it.json().toString() })
        assertNull(Kopi.apne(fil, "feil passord"))
        assertNull(Kopi.apne(fil.dropLast(20), "et langt passord"))
        assertFalse(Kopi.er("""{"entries":[]}"""))
    }
}
