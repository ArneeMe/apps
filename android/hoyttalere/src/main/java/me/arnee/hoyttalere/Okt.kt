package me.arnee.hoyttalere

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

class Spiller(val adresse: String) {
    val merke = Merke.av(adresse)
    @Volatile var status: Status? = null
    @Volatile var synk: Synk? = null
    @Volatile var lest = 0L
    @Volatile var svarer = false
    @Volatile var onsket: Int? = null
    var sender = false

    val navn get() = synk?.navn ?: adresse
    val iGruppe get() = synk?.let { it.leder != null || it.folgere.isNotEmpty() } == true
    val volum get() = onsket ?: (if (synkVolum) synk?.volum else status?.volum) ?: -1
    val dempet get() = (if (synkVolum) synk?.dempet else status?.dempet) == true
    private val synkVolum get() = iGruppe && synk!!.volum >= 0

    fun sekunder(): Int {
        val s = status ?: return 0
        val n = s.sekunder + if (s.tilstand == "play" || s.tilstand == "stream") ((SystemClock.elapsedRealtime() - lest) / 1000).toInt() else 0
        return if (s.lengde > 0) minOf(n, s.lengde) else n
    }
}

object Okt {
    private val hoved = Handler(Looper.getMainLooper())
    private val arbeid = Executors.newCachedThreadPool()
    private val kjente = ConcurrentHashMap<String, Spiller>()
    private var app: Context? = null
    private var finn: Finn? = null
    private var synlige = 0
    @Volatile private var runde = 0
    @Volatile var soker = false
        private set
    var melding = ""
    var endret: (() -> Unit)? = null

    fun alle() = kjente.values.filter { it.svarer && it.synk != null }.sortedBy { it.navn.lowercase() }

    fun spiller(adresse: String) = kjente[adresse]?.takeIf { it.svarer }

    private fun prefs() = app!!.getSharedPreferences("hoyttalere", Context.MODE_PRIVATE)

    fun start(context: Context) {
        app = context.applicationContext
        if (synlige++ == 0) sok()
    }

    fun stopp() {
        if (--synlige > 0) return
        runde++
        finn?.stopp()
        finn = null
    }

    fun sok() {
        val r = ++runde
        finn?.stopp()
        kjente.values.forEach { it.svarer = false }
        soker = true
        prefs().all.values.forEach { folg(it as String, r) }
        finn = Finn(app!!) { folg(it, r) }.also { it.start() }
        varsle()
        hoved.postDelayed({
            if (r != runde) return@postDelayed
            if (alle().isNotEmpty()) {
                soker = false
                varsle()
                return@postDelayed
            }
            arbeid.execute {
                Finn.sok { folg(it, r) }
                Thread.sleep(1_000)
                if (r == runde) {
                    soker = false
                    varsle()
                }
            }
        }, 4_000)
    }

    private val fulgt = ConcurrentHashMap<String, Int>()

    private fun folg(adresse: String, r: Int) {
        if (r != runde || fulgt.put(adresse, r) == r) return
        val s = kjente.getOrPut(adresse) { Spiller(adresse) }
        arbeid.execute {
            var etag: String? = null
            while (r == runde) {
                val start = SystemClock.elapsedRealtime()
                try {
                    val status = s.merke.status(adresse, etag)
                    if (r != runde) break
                    les(s, status)
                    etag = status.etag.ifEmpty { null }
                    Thread.sleep(maxOf(0, (if (etag == null) 2_000 else 1_000) - (SystemClock.elapsedRealtime() - start)))
                } catch (e: IOException) {
                    if (r != runde) break
                    etag = null
                    if (s.svarer) {
                        s.svarer = false
                        varsle()
                    }
                    Thread.sleep(5_000)
                }
            }
        }
    }

    private fun les(s: Spiller, status: Status) {
        val synk = s.merke.synk(s.adresse)
        s.status = status
        s.synk = synk
        s.lest = SystemClock.elapsedRealtime()
        s.svarer = true
        kjente.values.filter { it !== s && it.synk?.mac == synk.mac && !it.svarer }.forEach { kjente.remove(it.adresse) }
        if (prefs().getString(synk.mac, null) != s.adresse) prefs().edit().putString(synk.mac, s.adresse).apply()
        synk.andre.forEach { folg(it, runde) }
        varsle()
    }

    private fun varsle() {
        hoved.post { endret?.invoke() }
    }

    fun leggTil(adresse: String, svar: (Boolean) -> Unit) {
        arbeid.execute {
            val synk = runCatching { Merke.av(adresse).synk(adresse) }.getOrNull()
            if (synk != null) folg(adresse, runde)
            hoved.post { svar(synk != null) }
        }
    }

    fun gjor(s: Spiller, handling: () -> Unit) {
        arbeid.execute {
            val feil = runCatching {
                handling()
                les(s, s.merke.status(s.adresse, null))
            }.isFailure
            hoved.post {
                if (feil) Toast.makeText(app, "${s.navn} svarte ikke. Prøv igjen.", Toast.LENGTH_SHORT).show()
                endret?.invoke()
            }
        }
    }

    fun volum(s: Spiller, niva: Int) {
        s.onsket = niva.coerceIn(0, 100)
        if (s.sender) return
        s.sender = true
        arbeid.execute {
            var sendt = -1
            val feil = runCatching {
                while (s.onsket != sendt) {
                    sendt = s.onsket ?: break
                    s.merke.volum(s.adresse, sendt)
                }
                les(s, s.merke.status(s.adresse, null))
            }.isFailure
            hoved.post {
                s.sender = false
                val siste = s.onsket
                if (!feil && siste != null && siste != sendt) {
                    volum(s, siste)
                    return@post
                }
                s.onsket = null
                if (feil) Toast.makeText(app, "${s.navn} svarte ikke. Prøv igjen.", Toast.LENGTH_SHORT).show()
                endret?.invoke()
            }
        }
    }

    fun gruppe(leder: Spiller, folger: Spiller, med: Boolean) = gjor(leder) {
        val na = folger.synk?.leder
        if (med) {
            if (na != null && na != leder.adresse) leder.merke.fjern(na, folger.adresse)
            leder.merke.leggTil(leder.adresse, folger.adresse)
        } else {
            leder.merke.fjern(leder.adresse, folger.adresse)
        }
        les(folger, folger.merke.status(folger.adresse, null))
    }

    fun <T> hent(les: () -> T, svar: (T?) -> Unit) {
        arbeid.execute {
            val v = runCatching(les).getOrNull()
            hoved.post { svar(v) }
        }
    }
}
