package me.arnee.pdf

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

data class Nylig(val uri: String, val navn: String, val side: Int, val del: Float, val antall: Int)

object Nylige {
    private const val MAKS = 30

    private fun lager(k: Context) = k.getSharedPreferences("pdf", Context.MODE_PRIVATE)

    fun tilJson(l: List<Nylig>) = JSONArray(l.map { JSONObject().put("uri", it.uri).put("navn", it.navn).put("side", it.side).put("del", it.del.toDouble()).put("antall", it.antall) }).toString()

    fun fraJson(t: String): List<Nylig> = runCatching {
        val a = JSONArray(t)
        List(a.length()) { a.getJSONObject(it) }.map { Nylig(it.getString("uri"), it.getString("navn"), it.getInt("side"), it.getDouble("del").toFloat(), it.getInt("antall")) }
    }.getOrDefault(emptyList())

    fun alle(k: Context) = fraJson(lager(k).getString("nylige", "").orEmpty())

    fun finn(k: Context, uri: Uri) = alle(k).firstOrNull { it.uri == uri.toString() }

    fun husk(k: Context, n: Nylig) {
        val ny = listOf(n) + alle(k).filter { it.uri != n.uri }
        ny.drop(MAKS).forEach { slipp(k, it) }
        lager(k).edit().putString("nylige", tilJson(ny.take(MAKS))).apply()
    }

    fun glem(k: Context, n: Nylig) {
        slipp(k, n)
        lager(k).edit().putString("nylige", tilJson(alle(k).filter { it.uri != n.uri })).apply()
    }

    private fun slipp(k: Context, n: Nylig) {
        runCatching { k.contentResolver.releasePersistableUriPermission(Uri.parse(n.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    fun kanHuskes(k: Context, uri: Uri): Boolean {
        runCatching { k.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        return k.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
    }

    fun snudd(k: Context) = lager(k).getBoolean("snudd", false)

    fun settSnudd(k: Context, pa: Boolean) = lager(k).edit().putBoolean("snudd", pa).apply()
}
