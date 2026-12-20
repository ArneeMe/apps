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
        for (f in Lager.ventende(k).filter { it != Opptak.aktiv?.naa }) {
            val r = runCatching { Server.tekst(adresse, nokkel, f.readBytes()) }
            val tekst = r.getOrNull() ?: return "Fikk ikke skrevet ned: ${r.exceptionOrNull()?.message}"
            val deler = f.name.removeSuffix(".wav").split("-")
            if (tekst.isNotBlank()) Lager.skriv(k, deler[0].toLong(), tekst, (deler.getOrNull(1)?.toInt() ?: 0) > 0)
            f.delete()
        }
        return null
    }
}
