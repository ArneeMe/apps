package me.arnee.avganger

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

object Data {
    private val hoved = Handler(Looper.getMainLooper())
    private val skriver = Executors.newSingleThreadExecutor()
    private lateinit var app: Context
    private var startet = false
    private val avganger = mutableMapOf<String, List<Avgang>>()
    val sykler = mutableMapOf<String, List<Stasjon>>()
    val stasjoner = mutableMapOf<String, Stasjon>()
    val feil = mutableSetOf<String>()
    val sykkelfeil = mutableSetOf<String>()
    var endret: (() -> Unit)? = null

    fun start(k: Context) {
        if (startet) return
        startet = true
        app = k.applicationContext
        Thread {
            val lest = runCatching { lesFil() }.getOrNull() ?: return@Thread
            hoved.post {
                lest.forEach { (id, liste) -> avganger.putIfAbsent(id, liste) }
                endret?.invoke()
            }
        }.start()
    }

    private fun lager() = app.getSharedPreferences("avganger", Context.MODE_PRIVATE)

    private fun fil() = File(app.filesDir, "avganger.json")

    private fun lesFil(): Map<String, List<Avgang>> {
        val json = JSONObject(fil().readText())
        return json.keys().asSequence().associateWith { id ->
            val liste = json.getJSONArray(id)
            (0 until liste.length()).map { liste.getJSONObject(it) }
                .map { Avgang(it.getString("linje"), it.getString("mot"), it.getLong("avreise"), it.getBoolean("sanntid"), it.optLong("planlagt", it.getLong("avreise")), it.optBoolean("innstilt"), it.optString("plattform"), it.optBoolean("tog")) }
        }.filterValues { liste -> liste.any { it.avreise >= System.currentTimeMillis() } }
    }

    private fun lagreAvganger() {
        val kopi = avganger.toMap()
        skriver.execute {
            val json = JSONObject()
            kopi.forEach { (id, liste) ->
                json.put(id, JSONArray(liste.map { JSONObject().put("linje", it.linje).put("mot", it.mot).put("avreise", it.avreise).put("sanntid", it.sanntid).put("planlagt", it.planlagt).put("innstilt", it.innstilt).put("plattform", it.plattform).put("tog", it.tog) }))
            }
            runCatching { fil().writeText(json.toString()) }
        }
    }

    fun stopp(): List<Stopp> =
        lager().getString("stopp", "")!!.lines().filter { it.contains("|") }.map { Stopp(it.substringBefore("|"), it.substringAfter("|")) }

    fun lagre(liste: List<Stopp>) {
        lager().edit().putString("stopp", liste.joinToString("\n") { "${it.id}|${it.navn}" }).apply()
    }

    fun flytt(id: String, steg: Int) {
        val liste = stopp().toMutableList()
        val fra = liste.indexOfFirst { it.id == id }
        val til = fra + steg
        if (fra < 0 || til !in liste.indices) return
        liste.add(til, liste.removeAt(fra))
        lagre(liste)
    }

    fun avganger(id: String) = avganger[id]?.filter { it.avreise > System.currentTimeMillis() - 30_000 }

    fun harSykler(id: String) = id in medSykler()

    private fun medSykler(): Set<String> = lager().getStringSet("sykler", emptySet())!!

    fun velgSykler(id: String) {
        lager().edit().putStringSet("sykler", if (harSykler(id)) medSykler() - id else medSykler() + id).apply()
    }

    fun hent(alle: List<String>, ferdig: () -> Unit) {
        val (sykkel, ider) = alle.partition { it.startsWith(Stopp.SYKKEL) }
        var igjen = ider.size + if (sykkel.isEmpty()) 0 else 1
        if (igjen == 0) ferdig()
        if (sykkel.isNotEmpty()) Thread {
            val svar = runCatching { Entur.stasjoner(sykkel.map { it.removePrefix(Stopp.SYKKEL) }) }
            hoved.post {
                svar.onSuccess { funnet ->
                    sykkel.forEach { id ->
                        val s = funnet[id.removePrefix(Stopp.SYKKEL)]
                        if (s == null) stasjoner.remove(id) else stasjoner[id] = s
                    }
                    feil.removeAll(sykkel.toSet())
                    feil.addAll(sykkel.filter { it !in stasjoner })
                }.onFailure { feil.addAll(sykkel) }
                if (--igjen == 0) ferdig()
                endret?.invoke()
            }
        }.start()
        ider.forEach { id ->
            val medSykler = harSykler(id)
            Thread {
                val avgang = runCatching { Entur.avganger(id) }
                hoved.post {
                    avgang.onSuccess {
                        avganger[id] = it
                        feil.remove(id)
                        lagreAvganger()
                    }.onFailure { feil.add(id) }
                    endret?.invoke()
                }
                val sykkel = if (medSykler) runCatching { Entur.bysykler(id) } else null
                hoved.post {
                    sykkel?.onSuccess {
                        sykler[id] = it
                        sykkelfeil.remove(id)
                    }?.onFailure { sykkelfeil.add(id) }
                    if (--igjen == 0) ferdig()
                    endret?.invoke()
                }
            }.start()
        }
    }
}
