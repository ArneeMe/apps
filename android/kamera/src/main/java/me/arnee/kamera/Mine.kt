package me.arnee.kamera

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.json.JSONArray
import org.json.JSONObject

data class Lagret(val klipp: Klipp, val sted: String, val stjerne: Boolean) {
    fun json(): JSONObject = JSONObject().put("navn", klipp.navn).put("fra", klipp.fra.toString()).put("til", klipp.til.toString())
        .put("storrelse", klipp.storrelse).put("sted", sted).put("stjerne", stjerne)

    companion object {
        fun les(o: JSONObject) = Lagret(
            Klipp(o.getString("navn"), LocalDateTime.parse(o.getString("fra")), LocalDateTime.parse(o.getString("til")), o.getLong("storrelse")),
            o.getString("sted"),
            o.getBoolean("stjerne"),
        )
    }
}

object Mine {
    private var liste: List<Lagret>? = null

    private fun register(k: Context) = File(k.filesDir, "mine.json")

    @Synchronized
    fun alle(k: Context): List<Lagret> = liste ?: runCatching {
        val a = JSONArray(register(k).readText())
        (0 until a.length()).map { Lagret.les(a.getJSONObject(it)) }
    }.getOrDefault(emptyList()).also { liste = it }

    fun finn(k: Context, navn: String) = alle(k).firstOrNull { it.klipp.navn == navn }

    @Synchronized
    fun rydd(k: Context): List<Lagret> {
        val finnes = alle(k).filter { finnes(k, it) }
        if (finnes.size != alle(k).size) skriv(k, finnes)
        return finnes
    }

    @Synchronized
    fun lagre(k: Context, klipp: Klipp, fil: File, stjerne: Boolean) {
        val gammel = finn(k, klipp.navn)
        if (gammel != null && finnes(k, gammel)) return stjerne(k, klipp.navn, stjerne || gammel.stjerne)
        val navn = "Kamera ${klipp.fra.format(FILNAVN)}.mp4"
        val sted = try {
            if (Build.VERSION.SDK_INT >= 29) iGalleriet(k, klipp, fil, navn) else iMappa(k, fil, navn)
        } catch (e: Exception) {
            throw Feil.annet("Klarte ikke å lagre opptaket på telefonen. Sjekk om den er full.")
        }
        skriv(k, alle(k).filter { it.klipp.navn != klipp.navn } + Lagret(klipp.copy(storrelse = fil.length()), sted, stjerne))
    }

    @Synchronized
    fun stjerne(k: Context, navn: String, pa: Boolean) = skriv(k, alle(k).map { if (it.klipp.navn == navn) it.copy(stjerne = pa) else it })

    @Synchronized
    fun slett(k: Context, navn: String) {
        val l = finn(k, navn) ?: return
        val uri = Uri.parse(l.sted)
        try {
            if (uri.scheme == "content") k.contentResolver.delete(uri, null, null) else File(uri.path.orEmpty()).delete()
        } catch (e: SecurityException) {
            throw Feil.annet("Android lot ikke appen slette filen. Slett den i Filer.")
        }
        skriv(k, alle(k).filter { it.klipp.navn != navn })
    }

    private fun finnes(k: Context, l: Lagret) = runCatching {
        k.contentResolver.openFileDescriptor(Uri.parse(l.sted), "r")!!.use { it.statSize != 0L }
    }.getOrDefault(false)

    private fun iGalleriet(k: Context, klipp: Klipp, fil: File, navn: String): String {
        val r = k.contentResolver
        val uri = r.insert(
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, navn)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Kamera")
                put(MediaStore.Video.Media.DATE_TAKEN, klipp.fra.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
                put(MediaStore.Video.Media.IS_PENDING, 1)
            },
        ) ?: throw IOException()
        try {
            r.openOutputStream(uri)!!.use { ut -> fil.inputStream().use { it.copyTo(ut) } }
            r.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            r.delete(uri, null, null)
            throw e
        }
        return uri.toString()
    }

    private fun iMappa(k: Context, fil: File, navn: String): String {
        val mappe = k.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: throw IOException()
        return Uri.fromFile(fil.copyTo(File(mappe, navn), overwrite = true)).toString()
    }

    private fun skriv(k: Context, ny: List<Lagret>) {
        val fil = register(k)
        val prov = File(fil.path + ".ny")
        prov.writeText(JSONArray(ny.map { it.json() }).toString())
        if (!prov.renameTo(fil)) throw IOException()
        liste = ny
    }

    private val FILNAVN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss")
}
