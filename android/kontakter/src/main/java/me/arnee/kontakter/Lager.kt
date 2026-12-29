package me.arnee.kontakter

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentProviderOperation.newAssertQuery
import android.content.ContentProviderOperation.newDelete
import android.content.ContentProviderOperation.newInsert
import android.content.ContentProviderOperation.newUpdate
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.AggregationExceptions
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import java.io.ByteArrayOutputStream

data class Konto(val navn: String?, val type: String?) {
    fun vis() = navn ?: "På telefonen"
}

class Lager(private val k: Context) {
    private val cr: ContentResolver = k.contentResolver
    private val prefs = k.getSharedPreferences("kontakter", Context.MODE_PRIVATE)

    companion object {
        val TILGANG = arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
        private const val PER_BUNKE = 20

        fun har(k: Context) = TILGANG.all { k.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

        fun kvadrat(k: Context, uri: Uri): ByteArray {
            val b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(k.contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                d.setTargetSampleSize(maxOf(1, minOf(info.size.width, info.size.height) / 720))
            }
            val side = minOf(b.width, b.height)
            val x = (b.width - side) / 2
            val y = (b.height - side) / 3
            val ut = Bitmap.createBitmap(minOf(720, side), minOf(720, side), Bitmap.Config.ARGB_8888)
            Canvas(ut).run {
                drawColor(-1)
                drawBitmap(b, Rect(x, y, x + side, y + side), Rect(0, 0, ut.width, ut.height), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            return ByteArrayOutputStream().also { ut.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
        }
    }

    var ikkeLike: Set<String>
        get() = prefs.getStringSet("ikkeLike", emptySet())!!.toSet()
        set(v) = prefs.edit().putStringSet("ikkeLike", v).apply()
    var eksportert: Long
        get() = prefs.getLong("eksportert", 0)
        set(v) = prefs.edit().putLong("eksportert", v).apply()

    private val lesetyper by lazy {
        ContentResolver.getSyncAdapterTypes().filter { it.authority == ContactsContract.AUTHORITY && !it.supportsUploading() }.map { it.accountType }.toSet()
    }

    private fun Cursor.tekst(n: String) = getString(getColumnIndexOrThrow(n))
    private fun Cursor.tall(n: String) = getLong(getColumnIndexOrThrow(n))

    fun kort(): List<Kort> {
        val numre = HashMap<Long, ArrayList<String>>()
        val eposter = HashMap<Long, ArrayList<String>>()
        val ekstra = HashMap<Long, StringBuilder>()
        val mimer = listOf(Sort.TELEFON.mime, Sort.EPOST.mime, Organization.CONTENT_ITEM_TYPE, Nickname.CONTENT_ITEM_TYPE, Note.CONTENT_ITEM_TYPE)
        cr.query(Data.CONTENT_URI, arrayOf(Data.CONTACT_ID, Data.MIMETYPE, Data.DATA1), "${Data.MIMETYPE} IN (${mimer.joinToString { "?" }})", mimer.toTypedArray(), null)?.use { c ->
            while (c.moveToNext()) {
                val verdi = c.getString(2)?.takeIf { it.isNotBlank() } ?: continue
                when (c.getString(1)) {
                    Sort.TELEFON.mime -> numre.getOrPut(c.getLong(0)) { ArrayList() }.add(verdi)
                    Sort.EPOST.mime -> eposter.getOrPut(c.getLong(0)) { ArrayList() }.add(verdi)
                    else -> ekstra.getOrPut(c.getLong(0)) { StringBuilder() }.append(verdi).append(' ')
                }
            }
        }
        val arkiv = arkiverte()
        val ut = ArrayList<Kort>()
        cr.query(Contacts.CONTENT_URI, arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.STARRED, Contacts.PHOTO_THUMBNAIL_URI), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val n = numre[id].orEmpty().distinctBy { Nummer.kjerne(it) }
                val e = eposter[id].orEmpty().distinct()
                val navn = c.getString(2)?.takeIf { it.isNotBlank() } ?: n.firstOrNull() ?: e.firstOrNull() ?: "Uten navn"
                ut += Kort(id, c.getString(1).orEmpty(), navn, n, e, ekstra[id]?.toString().orEmpty(), c.getInt(3) == 1, c.getString(4), id in arkiv)
            }
        }
        val nokler = ut.associate { it.id to norsk.getCollationKey(it.navn) }
        return ut.sortedWith(compareBy { nokler.getValue(it.id) })
    }

    private fun arkivgrupper(): Set<Long> = cr.query(ContactsContract.Groups.CONTENT_URI, arrayOf("_id"), "${ContactsContract.Groups.TITLE}=? AND ${ContactsContract.Groups.DELETED}=0", arrayOf(ARKIV), null)?.use { c ->
        generateSequence { if (c.moveToNext()) c.getLong(0) else null }.toSet()
    }.orEmpty()

    private fun iArkiv(grupper: Set<Long>) = "${Data.MIMETYPE}='${GroupMembership.CONTENT_ITEM_TYPE}' AND ${GroupMembership.GROUP_ROW_ID} IN (${grupper.joinToString(",")})"

    private fun arkiverte(): Set<Long> {
        val g = arkivgrupper().ifEmpty { return emptySet() }
        return cr.query(Data.CONTENT_URI, arrayOf(Data.CONTACT_ID), iArkiv(g), null, null)?.use { c -> generateSequence { if (c.moveToNext()) c.getLong(0) else null }.toSet() }.orEmpty()
    }

    private fun gruppe(navn: String, konto: Konto): Long {
        val (hvor, verdier) = if (konto.type == null) "${ContactsContract.Groups.ACCOUNT_TYPE} IS NULL" to arrayOf(navn) else "${ContactsContract.Groups.ACCOUNT_TYPE}=? AND ${ContactsContract.Groups.ACCOUNT_NAME}=?" to arrayOf(navn, konto.type, konto.navn.orEmpty())
        cr.query(ContactsContract.Groups.CONTENT_URI, arrayOf("_id"), "${ContactsContract.Groups.TITLE}=? AND ${ContactsContract.Groups.DELETED}=0 AND $hvor", verdier, "_id")?.use { if (it.moveToFirst()) return it.getLong(0) }
        val u = cr.insert(ContactsContract.Groups.CONTENT_URI, android.content.ContentValues().apply {
            put(ContactsContract.Groups.TITLE, navn)
            put(ContactsContract.Groups.ACCOUNT_NAME, konto.navn)
            put(ContactsContract.Groups.ACCOUNT_TYPE, konto.type)
            put(ContactsContract.Groups.GROUP_VISIBLE, 1)
        })
        return ContentUris.parseId(checkNotNull(u))
    }

    fun arkiver(kontakter: List<Long>, inn: Boolean) {
        val g = arkivgrupper()
        val op = ArrayList<ContentProviderOperation>()
        val ferdige = if (inn) arkiverte() else emptySet()
        for (id in kontakter) {
            if (!inn) {
                if (g.isEmpty()) return
                cr.query(Data.CONTENT_URI, arrayOf(Data._ID), "${Data.CONTACT_ID}=$id AND ${iArkiv(g)}", null, null)?.use { c -> while (c.moveToNext()) op += newDelete(rad(c.getLong(0))).build() }
                continue
            }
            if (id in ferdige) continue
            val alle = raw(id)
            val mal = alle.firstOrNull { !it.laast }
            if (mal != null) op += newInsert(Data.CONTENT_URI).withValue(Data.RAW_CONTACT_ID, mal.id).withValue(Data.MIMETYPE, GroupMembership.CONTENT_ITEM_TYPE).withValue(GroupMembership.GROUP_ROW_ID, gruppe(ARKIV, mal.konto)).build()
            else {
                var p: Person? = null
                les(id) { p = it }
                val ny = lagre(listOf(Person(fornavn = p?.fornavn.orEmpty(), etternavn = p?.etternavn.orEmpty().ifEmpty { p?.takeIf { it.fornavn.isBlank() }?.navn.orEmpty() }, grupper = listOf(ARKIV))), konto).first()
                koble(listOf(ContentUris.parseId(ny)) + alle.map { it.id }, true)
            }
        }
        op.chunked(400).forEach { cr.applyBatch(ContactsContract.AUTHORITY, ArrayList(it)) }
    }

    private val kolonner = arrayOf(Data._ID, Data.CONTACT_ID, Data.RAW_CONTACT_ID, Data.MIMETYPE, RawContacts.ACCOUNT_TYPE, Data.DISPLAY_NAME_PRIMARY, Data.STARRED, Data.LOOKUP_KEY) + (1..14).map { "data$it" }

    private class Bygg {
        var p = Person()
        val navn = ArrayList<Pair<Long, Person>>()
        val rader = HashMap<Sort, ArrayList<Rad>>()
        var navnRaw = 0L
        fun ferdig(): Person {
            val n = (navn.firstOrNull { it.first == navnRaw } ?: navn.firstOrNull())?.second ?: Person()
            return p.copy(fornavn = n.fornavn, mellomnavn = n.mellomnavn, etternavn = n.etternavn, foran = n.foran, etter = n.etter, rader = rader.mapValues { samle(it.key, it.value) }, annet = p.annet.distinct(), grupper = p.grupper.distinct())
        }

        private fun samle(s: Sort, l: List<Rad>) = l.groupBy { if (s == Sort.TELEFON) Nummer.kjerne(it.verdi).ifEmpty { it.verdi } else it.verdi.trim().lowercase() }.values.map { g ->
            val forst = g.firstOrNull { !it.laast } ?: g[0]
            forst.copy(ider = g.filter { !it.laast }.flatMap { it.ider }, laast = g.all { it.laast })
        }
    }

    fun les(kontakt: Long? = null, hver: (Person) -> Unit) {
        val grupper = HashMap<Long, String>()
        cr.query(ContactsContract.Groups.CONTENT_URI, arrayOf("_id", "title"), "${ContactsContract.Groups.SYSTEM_ID} IS NULL AND ${ContactsContract.Groups.AUTO_ADD}=0", null, null)?.use { c -> while (c.moveToNext()) c.getString(1)?.let { grupper[c.getLong(0)] = it } }
        val navnRaw = HashMap<Long, Long>()
        cr.query(Contacts.CONTENT_URI, arrayOf(Contacts._ID, Contacts.NAME_RAW_CONTACT_ID), kontakt?.let { "${Contacts._ID}=$it" }, null, null)?.use { c -> while (c.moveToNext()) navnRaw[c.getLong(0)] = c.getLong(1) }
        cr.query(Data.CONTENT_URI, kolonner, kontakt?.let { "${Data.CONTACT_ID}=$it" }, null, "${Data.CONTACT_ID}, ${Data.IS_SUPER_PRIMARY} DESC, ${Data._ID}")?.use { c ->
            var b: Bygg? = null
            while (c.moveToNext()) {
                val id = c.tall(Data.CONTACT_ID)
                if (b == null || b.p.id != id) {
                    b?.let { hver(it.ferdig()) }
                    b = Bygg()
                    b.navnRaw = navnRaw[id] ?: 0
                    b.p = Person(id = id, nokkel = c.tekst(Data.LOOKUP_KEY).orEmpty(), visning = c.tekst(Data.DISPLAY_NAME_PRIMARY).orEmpty(), favoritt = c.tall(Data.STARRED) == 1L)
                }
                rad(b, c, grupper)
            }
            b?.let { hver(it.ferdig()) }
        }
    }

    private fun rad(b: Bygg, c: Cursor, grupper: Map<Long, String>) {
        val mime = c.tekst(Data.MIMETYPE) ?: return
        fun d(n: Int) = c.tekst("data$n").orEmpty()
        val laast = c.tekst(RawContacts.ACCOUNT_TYPE) in lesetyper
        val sort = Sort.entries.firstOrNull { it.mime == mime }
        if (sort != null) {
            val a = if (sort == Sort.ADRESSE) Adresse(listOf(d(5), d(4), d(6)).filter { it.isNotBlank() }.joinToString("\n"), d(9), d(7), d(8), d(10)) else null
            val delt = a?.takeIf { it.postnummer.isNotBlank() || it.sted.isNotBlank() }
            val verdi = delt?.tekst() ?: d(1)
            if (verdi.isNotBlank()) b.rader.getOrPut(sort) { ArrayList() } += Rad(verdi, d(2).toIntOrNull() ?: 0, d(3).ifBlank { null }, listOf(c.tall(Data._ID)), laast, delt)
            return
        }
        when (mime) {
            StructuredName.CONTENT_ITEM_TYPE -> b.navn += c.tall(Data.RAW_CONTACT_ID) to Person(fornavn = d(2), etternavn = d(3), foran = d(4), mellomnavn = d(5), etter = d(6))
            Nickname.CONTENT_ITEM_TYPE -> if (b.p.kallenavn.isBlank()) b.p = b.p.copy(kallenavn = d(1))
            Organization.CONTENT_ITEM_TYPE -> if (b.p.firma.isBlank() && b.p.stilling.isBlank()) b.p = b.p.copy(firma = d(1), stilling = d(4), avdeling = d(5))
            Note.CONTENT_ITEM_TYPE -> if (d(1).isNotBlank() && d(1) !in b.p.notat.split("\n\n")) b.p = b.p.copy(notat = listOf(b.p.notat, d(1)).filter { it.isNotBlank() }.joinToString("\n\n"))
            GroupMembership.CONTENT_ITEM_TYPE -> grupper[d(1).toLongOrNull()]?.let { b.p = b.p.copy(grupper = b.p.grupper + it) }
            Photo.CONTENT_ITEM_TYPE -> Unit
            Event.CONTENT_ITEM_TYPE -> if (d(2).toIntOrNull() == Event.TYPE_BIRTHDAY && b.p.bursdag.isBlank()) b.p = b.p.copy(bursdag = d(1)) else annet(b, c, mime)
            else -> if (mime.startsWith("vnd.android.cursor.item/") && !laast) annet(b, c, mime)
        }
    }

    private fun annet(b: Bygg, c: Cursor, mime: String) {
        val v = (1..14).map { c.tekst("data$it")?.ifEmpty { null } }
        if (v.any { it != null }) b.p = b.p.copy(annet = b.p.annet + Annet(mime, v.dropLastWhile { it == null }))
    }

    fun en(uri: Uri): Person? {
        val id = finn(uri) ?: return null
        var ut: Person? = null
        les(id) { ut = it }
        return ut
    }

    private fun finn(uri: Uri): Long? {
        val u = if (cr.getType(uri) == RawContacts.CONTENT_ITEM_TYPE) RawContacts.getContactLookupUri(cr, uri) ?: return null else uri
        return cr.query(u, arrayOf(Contacts._ID), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else null }
    }

    fun uri(id: Long, nokkel: String): Uri = Contacts.getLookupUri(id, nokkel)

    fun bilde(id: Long, stort: Boolean): ByteArray? = runCatching {
        Contacts.openContactPhotoInputStream(cr, ContentUris.withAppendedId(Contacts.CONTENT_URI, id), stort)?.use { it.readBytes() }
    }.getOrNull()

    class Raw(val id: Long, val konto: Konto, val laast: Boolean)

    fun raw(kontakt: Long): List<Raw> = cr.query(RawContacts.CONTENT_URI, arrayOf(RawContacts._ID, RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE), "${RawContacts.CONTACT_ID}=$kontakt AND ${RawContacts.DELETED}=0", null, RawContacts._ID)?.use { c ->
        generateSequence { if (c.moveToNext()) Raw(c.getLong(0), Konto(c.getString(1), c.getString(2)), c.getString(2) in lesetyper) else null }.toList()
    }.orEmpty()

    fun kontoer(): List<Pair<Konto, Int>> {
        val ut = LinkedHashMap<Konto, Int>()
        cr.query(RawContacts.CONTENT_URI, arrayOf(RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE), "${RawContacts.DELETED}=0", null, null)?.use { c ->
            while (c.moveToNext()) if (c.getString(1) !in lesetyper) Konto(c.getString(0), c.getString(1)).let { ut[it] = (ut[it] ?: 0) + 1 }
        }
        return ut.toList().sortedByDescending { it.second }
    }

    var konto: Konto
        get() {
            val finnes = kontoer().map { it.first }
            val valgt = prefs.getString("konto", null)?.split("\n")?.let { Konto(it[0].ifEmpty { null }, it[1].ifEmpty { null }) }
            return valgt?.takeIf { it in finnes || it.type == null } ?: finnes.firstOrNull() ?: Konto(null, null)
        }
        set(v) = prefs.edit().putString("konto", "${v.navn.orEmpty()}\n${v.type.orEmpty()}").apply()

    private fun ContentProviderOperation.Builder.felt(s: Sort, r: Rad): ContentProviderOperation.Builder {
        withValue(Data.DATA2, r.type).withValue(Data.DATA3, if (r.type == 0) r.etikett else null)
        if (s != Sort.ADRESSE) return withValue(Data.DATA1, r.verdi.trim())
        val a = r.adresse?.takeIf { it.tekst() == r.verdi } ?: Adresse.les(r.verdi)
        return withValue(StructuredPostal.FORMATTED_ADDRESS, a.tekst()).withValue(StructuredPostal.STREET, a.gate).withValue(StructuredPostal.POBOX, null).withValue(StructuredPostal.NEIGHBORHOOD, null)
            .withValue(StructuredPostal.CITY, a.sted).withValue(StructuredPostal.REGION, a.fylke).withValue(StructuredPostal.POSTCODE, a.postnummer).withValue(StructuredPostal.COUNTRY, a.land)
    }

    private fun ContentProviderOperation.Builder.navn(p: Person) = withValue(StructuredName.GIVEN_NAME, p.fornavn.trim().ifEmpty { null }).withValue(StructuredName.MIDDLE_NAME, p.mellomnavn.trim().ifEmpty { null })
        .withValue(StructuredName.FAMILY_NAME, p.etternavn.trim().ifEmpty { null }).withValue(StructuredName.PREFIX, p.foran.trim().ifEmpty { null }).withValue(StructuredName.SUFFIX, p.etter.trim().ifEmpty { null })

    private fun radId(raw: Long, mime: String, ekstra: String = ""): Long? = cr.query(Data.CONTENT_URI, arrayOf(Data._ID), "${Data.RAW_CONTACT_ID}=$raw AND ${Data.MIMETYPE}='$mime'$ekstra", null, Data._ID)?.use { if (it.moveToFirst()) it.getLong(0) else null }

    private fun rad(id: Long) = ContentUris.withAppendedId(Data.CONTENT_URI, id)

    fun endre(gammel: Person, ny: Person, bilde: ByteArray?, fjernBilde: Boolean): Uri? {
        val alle = raw(gammel.id)
        val mine = alle.filter { !it.laast }
        val navnRaw = cr.query(ContentUris.withAppendedId(Contacts.CONTENT_URI, gammel.id), arrayOf(Contacts.NAME_RAW_CONTACT_ID), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else null }
        val mal = (mine.firstOrNull { it.id == navnRaw } ?: mine.firstOrNull())?.id ?: return koblet(gammel, ny, bilde, alle)
        val op = ArrayList<ContentProviderOperation>()
        fun nyRad(mime: String) = newInsert(Data.CONTENT_URI).withValue(Data.RAW_CONTACT_ID, mal).withValue(Data.MIMETYPE, mime)
        fun navnet(p: Person) = listOf(p.fornavn, p.mellomnavn, p.etternavn, p.foran, p.etter).map { it.trim() }
        if (navnet(gammel) != navnet(ny)) {
            val id = radId(mal, StructuredName.CONTENT_ITEM_TYPE)
            op += (if (id != null) newUpdate(rad(id)) else nyRad(StructuredName.CONTENT_ITEM_TYPE)).navn(ny).build()
        }
        for (s in Sort.entries) {
            val e = endringer(gammel.rader(s), ny.rader(s))
            for (r in e.oppdater) for (id in r.ider) op += newUpdate(rad(id)).felt(s, r).build()
            for (id in e.slett) op += newDelete(rad(id)).build()
            for (r in e.nye) op += nyRad(s.mime).felt(s, r).build()
        }
        fun enkel(mime: String, for0: List<String>, na: List<String>, felt: List<String>, ekstra: String = "", fast: Pair<String, Any>? = null) {
            if (for0.map { it.trim() } == na.map { it.trim() }) return
            val rader = mine.sortedBy { it.id != mal }.mapNotNull { radId(it.id, mime, ekstra) }
            if (na.all { it.isBlank() }) {
                rader.forEach { op += newDelete(rad(it)).build() }
                return
            }
            val b = rader.firstOrNull()?.let { newUpdate(rad(it)) } ?: nyRad(mime)
            felt.forEachIndexed { i, f -> b.withValue(f, na[i].trim().ifEmpty { null }) }
            fast?.let { b.withValue(it.first, it.second) }
            op += b.build()
            if (mime == Note.CONTENT_ITEM_TYPE) rader.drop(1).forEach { op += newDelete(rad(it)).build() }
        }
        enkel(Nickname.CONTENT_ITEM_TYPE, listOf(gammel.kallenavn), listOf(ny.kallenavn), listOf(Data.DATA1))
        enkel(Organization.CONTENT_ITEM_TYPE, listOf(gammel.firma, gammel.stilling), listOf(ny.firma, ny.stilling), listOf(Organization.COMPANY, Organization.TITLE))
        enkel(Note.CONTENT_ITEM_TYPE, listOf(gammel.notat), listOf(ny.notat), listOf(Data.DATA1))
        enkel(Event.CONTENT_ITEM_TYPE, listOf(gammel.bursdag), listOf(ny.bursdag), listOf(Event.START_DATE), " AND ${Event.TYPE}=${Event.TYPE_BIRTHDAY}", Event.TYPE to Event.TYPE_BIRTHDAY)
        if (fjernBilde || bilde != null) mine.forEach { r -> op += newDelete(Data.CONTENT_URI).withSelection("${Data.RAW_CONTACT_ID}=${r.id} AND ${Data.MIMETYPE}='${Photo.CONTENT_ITEM_TYPE}'", null).build() }
        if (op.isNotEmpty()) {
            val v = newAssertQuery(RawContacts.CONTENT_URI).withSelection("${RawContacts._ID}=$mal AND ${RawContacts.DELETED}=0", null).withExpectedCount(1).build()
            cr.applyBatch(ContactsContract.AUTHORITY, ArrayList(listOf(v) + op))
        }
        bilde?.let { settBilde(mal, it) }
        return RawContacts.getContactLookupUri(cr, ContentUris.withAppendedId(RawContacts.CONTENT_URI, mal))
    }

    private fun koblet(gammel: Person, ny: Person, bilde: ByteArray?, alle: List<Raw>): Uri? {
        val nye = ny.copy(rader = ny.rader.mapValues { (_, l) -> l.filter { !it.laast } })
        val u = lagre(listOf(nye), konto).firstOrNull() ?: return null
        bilde?.let { settBilde(ContentUris.parseId(u), it) }
        koble(listOf(ContentUris.parseId(u)) + alle.map { it.id }, true)
        return RawContacts.getContactLookupUri(cr, u) ?: uri(gammel.id, gammel.nokkel)
    }

    fun ny(p: Person, bilde: ByteArray?): Uri? {
        val u = lagre(listOf(p), konto).firstOrNull() ?: return null
        bilde?.let { settBilde(ContentUris.parseId(u), it) }
        return RawContacts.getContactLookupUri(cr, u)
    }

    fun lagre(alle: List<Person>, til: Konto, framdrift: (Int) -> Unit = {}): List<Uri> {
        val ut = ArrayList<Uri>()
        var ferdig = 0
        val grupper = HashMap<String, Long>()
        for (bunke in alle.chunked(PER_BUNKE)) {
            val op = ArrayList<ContentProviderOperation>()
            val starter = ArrayList<Int>()
            for (p in bunke) {
                val i = op.size
                starter += i
                op += newInsert(RawContacts.CONTENT_URI).withValue(RawContacts.ACCOUNT_NAME, til.navn).withValue(RawContacts.ACCOUNT_TYPE, til.type).withValue(RawContacts.STARRED, if (p.favoritt) 1 else 0).withYieldAllowed(true).build()
                fun rad(mime: String) = newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID, i).withValue(Data.MIMETYPE, mime)
                if (listOf(p.fornavn, p.mellomnavn, p.etternavn, p.foran, p.etter).any { it.isNotBlank() }) op += rad(StructuredName.CONTENT_ITEM_TYPE).navn(p).build()
                for (s in Sort.entries) for (r in p.rader(s)) if (r.verdi.isNotBlank()) op += rad(s.mime).felt(s, r).build()
                if (p.kallenavn.isNotBlank()) op += rad(Nickname.CONTENT_ITEM_TYPE).withValue(Data.DATA1, p.kallenavn).build()
                if (p.firma.isNotBlank() || p.stilling.isNotBlank() || p.avdeling.isNotBlank()) op += rad(Organization.CONTENT_ITEM_TYPE).withValue(Organization.COMPANY, p.firma.ifBlank { null }).withValue(Organization.TITLE, p.stilling.ifBlank { null }).withValue(Organization.DEPARTMENT, p.avdeling.ifBlank { null }).build()
                if (p.notat.isNotBlank()) op += rad(Note.CONTENT_ITEM_TYPE).withValue(Data.DATA1, p.notat).build()
                if (p.bursdag.isNotBlank()) op += rad(Event.CONTENT_ITEM_TYPE).withValue(Event.START_DATE, p.bursdag).withValue(Event.TYPE, Event.TYPE_BIRTHDAY).build()
                for (g in p.grupper) op += rad(GroupMembership.CONTENT_ITEM_TYPE).withValue(GroupMembership.GROUP_ROW_ID, grupper.getOrPut(g) { gruppe(g, til) }).build()
                for (a in p.annet) op += rad(a.mime).apply { a.verdier.take(14).forEachIndexed { n, v -> withValue("data${n + 1}", v) } }.build()
            }
            val svar = cr.applyBatch(ContactsContract.AUTHORITY, op)
            bunke.forEachIndexed { n, p ->
                val u = svar[starter[n]].uri ?: return@forEachIndexed
                ut += u
                p.bilde?.let { b -> runCatching { settBilde(ContentUris.parseId(u), b) } }
            }
            ferdig += bunke.size
            framdrift(ferdig)
        }
        return ut
    }

    private fun settBilde(raw: Long, b: ByteArray) {
        val u = Uri.withAppendedPath(ContentUris.withAppendedId(RawContacts.CONTENT_URI, raw), RawContacts.DisplayPhoto.CONTENT_DIRECTORY)
        cr.openAssetFileDescriptor(u, "rw")?.use { f -> f.createOutputStream().use { it.write(b) } }
    }

    fun favoritt(p: Person, pa: Boolean) = cr.update(ContentUris.withAppendedId(Contacts.CONTENT_URI, p.id), android.content.ContentValues().apply { put(Contacts.STARRED, if (pa) 1 else 0) }, null, null)

    fun slett(p: Person) = cr.delete(uri(p.id, p.nokkel), null, null)

    fun koble(raw: List<Long>, sammen: Boolean) {
        val op = ArrayList<ContentProviderOperation>()
        for (i in raw.indices) for (j in i + 1 until raw.size) op += newUpdate(AggregationExceptions.CONTENT_URI)
            .withValue(AggregationExceptions.TYPE, if (sammen) AggregationExceptions.TYPE_KEEP_TOGETHER else AggregationExceptions.TYPE_KEEP_SEPARATE)
            .withValue(AggregationExceptions.RAW_CONTACT_ID1, raw[i]).withValue(AggregationExceptions.RAW_CONTACT_ID2, raw[j]).build()
        if (op.isNotEmpty()) cr.applyBatch(ContactsContract.AUTHORITY, op)
    }

    fun endretSiden(tid: Long) = cr.query(Contacts.CONTENT_URI, arrayOf(Contacts._ID), "${Contacts.CONTACT_LAST_UPDATED_TIMESTAMP}>$tid", null, null)?.use { it.count } ?: 0
}
