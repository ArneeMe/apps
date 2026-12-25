package me.arnee.kamera

import android.view.Surface
import java.net.InetAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class Direkte(
    private val vert: InetAddress,
    private val port: Int,
    private val bruker: String,
    private val passord: String,
    private val kandidater: List<String>,
    private val flate: Surface,
    private val mottaker: Mottaker,
) {
    interface Mottaker {
        fun spiller(d: Direkte, sti: String)
        fun storrelse(d: Direkte, bredde: Int, hoyde: Int)
        fun kobler(d: Direkte)
        fun feil(d: Direkte, e: Throwable)
    }

    @Volatile
    private var stoppet = false

    @Volatile
    private var rtsp: Rtsp? = null

    private val slutt = CountDownLatch(1)

    private val trad = Thread { kjor() }

    fun start() = trad.start()

    fun stopp() {
        stoppet = true
        rtsp?.close()
        slutt.countDown()
        trad.join()
    }

    private fun kjor() {
        var stier = kandidater
        var feilet = 0
        while (!stoppet) {
            try {
                val sti = Kobling.finn(stier, ::ny, { stoppet }) ?: return
                stier = listOf(sti)
                spill(sti) { feilet = 0 }
            } catch (e: Throwable) {
                if (stoppet) return
                if ((e as? Feil)?.type != Feil.Type.KONTAKT || stier.size > 1 || ++feilet > 5) {
                    mottaker.feil(this, e)
                    return
                }
                mottaker.kobler(this)
                slutt.await(1000L * feilet, TimeUnit.MILLISECONDS)
            } finally {
                rtsp?.close()
            }
        }
    }

    private fun spill(sti: String, forste: () -> Unit) {
        val dekoder = Dekoder(flate, { b, h -> mottaker.storrelse(this, b, h) }, { stoppet })
        var vist = false
        try {
            rtsp!!.les { bilde ->
                dekoder.ta(bilde)
                if (!vist) {
                    vist = true
                    forste()
                    mottaker.spiller(this, sti)
                }
            }
        } finally {
            dekoder.lukk()
        }
    }

    private fun ny() = Rtsp(vert, port, bruker, passord).also {
        rtsp = it
        if (stoppet) it.close()
    }
}
