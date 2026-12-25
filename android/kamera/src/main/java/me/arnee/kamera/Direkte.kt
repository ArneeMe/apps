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

    @Volatile
    private var feilet = 0

    @Volatile
    private var harVist = false

    private val slutt = CountDownLatch(1)

    private val trad = Thread { kjor() }

    fun start() = trad.start()

    fun stopp() {
        stoppet = true
        rtsp?.avslutt()
        slutt.countDown()
        trad.join(400)
        rtsp?.close()
        trad.join()
    }

    private fun kjor() {
        var stier = kandidater
        while (!stoppet) {
            try {
                val sti = Kobling.finn(stier, ::ny, { stoppet }) ?: return
                stier = listOf(sti)
                spill(sti) { feilet = 0 }
            } catch (e: Throwable) {
                if (stoppet) return
                if ((e as? Feil)?.type != Feil.Type.KONTAKT || stier.size > 1 || ++feilet > (if (harVist) 5 else 2)) {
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
        val vist = {
            harVist = true
            forste()
            mottaker.spiller(this, sti)
        }
        val dekoder = Dekoder(flate, { b, h -> mottaker.storrelse(this, b, h) }, vist, { stoppet })
        try {
            rtsp!!.les(dekoder::ta)
        } finally {
            dekoder.lukk()
        }
    }

    private fun ny() = Rtsp(vert, port, bruker, passord).also {
        rtsp = it
        if (stoppet) it.close()
    }
}
