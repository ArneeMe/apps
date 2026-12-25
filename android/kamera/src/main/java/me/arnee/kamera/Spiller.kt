package me.arnee.kamera

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import java.time.format.DateTimeFormatter
import me.arnee.design.WaddleTokens
import me.arnee.felles.R as F

@SuppressLint("ViewConstructor")
class Spiller(context: Context, private val hendelser: Hendelser) : FrameLayout(context) {
    interface Hendelser {
        fun nabo(steg: Int)
        fun fullskjerm()
        fun lukk()
        fun hd()
        fun provIgjen()
        fun posisjon(ms: Int)
        fun feil(e: Throwable?)
    }

    private val skjerm = Skjerm(context, { flateKlar() }, { spiller?.setSurface(null) })
    private val slor = FrameLayout(context)
    private val klokke = Video.tekst(context, "", fet = true)
    private val melding = Video.tekst(context, "")
    private val laster = ProgressBar(context)
    private val spill: ImageView
    private val fullKnapp: ImageView
    private val fartKnapp: TextView
    private val hdKnapp = Video.flatKnapp(context, "HD", "HD, skarpere bilde") { hendelser.hd() }
    private val igjen = Video.knapp(context, "Prøv igjen", true) { hendelser.provIgjen() }
    private val naaTekst = Video.tekst(context, "0:00", WaddleTokens.TEXT_SM)
    private val totalt = Video.tekst(context, "0:00", WaddleTokens.TEXT_SM)
    private val glider = SeekBar(context)
    private val midt = Video.rad(context)
    private val bunn = Video.kolonne(context)

    private var spiller: MediaPlayer? = null
    private var klar = false
    private var kilde: Kilde? = null
    private var klipp: Klipp? = null
    private var maal = 0
    private var soker = false
    private var neste: Int? = null
    private var gaar = false
    private var fart = 0
    private var ferdig = false
    private var harBilde = false
    private var startet = 0L
    private var sistMs = -1
    private var sistFlyttet = 0L

    init {
        spill = Video.ikon(context, F.drawable.ic_play, "Spill av", Video.HOVEDKNAPP) { bytt() }
        fullKnapp = Video.ikon(context, R.drawable.v_fullskjerm, "Fullskjerm") { hendelser.fullskjerm() }
        fartKnapp = Video.flatKnapp(context, FARTER[0].second, "Hastighet ${FARTER[0].second}") { nesteFart() }
        addView(skjerm, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        slor.setBackgroundColor(Video.SLOR)
        slor.addView(Video.rad(context).apply {
            addView(Video.ikon(context, F.drawable.ic_arrow_left, "Tilbake") { hendelser.lukk() })
            addView(klokke)
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.TOP))
        midt.addView(Video.ikon(context, R.drawable.v_forrige, "Forrige klipp") { hendelser.nabo(-1) })
        midt.addView(Video.flatKnapp(context, "-10", "10 sekunder tilbake") { hopp(-10_000) })
        midt.addView(spill, LinearLayout.LayoutParams(spill.layoutParams).apply { marginStart = Video.dp(context, WaddleTokens.SPACE_2); marginEnd = marginStart })
        midt.addView(Video.flatKnapp(context, "+10", "10 sekunder fram") { hopp(10_000) })
        midt.addView(Video.ikon(context, R.drawable.v_neste, "Neste klipp") { hendelser.nabo(1) })
        slor.addView(midt, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        glider.progressTintList = ColorStateList.valueOf(Video.farger(context).accent)
        glider.thumb = GradientDrawable().apply {
            setColor(Video.farger(context).text)
            setSize(Video.dp(context, WaddleTokens.SPACE_3), Video.dp(context, WaddleTokens.SPACE_6))
        }
        glider.secondaryProgressTintList = ColorStateList.valueOf(Video.farger(context).text)
        glider.contentDescription = "Spol i klippet"
        glider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(b: SeekBar, ms: Int, fraBruker: Boolean) {
                if (fraBruker) spol(ms)
            }

            override fun onStartTrackingTouch(b: SeekBar) {
                removeCallbacks(skjul)
            }

            override fun onStopTrackingTouch(b: SeekBar) = visKontroller()
        })
        val pad = Video.dp(context, WaddleTokens.SPACE_2)
        bunn.addView(Video.rad(context).apply {
            setPadding(pad, 0, 0, 0)
            addView(naaTekst)
            addView(Video.tekst(context, " / ", WaddleTokens.TEXT_SM))
            addView(totalt)
            addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            addView(hdKnapp)
            addView(fartKnapp)
            addView(fullKnapp)
        })
        bunn.addView(glider, Video.bred())
        bunn.setPadding(0, 0, 0, pad)
        slor.addView(bunn, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        addView(slor, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        melding.gravity = Gravity.CENTER
        melding.setPadding(pad * 4, 0, pad * 4, 0)
        addView(melding, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        addView(igjen, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = pad * 2 })
        laster.indeterminateTintList = ColorStateList.valueOf(Video.farger(context).text)
        laster.isClickable = false
        val side = Video.dp(context, Video.HOVEDKNAPP + WaddleTokens.SPACE_4)
        addView(laster, LayoutParams(side, side, Gravity.CENTER))
        trykk()
        tom("")
    }

    override fun onMeasure(b: Int, h: Int) {
        if (MeasureSpec.getMode(h) == MeasureSpec.EXACTLY) return super.onMeasure(b, h)
        skjerm.measure(b, h)
        super.onMeasure(b, MeasureSpec.makeMeasureSpec(skjerm.measuredHeight, MeasureSpec.EXACTLY))
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun trykk() {
        val g = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (klipp != null && slor.visibility == View.VISIBLE) slor.visibility = View.GONE else visKontroller()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                when {
                    e.x < width / 3f -> hopp(-10_000)
                    e.x > width * 2 / 3f -> hopp(10_000)
                    else -> bytt()
                }
                return true
            }
        })
        val ta = OnTouchListener { _, e ->
            if (klipp != null) skjerm.gest(e)
            g.onTouchEvent(e)
            true
        }
        setOnTouchListener(ta)
        slor.setOnTouchListener(ta)
    }

    fun full(pa: Boolean) {
        fullKnapp.setImageResource(if (pa) R.drawable.v_liten else R.drawable.v_fullskjerm)
        fullKnapp.contentDescription = if (pa) "Ut av fullskjerm" else "Fullskjerm"
    }

    fun hd(pa: Boolean) {
        hdKnapp.setTextColor(if (pa) Video.farger(context).accent else Video.farger(context).text)
        hdKnapp.isSelected = pa
    }

    fun tom(tekst: String) {
        lukk()
        skjerm.tom()
        igjen.visibility = View.GONE
        klipp = null
        klokke.text = ""
        midt.visibility = View.GONE
        bunn.visibility = View.GONE
        laster.visibility = View.GONE
        slor.visibility = View.VISIBLE
        melding.translationY = 0f
        melding.text = tekst
    }

    fun apne(k: Klipp, nyKilde: Kilde, fra: Int, spill: Boolean) {
        lukk()
        if (klipp != k) skjerm.tom()
        igjen.visibility = View.GONE
        klipp = k
        kilde = nyKilde
        maal = fra
        gaar = spill
        melding.text = ""
        melding.translationY = Video.dp(context, Video.HOVEDKNAPP).toFloat()
        midt.visibility = View.INVISIBLE
        bunn.visibility = View.VISIBLE
        laster.visibility = View.VISIBLE
        glider.max = Dagslinje.lengde(k) * 1000
        totalt.text = Dagslinje.tid(glider.max)
        visTid(fra)
        visKontroller()
        start()
    }

    fun spol(ms: Int) {
        maal = ms.coerceIn(0, maxOf(0, glider.max - 1))
        ferdig = false
        visTid(maal)
        hendelser.posisjon(maal)
        val m = spiller ?: return
        if (!klar) return
        if (soker) {
            neste = maal
            return
        }
        soker = true
        m.seekTo(maal.toLong(), MediaPlayer.SEEK_CLOSEST)
    }

    fun stopp(): Int {
        val p = posisjon()
        lukk()
        return p
    }

    fun visFeil(tekst: String) {
        lukk()
        midt.visibility = View.GONE
        bunn.visibility = View.GONE
        laster.visibility = View.GONE
        slor.visibility = View.VISIBLE
        removeCallbacks(skjul)
        igjen.visibility = View.VISIBLE
        melding.translationY = 0f
        melding.text = tekst
    }

    private fun posisjon() = spiller?.takeIf { klar && !soker }?.currentPosition ?: maal

    private fun flateKlar() {
        val m = spiller
        if (m != null) m.setSurface(skjerm.flate) else start()
    }

    private fun start() {
        val flate = skjerm.flate ?: return
        val k = kilde ?: return
        if (spiller != null) return
        val m = MediaPlayer()
        spiller = m
        m.setSurface(flate)
        m.setOnInfoListener { _, hva, _ ->
            if (hva == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) harBilde = true
            false
        }
        m.setOnVideoSizeChangedListener { _, b, h -> skjerm.forhold(b, h) }
        m.setOnSeekCompleteListener {
            soker = false
            val n = neste
            neste = null
            if (n != null) spol(n)
        }
        m.setOnPreparedListener {
            klar = true
            startet = System.currentTimeMillis()
            melding.text = ""
            if (m.duration > 0) glider.max = m.duration
            totalt.text = Dagslinje.tid(glider.max)
            midt.visibility = View.VISIBLE
            laster.visibility = View.GONE
            if (maal > 0 || !gaar) spol(maal)
            if (gaar) gaa()
            visKnapp()
        }
        m.setOnCompletionListener {
            if (kilde?.feil != null) return@setOnCompletionListener hendelser.feil(kilde?.feil)
            gaar = false
            ferdig = true
            visKnapp()
            visKontroller()
            hendelser.nabo(1)
        }
        m.setOnErrorListener { _, _, _ ->
            hendelser.feil(kilde?.feil)
            true
        }
        try {
            m.setDataSource(k)
            m.prepareAsync()
            post(tikk)
        } catch (e: Exception) {
            hendelser.feil(k.feil)
        }
    }

    private fun lukk() {
        removeCallbacks(tikk)
        removeCallbacks(skjul)
        kilde?.close()
        kilde = null
        maal = posisjon()
        spiller?.run {
            setOnErrorListener(null)
            setOnCompletionListener(null)
            release()
        }
        spiller = null
        klar = false
        soker = false
        neste = null
        ferdig = false
        harBilde = false
    }

    private fun gaa() {
        val m = spiller ?: return
        if (!klar) return
        if (ferdig) spol(0)
        gaar = true
        m.start()
        settFart()
        visKnapp()
        visKontroller()
        removeCallbacks(tikk)
        post(tikk)
    }

    private fun bytt() {
        val m = spiller ?: return
        if (!klar) return
        if (!gaar) return gaa()
        gaar = false
        m.pause()
        visKnapp()
        visKontroller()
    }

    private fun hopp(ms: Int) {
        if (!klar) return
        spol(posisjon() + ms)
        visKontroller()
    }

    private fun nesteFart() {
        fart = (fart + 1) % FARTER.size
        fartKnapp.text = FARTER[fart].second
        fartKnapp.contentDescription = "Hastighet ${FARTER[fart].second}"
        if (gaar) settFart()
        visKontroller()
    }

    private fun settFart() {
        val m = spiller ?: return
        try {
            m.playbackParams = m.playbackParams.setSpeed(FARTER[fart].first)
        } catch (e: RuntimeException) {
            fart = 0
            fartKnapp.text = FARTER[0].second
        }
    }

    private fun visKnapp() {
        spill.setImageResource(if (gaar) F.drawable.ic_pause else if (ferdig) F.drawable.ic_reload else F.drawable.ic_play)
        spill.contentDescription = if (gaar) "Pause" else "Spill av"
    }

    private fun visKontroller() {
        slor.visibility = View.VISIBLE
        removeCallbacks(skjul)
        if (gaar) postDelayed(skjul, 3000)
    }

    private fun visTid(ms: Int) {
        naaTekst.text = Dagslinje.tid(ms)
        if (!glider.isPressed) glider.progress = ms
        klokke.text = klipp?.fra?.plusSeconds(ms / 1000L)?.format(DATO).orEmpty()
    }

    private val skjul = Runnable { if (gaar && !glider.isPressed) slor.visibility = View.GONE }

    private val tikk = object : Runnable {
        override fun run() {
            if (spiller == null) return
            if (!klar) {
                val andel = kilde?.andel() ?: 0f
                val mottatt = kilde?.mottatt() ?: 0
                melding.text = when {
                    andel in 0.01f..0.99f -> "Laster ${(andel * 100).toInt()} %"
                    andel == 0f && mottatt > 0 -> "Laster ${String.format(NORSK, "%.1f MB", mottatt / 1e6)}"
                    else -> ""
                }
                postDelayed(this, 200)
                return
            }
            val ms = posisjon()
            glider.secondaryProgress = ((kilde?.andel() ?: 0f) * glider.max).toInt()
            if (gaar && !soker) {
                visTid(ms)
                hendelser.posisjon(ms)
            }
            val naa = System.currentTimeMillis()
            if (ms != sistMs || !gaar) sistFlyttet = naa
            if (gaar && !harBilde && kilde?.ferdig == true && naa - startet > 6000) return hendelser.feil(null)
            if (!gaar || kilde?.ferdig != true) startet = naa
            sistMs = ms
            laster.visibility = if (naa - sistFlyttet > 700) View.VISIBLE else View.GONE
            if (gaar || kilde?.ferdig == false) postDelayed(this, 200)
        }
    }

    private companion object {
        val DATO: DateTimeFormatter = DateTimeFormatter.ofPattern("d. MMM HH:mm:ss", NORSK)
        val FARTER = listOf(1f to "1×", 2f to "2×", 4f to "4×", 0.5f to "0,5×")
    }
}
