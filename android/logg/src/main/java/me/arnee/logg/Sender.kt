package me.arnee.logg

import android.content.Context
import android.os.Handler
import android.os.Looper

object Sender {
    private val handler = Handler(Looper.getMainLooper())
    private var kjorer = false
    private var igjen = false

    @Volatile
    var melding = ""
        private set

    var endret: (() -> Unit)? = null

    fun aktiv() = synchronized(this) { kjorer }

    fun oppdater() {
        handler.post { endret?.invoke() }
    }

    fun send(k: Context) {
        synchronized(this) {
            if (kjorer) {
                igjen = true
                return
            }
            kjorer = true
        }
        melding = "Skriver ned …"
        oppdater()
        Thread {
            var feil: String? = null
            while (true) {
                synchronized(this) { igjen = false }
                feil = kjor(k)
                val mer = synchronized(this) {
                    if (feil != null || !igjen) kjorer = false
                    kjorer
                }
                if (!mer) break
            }
            melding = feil ?: ""
            oppdater()
        }.start()
    }

    private fun kjor(k: Context): String? {
        val adresse = Lager.adresse(k)
        val nokkel = Lager.nokkel(k)
        if (adresse.isEmpty() || nokkel.isEmpty()) return "Sett opp PC-en først. Opptaket venter."
        val dager = linkedSetOf<String>()
        var feil: String? = null
        for (f in Lager.ventende(k).filter { it != Opptak.aktiv?.naa }) {
            val r = runCatching { Server.tekst(adresse, nokkel, f.readBytes()) }
            val tekst = r.getOrNull()
            if (tekst == null) {
                feil = "Fikk ikke skrevet ned: ${r.exceptionOrNull()?.message}"
                break
            }
            val deler = f.name.removeSuffix(".wav").split("-")
            if (tekst.isNotBlank()) dager += Lager.skriv(k, deler[0].toLong(), tekst, (deler.getOrNull(1)?.toInt() ?: 0) > 0)
            f.delete()
            oppdater()
        }
        dager.forEach { fyll(k, it) }
        return feil
    }

    fun fyll(k: Context, dag: String) {
        val tekst = Lager.dag(k, "$dag.txt").takeIf { it.exists() }?.readText().orEmpty()
        if (tekst.isBlank()) return Lager.settFelter(k, dag, null)
        runCatching { Server.felter(Lager.adresse(k), Lager.nokkel(k), tekst, Lager.felter) }.onSuccess {
            Lager.settFelter(k, dag, it)
            oppdater()
        }
    }
}
