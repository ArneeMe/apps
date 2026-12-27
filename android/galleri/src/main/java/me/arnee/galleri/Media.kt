package me.arnee.galleri

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class Fil(
    val id: Long, val video: Boolean, val tid: Long, val mappeId: String, val mappe: String, val varighet: Int,
    val navn: String, val type: String, val bytes: Long, val bredde: Int, val hoyde: Int, val uri: Uri,
)

class Mappe(val id: String, val navn: String, val antall: Int, val forside: Fil?)

sealed interface Rad {
    data class Tittel(val tekst: String) : Rad
    data class Bilder(val filer: List<Fil>) : Rad
}

object Media {
    const val ALLE = "alle"
    const val VIDEO = "video"
    const val PAPIRKURV = "papirkurv"
    const val KOLONNER = 4
    val NORSK: Locale = Locale.forLanguageTag("nb-NO")
    private val MANED = DateTimeFormatter.ofPattern("LLLL yyyy", NORSK)
    private val DATO = DateTimeFormatter.ofPattern("d. MMMM yyyy 'kl.' HH:mm", NORSK)
    private val SAMLING: Uri by lazy { MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL) }

    private fun har(k: Context, t: String) = k.checkSelfPermission(t) == PackageManager.PERMISSION_GRANTED

    fun onsket(): Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun alt(k: Context) = if (Build.VERSION.SDK_INT >= 33) har(k, Manifest.permission.READ_MEDIA_IMAGES) && har(k, Manifest.permission.READ_MEDIA_VIDEO) else har(k, Manifest.permission.READ_EXTERNAL_STORAGE)

    fun noe(k: Context) = alt(k) || Build.VERSION.SDK_INT >= 33 && onsket().any { har(k, it) }

    fun hent(k: Context, papirkurv: Boolean = false): List<Fil> {
        val felt = arrayOf(
            FileColumns._ID, FileColumns.MEDIA_TYPE, MediaStore.MediaColumns.DATE_TAKEN, FileColumns.DATE_MODIFIED, MediaStore.MediaColumns.BUCKET_ID, MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.DURATION, FileColumns.DISPLAY_NAME, FileColumns.MIME_TYPE, FileColumns.SIZE, FileColumns.WIDTH, FileColumns.HEIGHT,
        )
        val sok = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${FileColumns.MEDIA_TYPE} IN (${FileColumns.MEDIA_TYPE_IMAGE}, ${FileColumns.MEDIA_TYPE_VIDEO})")
            if (papirkurv) putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
        }
        val ut = ArrayList<Fil>()
        k.contentResolver.query(SAMLING, felt, sok, null)?.use { c ->
            while (c.moveToNext()) {
                val video = c.getInt(1) == FileColumns.MEDIA_TYPE_VIDEO
                val id = c.getLong(0)
                val tatt = c.getLong(2)
                ut += Fil(
                    id, video, if (tatt > 0) tatt else c.getLong(3) * 1_000, c.getString(4).orEmpty(), c.getString(5) ?: "Uten mappe", c.getInt(6),
                    c.getString(7).orEmpty(), c.getString(8) ?: if (video) "video/*" else "image/*", c.getLong(9), c.getInt(10), c.getInt(11),
                    ContentUris.withAppendedId(if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id),
                )
            }
        }
        return ut.sortedWith(compareByDescending<Fil> { it.tid }.thenByDescending { it.id })
    }

    fun velg(alle: List<Fil>, mappe: String) = when (mappe) {
        ALLE, PAPIRKURV -> alle
        VIDEO -> alle.filter { it.video }
        else -> alle.filter { it.mappeId == mappe }
    }

    fun mapper(alle: List<Fil>): List<Mappe> = alle.groupBy { it.mappeId }.map { (id, f) -> Mappe(id, f[0].mappe, f.size, f[0]) }.sortedBy { it.navn.lowercase() }

    fun rader(filer: List<Fil>, sone: ZoneId = ZoneId.systemDefault(), idag: LocalDate = LocalDate.now(sone)): List<Rad> =
        filer.groupBy { YearMonth.from(Instant.ofEpochMilli(it.tid).atZone(sone)) }.flatMap { (m, f) ->
            val tekst = if (m == YearMonth.from(idag)) "Denne måneden" else m.format(MANED).replaceFirstChar { it.uppercase() }
            listOf(Rad.Tittel(tekst)) + f.chunked(KOLONNER).map { Rad.Bilder(it) }
        }

    fun dato(tid: Long, sone: ZoneId = ZoneId.systemDefault()): String = Instant.ofEpochMilli(tid).atZone(sone).format(DATO)

    fun varighet(ms: Int): String {
        val s = ms / 1_000
        return if (s >= 3_600) "%d:%02d:%02d".format(s / 3_600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }

    fun storrelse(b: Long) = when {
        b >= 1_000_000_000 -> "%.1f GB".format(NORSK, b / 1e9)
        b >= 1_000_000 -> "%.1f MB".format(NORSK, b / 1e6)
        else -> "${maxOf(1, b / 1_000)} kB"
    }
}
