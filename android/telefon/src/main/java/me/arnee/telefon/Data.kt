package me.arnee.telefon

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import java.util.concurrent.ConcurrentHashMap

class Anrop(val nummer: String, val navn: String?, val type: Int, val tid: Long, val varighet: Long, val id: Long = 0)

class Kontakt(val navn: String, val nummer: String, val etikett: String, val arkivert: Boolean = false)

object Data {
    private val navn = ConcurrentHashMap<String, String>()

    fun har(k: Context, tillatelse: String) = k.checkSelfPermission(tillatelse) == PackageManager.PERMISSION_GRANTED

    fun standard(k: Context) = k.getSystemService(TelecomManager::class.java).defaultDialerPackage == k.packageName

    fun navn(k: Context, nummer: String): String? {
        if (nummer.isEmpty() || !har(k, Manifest.permission.READ_CONTACTS)) return null
        navn[nummer]?.let { return it.ifEmpty { null } }
        val funnet = runCatching {
            k.contentResolver.query(
                Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(nummer)),
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null,
            )?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
        navn[nummer] = funnet.orEmpty()
        return funnet
    }

    fun glemNavn() = navn.clear()

    fun slettLogg(k: Context, a: Anrop, alle: Boolean) = runCatching {
        if (alle) k.contentResolver.delete(CallLog.Calls.CONTENT_URI, "${CallLog.Calls.NUMBER}=?", arrayOf(a.nummer))
        else k.contentResolver.delete(CallLog.Calls.CONTENT_URI, "${CallLog.Calls._ID}=${a.id}", null)
    }.getOrDefault(0) > 0

    fun lagreKontakt(k: Context, nummer: String, finnes: Boolean): Boolean {
        val i = (if (finnes) Intent(Intent.ACTION_INSERT_OR_EDIT).setType(ContactsContract.Contacts.CONTENT_ITEM_TYPE) else Intent(Intent.ACTION_INSERT).setType(ContactsContract.Contacts.CONTENT_TYPE))
            .putExtra(ContactsContract.Intents.Insert.PHONE, nummer)
        return listOf(Intent(i).setPackage("me.arnee.kontakter"), i).any { runCatching { k.startActivity(it) }.isSuccess }
    }

    fun logg(k: Context, antall: Int = 200): List<Anrop> {
        if (!har(k, Manifest.permission.READ_CALL_LOG)) return emptyList()
        val ut = ArrayList<Anrop>()
        k.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION, CallLog.Calls._ID),
            null, null, CallLog.Calls.DATE + " DESC",
        )?.use { c ->
            while (c.moveToNext() && ut.size < antall) {
                ut.add(Anrop(c.getString(0).orEmpty(), c.getString(1)?.ifEmpty { null }, c.getInt(2), c.getLong(3), c.getLong(4), c.getLong(5)))
            }
        }
        return ut
    }

    private fun arkiverte(k: Context): Set<Long> = runCatching {
        val grupper = k.contentResolver.query(ContactsContract.Groups.CONTENT_URI, arrayOf("_id"), "title='Arkiv' AND deleted=0", null, null)?.use { c -> generateSequence { if (c.moveToNext()) c.getLong(0) else null }.toList() }.orEmpty()
        if (grupper.isEmpty()) emptySet() else k.contentResolver.query(ContactsContract.Data.CONTENT_URI, arrayOf("contact_id"), "mimetype='vnd.android.cursor.item/group_membership' AND data1 IN (${grupper.joinToString(",")})", null, null)?.use { c -> generateSequence { if (c.moveToNext()) c.getLong(0) else null }.toSet() }.orEmpty()
    }.getOrDefault(emptySet())

    fun kontakter(k: Context): List<Kontakt> {
        if (!har(k, Manifest.permission.READ_CONTACTS)) return emptyList()
        val arkiv = arkiverte(k)
        val ut = ArrayList<Kontakt>()
        k.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.LABEL, ContactsContract.CommonDataKinds.Phone.CONTACT_ID),
            null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val etikett = ContactsContract.CommonDataKinds.Phone.getTypeLabel(k.resources, c.getInt(2), c.getString(3)).toString()
                ut.add(Kontakt(c.getString(0).orEmpty(), c.getString(1).orEmpty(), etikett, c.getLong(4) in arkiv))
            }
        }
        return ut.distinctBy { it.navn + "|" + it.nummer.filter { ch -> ch.isDigit() || ch == '+' } }
    }

    fun ring(k: Context, nummer: String): Boolean {
        if (nummer.isBlank() || !har(k, Manifest.permission.CALL_PHONE)) return false
        return runCatching {
            k.getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", nummer, null), Bundle())
            true
        }.getOrDefault(false)
    }

    private fun prefs(k: Context) = k.getSharedPreferences("telefon", Context.MODE_PRIVATE)

    fun rent(nummer: String) = nummer.filter { it.isDigit() || it == '+' }

    fun favoritter(k: Context): List<Pair<String, String>> = prefs(k).getString("favoritter", "").orEmpty().lines()
        .mapNotNull { l -> l.split("|", limit = 2).takeIf { it.size == 2 }?.let { it[1] to it[0] } }

    fun favoritt(k: Context, nummer: String) = favoritter(k).any { rent(it.second) == rent(nummer) }

    fun byttFavoritt(k: Context, navn: String, nummer: String) {
        val liste = favoritter(k)
        val ny = if (liste.any { rent(it.second) == rent(nummer) }) liste.filter { rent(it.second) != rent(nummer) } else liste + (navn to nummer)
        prefs(k).edit().putString("favoritter", ny.joinToString("\n") { "${it.second}|${it.first}" }).apply()
    }

    fun innstilling(k: Context, navn: String, standard: String) = prefs(k).getString(navn, standard) ?: standard

    fun sett(k: Context, navn: String, verdi: String) = prefs(k).edit().putString(navn, verdi).apply()

    fun tillatelser() = listOfNotNull(
        Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_CALL_LOG,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.READ_PHONE_STATE,
        Manifest.permission.ANSWER_PHONE_CALLS,
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null,
    )
}
