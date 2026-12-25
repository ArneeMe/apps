package me.arnee.kamera

import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaFormat
import android.view.Surface
import java.nio.ByteBuffer

class Dekoder(private val flate: Surface, private val storrelse: (Int, Int) -> Unit, private val vist: () -> Unit, private val stoppet: () -> Boolean) {
    private var kodek: MediaCodec? = null
    private var tegner: Thread? = null
    private var oppsett: Oppsett? = null
    private var venterNokkel = true
    private var startet = 0L

    @Volatile
    private var harVist = false

    @Volatile
    private var ferdig = false

    @Volatile
    private var feil: Exception? = null

    fun ta(b: Bilde) {
        feil?.let { throw Feil.annet("Telefonen klarte ikke å vise videoen. Prøv lav oppløsning.") }
        if (!b.oppsett.lik(oppsett)) {
            if (!b.nokkel) return
            lukk()
            start(b.oppsett)
        }
        if (!harVist && System.nanoTime() - startet > 6_000_000_000) throw Feil(Feil.Type.KONTAKT, "Kameraet sender video, men telefonen får ikke vist den. Prøv uten HD.")
        if (venterNokkel && !b.nokkel) return
        val k = kodek ?: return
        try {
            val slutt = System.nanoTime() + 1_000_000_000
            var i = -1
            while (i < 0) {
                if (stoppet()) return
                if (System.nanoTime() > slutt) {
                    venterNokkel = true
                    return
                }
                i = k.dequeueInputBuffer(50_000)
            }
            val inn = k.getInputBuffer(i)
            if (inn == null || inn.capacity() < b.data.size) {
                k.queueInputBuffer(i, 0, 0, b.tid, 0)
                venterNokkel = true
                return
            }
            inn.clear()
            inn.put(b.data)
            k.queueInputBuffer(i, 0, b.data.size, b.tid, 0)
            venterNokkel = false
        } catch (e: IllegalStateException) {
            throw Feil.annet("Telefonen klarte ikke å vise videoen. Prøv lav oppløsning.")
        }
    }

    fun lukk() {
        ferdig = true
        tegner?.join()
        tegner = null
        kodek?.let { k ->
            runCatching { k.stop() }
            k.release()
        }
        kodek = null
        oppsett = null
        venterNokkel = true
    }

    private fun start(o: Oppsett) {
        val (bredde, hoyde) = o.storrelse ?: (1920 to 1080)
        val format = MediaFormat.createVideoFormat(o.kodek.mime, bredde, hoyde)
        val navn = MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format)
            ?: throw Feil(Feil.Type.STOTTES_IKKE, "Telefonen støtter ikke ${o.kodek.navn} i $bredde × $hoyde. Prøv lav oppløsning.")
        format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, maxOf(1 shl 20, bredde * hoyde / 2))
        val deler = o.deler.map { Pakker.START + it }
        if (o.kodek == Kodek.H264) {
            deler.forEachIndexed { i, d -> format.setByteBuffer("csd-$i", ByteBuffer.wrap(d)) }
        } else {
            format.setByteBuffer("csd-0", ByteBuffer.wrap(deler.reduce { a, b -> a + b }))
        }
        val k = try {
            MediaCodec.createByCodecName(navn)
        } catch (e: Exception) {
            throw Feil.annet("Telefonen fikk ikke startet videoen. Prøv igjen.")
        }
        try {
            k.configure(format, flate, null, 0)
            k.start()
        } catch (e: Exception) {
            k.release()
            throw Feil.annet("Telefonen fikk ikke startet videoen. Prøv lav oppløsning.")
        }
        storrelse(bredde, hoyde)
        kodek = k
        oppsett = o
        ferdig = false
        startet = System.nanoTime()
        tegner = Thread { tegn(k) }.apply { start() }
    }

    private fun tegn(k: MediaCodec) {
        val info = MediaCodec.BufferInfo()
        try {
            while (!ferdig) {
                val i = k.dequeueOutputBuffer(info, 20_000)
                if (i < 0) continue
                k.releaseOutputBuffer(i, info.size > 0)
                if (info.size > 0 && !harVist) {
                    harVist = true
                    vist()
                }
            }
        } catch (e: IllegalStateException) {
            if (!ferdig) feil = e
        }
    }
}
