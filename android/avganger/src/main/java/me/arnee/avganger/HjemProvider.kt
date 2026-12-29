package me.arnee.avganger

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Process

class HjemProvider : ContentProvider() {
    private val husket = HashMap<String, Pair<Long, List<Avgang>>>()

    override fun onCreate() = true

    @Synchronized
    private fun hent(id: String): List<Avgang> {
        val na = System.currentTimeMillis()
        husket[id]?.let { (tid, liste) -> if (na - tid < 30_000) return liste }
        return runCatching { Entur.avganger(id) }.getOrNull()?.also { husket[id] = na to it } ?: husket[id]?.second.orEmpty()
    }

    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? {
        val k = context ?: return null
        if (k.packageManager.checkSignatures(Process.myUid(), Binder.getCallingUid()) != PackageManager.SIGNATURE_MATCH) throw SecurityException()
        val ut = MatrixCursor(arrayOf("stopp", "linje", "mot", "avreise", "sanntid"))
        val stopp = k.getSharedPreferences("avganger", Context.MODE_PRIVATE).getString("stopp", "").orEmpty().lines().filter { "|" in it && !it.startsWith(Stopp.SYKKEL) }.take(2)
        for (l in stopp) hent(l.substringBefore("|")).filter { !it.innstilt }.take(8).forEach {
            ut.addRow(arrayOf<Any>(l.substringAfter("|").substringBeforeLast(", "), it.linje, it.mot, it.avreise, if (it.sanntid) 1 else 0))
        }
        return ut
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, v: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}
