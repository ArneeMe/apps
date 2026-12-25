package me.arnee.kamera

import android.media.MediaPlayer
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView
import java.io.File
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class SpillActivity : Side() {
    private lateinit var skjerm: Skjerm
    private lateinit var status: TextView
    private lateinit var knapp: Button
    private lateinit var glider: SeekBar
    private lateinit var fil: File
    private var spiller: MediaPlayer? = null
    private var klar = false
    private var hentet = false
    private var posisjon = 0
    private var henting: Henting? = null

    private class Henting {
        @Volatile
        var avbrutt = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        cacheDir.listFiles { f -> f.name.startsWith("klipp") }?.forEach { it.delete() }
        fil = File.createTempFile("klipp", ".mp4", cacheDir)
        skjerm = Skjerm(this, ::spill, ::lukk)
        status = WaddleUi.text(this, "", muted = true)
        knapp = WaddleUi.button(this, "Pause", primary = true) { trykk() }
        glider = Deler.glider(this, 1, 0) {
            posisjon = it
            if (klar) spiller?.seekTo(it.toLong(), MediaPlayer.SEEK_CLOSEST)
        }
        WaddleUi.screen(this, WaddleUi.column(this, WaddleTokens.SPACE_4).apply {
            addView(Deler.tittel(this@SpillActivity, intent.getStringExtra("tittel").orEmpty()))
            addView(skjerm, bred.apply { gravity = Gravity.CENTER_HORIZONTAL })
            addView(status)
            addView(glider, bred)
            addView(knapp, bred)
        })
    }

    override fun onStart() {
        super.onStart()
        if (!hentet) last()
    }

    override fun onStop() {
        henting?.avbrutt = true
        henting = null
        lukk()
        super.onStop()
    }

    override fun onDestroy() {
        fil.delete()
        super.onDestroy()
    }

    private fun last() {
        val denne = Henting()
        henting = denne
        fil.delete()
        fil = File.createTempFile("klipp", ".mp4", cacheDir)
        val maal = fil
        val navn = intent.getStringExtra("navn").orEmpty()
        glider.visibility = View.GONE
        knapp.visibility = View.GONE
        melding("Laster ned …")
        var vist = 0L
        hent({
            Okt.api(this).hent(navn, maal, { denne.avbrutt }) { lest, av ->
                val naa = System.currentTimeMillis()
                if (naa - vist > 250) {
                    vist = naa
                    val tekst = if (av > 0) "Laster ned ${lest * 100 / av} % av ${OpptakActivity.megabyte(av)}" else "Laster ned ${OpptakActivity.megabyte(lest)}"
                    runOnUiThread { if (henting === denne) melding(tekst) }
                }
            }
        }, Okt.nedlasting) { r ->
            if (henting !== denne) return@hent
            henting = null
            r.onSuccess {
                hentet = true
                melding("")
                spill()
            }.onFailure {
                melding(Feil.tekst(it))
                knapp.text = "Prøv igjen"
                knapp.visibility = View.VISIBLE
            }
        }
    }

    private fun spill() {
        val holder = skjerm.holder ?: return
        if (!hentet || spiller != null) return
        val m = MediaPlayer()
        spiller = m
        m.setDisplay(holder)
        m.setOnVideoSizeChangedListener { _, b, h -> skjerm.forhold(b, h) }
        m.setOnPreparedListener {
            klar = true
            glider.max = maxOf(1, m.duration)
            glider.visibility = View.VISIBLE
            knapp.visibility = View.VISIBLE
            m.seekTo(posisjon.toLong(), MediaPlayer.SEEK_CLOSEST)
            m.start()
            visKnapp()
            tikk()
        }
        m.setOnCompletionListener { visKnapp() }
        m.setOnErrorListener { _, _, _ ->
            kanIkke()
            true
        }
        try {
            m.setDataSource(fil.path)
            m.prepareAsync()
        } catch (e: Exception) {
            kanIkke()
        }
    }

    private fun kanIkke() {
        lukk()
        glider.visibility = View.GONE
        knapp.visibility = View.GONE
        melding("Telefonen klarte ikke å spille av klippet. Prøv lav oppløsning.")
    }

    private fun lukk() {
        spiller?.let {
            if (klar) posisjon = it.currentPosition
            it.release()
        }
        spiller = null
        klar = false
    }

    private fun trykk() {
        if (!hentet) return last()
        val m = spiller ?: return
        if (!klar) return
        if (m.isPlaying) m.pause() else m.start()
        visKnapp()
        tikk()
    }

    private fun visKnapp() {
        knapp.text = if (klar && spiller?.isPlaying == true) "Pause" else "Spill av"
    }

    private fun tikk() {
        glider.removeCallbacks(tikker)
        glider.post(tikker)
    }

    private val tikker = object : Runnable {
        override fun run() {
            val m = spiller ?: return
            if (!klar) return
            if (!glider.isPressed) glider.progress = m.currentPosition
            if (m.isPlaying) glider.postDelayed(this, 250)
        }
    }

    private fun melding(tekst: String) {
        status.text = tekst
        status.visibility = if (tekst.isEmpty()) View.GONE else View.VISIBLE
    }
}
