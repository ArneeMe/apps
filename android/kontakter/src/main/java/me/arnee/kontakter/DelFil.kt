package me.arnee.kontakter

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

class DelFil : ContentProvider() {
    companion object {
        const val VCARD = "text/x-vcard"

        fun mappe(k: Context) = File(k.cacheDir, "del").apply { mkdirs() }

        fun del(k: Context, fil: File) {
            val uri = Uri.parse("content://me.arnee.kontakter.fil/").buildUpon().appendPath(fil.name).build()
            val i = Intent(Intent.ACTION_SEND).setType(VCARD).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            i.clipData = android.content.ClipData.newRawUri(fil.name, uri)
            k.startActivity(Intent.createChooser(i, "Del ${fil.name}"))
        }
    }

    private fun fil(uri: Uri): File {
        val m = mappe(context!!)
        val f = File(m, uri.lastPathSegment ?: throw FileNotFoundException())
        if (f.canonicalFile.parentFile != m.canonicalFile || !f.isFile) throw FileNotFoundException()
        return f
    }

    override fun onCreate() = true
    override fun getType(uri: Uri) = VCARD
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = ParcelFileDescriptor.open(fil(uri), ParcelFileDescriptor.MODE_READ_ONLY)

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = fil(uri).let { f ->
        val k = p ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        MatrixCursor(k).apply { addRow(k.map { if (it == OpenableColumns.DISPLAY_NAME) f.name else if (it == OpenableColumns.SIZE) f.length() else null }) }
    }

    override fun insert(uri: Uri, v: ContentValues?) = null
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
}
