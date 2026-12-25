package me.arnee.kamera

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executor
import java.util.concurrent.Executors

object Okt {
    val ko = Executors.newSingleThreadExecutor()
    val nedlasting = Executors.newSingleThreadExecutor()
    val sjekk = Executors.newSingleThreadExecutor()
    val lagring = Executors.newSingleThreadExecutor()
    val stier = HashMap<String, String>()
    var oppsett = 0
        private set
    private val hoved = Handler(Looper.getMainLooper())
    private var synlige = 0

    @Volatile
    private var api: Api? = null

    @Volatile
    var kamera: Kamera? = null
        private set

    private fun prefs(k: Context) = k.getSharedPreferences("kamera", Context.MODE_PRIVATE)

    fun adresse(k: Context) = Adresse.les(prefs(k).getString("adresse", "").orEmpty())

    fun bruker(k: Context) = prefs(k).getString("bruker", "admin").orEmpty()

    fun passord(k: Context) = prefs(k).getString("passord", "").orEmpty()

    fun lagre(k: Context, adresse: Adresse, bruker: String, passord: String?) {
        prefs(k).edit().putString("adresse", adresse.toString()).putString("bruker", bruker)
            .apply { if (passord != null) putString("passord", passord) }.apply()
        glem()
    }

    @Synchronized
    fun api(k: Context): Api = api ?: Api(adresse(k) ?: throw Feil.annet("Sett opp kameraet først."), bruker(k), passord(k)).also { api = it }

    fun hentKamera(k: Context): Kamera {
        kamera?.let { return it }
        val a = api(k)
        return a.kamera().also { sett(a, it) }
    }

    @Synchronized
    private fun sett(a: Api, k: Kamera) {
        if (a === api) kamera = k
    }

    fun inne() {
        synlige++
    }

    fun ute() {
        if (--synlige == 0) loggut()
    }

    fun <T> kjor(ko: Executor, gjor: () -> T, svar: (Result<T>) -> Unit) = ko.execute {
        val r = runCatching(gjor)
        hoved.post { svar(r) }
    }

    @Synchronized
    private fun glem() {
        loggut()
        api = null
        kamera = null
        oppsett++
        stier.clear()
    }

    private fun loggut() {
        val a = api ?: return
        ko.execute { a.loggut() }
    }
}
