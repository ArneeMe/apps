package me.arnee.butikk

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject

class App(val navn: String, val pakke: String, val om: String, val versjon: Long, val apk: String, val adb: List<String>)

object Katalog {
    private const val RELEASE = "https://api.github.com/repos/ArneeMe/apps/releases/tags/siste"

    private fun apne(url: String, fil: Boolean = false): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 60_000
        instanceFollowRedirects = true
        setRequestProperty("Accept", if (fil) "application/octet-stream" else "application/vnd.github+json")
    }

    private const val DIREKTE = "https://github.com/ArneeMe/apps/releases/download/siste/"
    private var filer: Map<String, String> = emptyMap()

    private fun filer(): Map<String, String> = runCatching {
        val release = apne(RELEASE).inputStream.bufferedReader().use { JSONObject(it.readText()) }
        val vedlegg = release.getJSONArray("assets")
        (0 until vedlegg.length()).associate { vedlegg.getJSONObject(it).let { v -> v.getString("name") to v.getString("url") } }
    }.getOrDefault(emptyMap())

    private fun <T> les(navn: String, bruk: (java.io.InputStream) -> T): T {
        val url = if (navn.startsWith("https://")) navn else null
        filer[navn]?.let { api ->
            runCatching { return apne(api, fil = true).inputStream.use(bruk) }
        }
        var feil: Throwable? = null
        repeat(3) {
            runCatching { return apne(url ?: (DIREKTE + navn), fil = url != null).inputStream.use(bruk) }.onFailure { feil = it }
        }
        throw feil ?: IllegalStateException("Fikk ikke hentet $navn")
    }

    fun hent(): List<App> {
        filer = filer()
        val liste = les("apper.json") { inn -> JSONArray(inn.bufferedReader().readText()) }
        val andre = runCatching { les("andre.json") { inn -> JSONArray(inn.bufferedReader().readText()) } }.getOrDefault(JSONArray())
        return (0 until liste.length() + andre.length()).map {
            val a = if (it < liste.length()) liste.getJSONObject(it) else andre.getJSONObject(it - liste.length())
            val adb = a.optJSONArray("adb") ?: JSONArray()
            // En app fra et annet repo: <kilde>.apk, og versjonen i <kilde>.json.
            val kilde = a.optString("kilde").ifEmpty { null }
            App(
                a.getString("navn"),
                a.getString("pakke"),
                a.optString("om", ""),
                if (kilde == null) a.getLong("versjon") else runCatching {
                    les("$kilde.json") { inn -> JSONObject(inn.bufferedReader().readText()).getLong("versjon") }
                }.getOrDefault(0L),
                kilde?.let { k -> "$k.apk" } ?: a.getString("apk"),
                (0 until adb.length()).map { i -> adb.getString(i) },
            )
        }
    }

    private fun fil(context: Context) = java.io.File(context.filesDir, "apper.json")

    fun lagre(context: Context, apper: List<App>) = runCatching {
        val liste = JSONArray()
        apper.forEach { liste.put(JSONObject().put("navn", it.navn).put("pakke", it.pakke).put("om", it.om).put("versjon", it.versjon).put("apk", it.apk).put("adb", JSONArray(it.adb))) }
        fil(context).writeText(liste.toString())
    }

    fun lagret(context: Context): List<App>? = runCatching {
        val liste = JSONArray(fil(context).readText())
        (0 until liste.length()).map {
            val a = liste.getJSONObject(it)
            val adb = a.getJSONArray("adb")
            App(a.getString("navn"), a.getString("pakke"), a.getString("om"), a.getLong("versjon"), a.getString("apk"), (0 until adb.length()).map { i -> adb.getString(i) })
        }
    }.getOrNull()

    fun installert(context: Context, pakke: String): Long? = try {
        val info = context.packageManager.getPackageInfo(pakke, 0)
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    private val ventende = java.util.concurrent.ConcurrentHashMap<Int, java.util.concurrent.CountDownLatch>()
    private val utfall = java.util.concurrent.ConcurrentHashMap<Int, String>()

    fun ferdig(id: Int, feil: String?) {
        utfall[id] = feil ?: ""
        ventende.remove(id)?.countDown()
    }

    fun installerOgVent(context: Context, app: App): String? {
        val vent = java.util.concurrent.CountDownLatch(1)
        val id = installer(context, app) { ventende[it] = vent }
        if (!vent.await(10, java.util.concurrent.TimeUnit.MINUTES)) return "Fikk ikke svar fra Android"
        return utfall.remove(id)?.ifEmpty { null }
    }

    fun installer(context: Context, app: App, forCommit: (Int) -> Unit = {}): Int {
        val installer = context.packageManager.packageInstaller
        val parametre = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(app.pakke)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(parametre)
        try {
            installer.openSession(id).use { okt ->
                les(app.apk) { inn ->
                    okt.openWrite("base.apk", 0, -1).use { ut ->
                        inn.copyTo(ut)
                        okt.fsync(ut)
                    }
                }
                val flagg = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val svar = PendingIntent.getBroadcast(context, id, Intent(context, Mottak::class.java), flagg or PendingIntent.FLAG_UPDATE_CURRENT)
                forCommit(id)
                okt.commit(svar.intentSender)
            }
            return id
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    fun ryddOkter(context: Context) {
        val installer = context.packageManager.packageInstaller
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
    }
}
