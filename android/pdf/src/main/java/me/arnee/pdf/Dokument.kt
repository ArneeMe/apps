package me.arnee.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException

interface Dokument {
    val storrelser: List<Pair<Int, Int>>
    fun tegn(side: Int, bilde: Bitmap, m: Matrix)
    fun lukk()
}

class Pdf(private val fil: ParcelFileDescriptor) : Dokument {
    private val leser = PdfRenderer(fil)
    override val storrelser = List(leser.pageCount) { i -> leser.openPage(i).use { it.width to it.height } }

    override fun tegn(side: Int, bilde: Bitmap, m: Matrix) = leser.openPage(side).use { it.render(bilde, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }

    override fun lukk() {
        runCatching { leser.close() }
    }

    companion object {
        fun apne(k: Context, uri: Uri): Dokument {
            val direkte = k.contentResolver.openFileDescriptor(uri, "r") ?: throw IOException()
            try {
                return Pdf(direkte)
            } catch (e: SecurityException) {
                runCatching { direkte.close() }
                throw e
            } catch (e: Exception) {
                runCatching { direkte.close() }
            }
            val kopi = File.createTempFile("apen", ".pdf", k.cacheDir)
            try {
                (k.contentResolver.openInputStream(uri) ?: throw IOException()).use { inn -> kopi.outputStream().use { inn.copyTo(it) } }
                return Pdf(ParcelFileDescriptor.open(kopi, ParcelFileDescriptor.MODE_READ_ONLY))
            } finally {
                kopi.delete()
            }
        }

        fun navn(k: Context, uri: Uri): String = runCatching {
            k.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "PDF"
    }
}
