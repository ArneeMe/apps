package me.arnee.galleri

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.SurfaceTexture
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.media.MediaPlayer
import android.net.Uri
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi

@SuppressLint("ViewConstructor")
class Film(context: Context, private val uri: Uri, liten: Drawable?, private val synlig: (Boolean) -> Unit) : FrameLayout(context), Blad, TextureView.SurfaceTextureListener {
    private val skjerm = TextureView(context)
    private val forside = ImageView(context)
    private val kontroller = WaddleUi.column(context, 0)
    private val midt = WaddleUi.row(context, WaddleTokens.SPACE_2)
    private val spillKnapp = ikon(context, "play", "Spill av", WaddleTokens.SPACE_12 + WaddleTokens.SPACE_4) { bytt() }
    private val naaTekst = tekst(context, "0:00")
    private val totalt = tekst(context, "0:00")
    private val melding = tekst(context, "")
    private val fartKnapp = flat(context, FARTER[0].second, "Hastighet") { nesteFart() }
    private val glider = SeekBar(context)
    private var spiller: MediaPlayer? = null
    private var flate: Surface? = null
    private var klar = false
    private var gaar = false
    private var ferdig = false
    private var soker = false
    private var neste: Int? = null
    private var maal = 0
    private var fart = 0
    private var framme = false
    private var vises = true
    private var bredde = 0
    private var hoyde = 0
    private var zoom = 1f

    override val opptatt get() = zoom > 1.01f || glider.isPressed

    private val knip = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            val ny = (zoom * d.scaleFactor).coerceIn(1f, 8f)
            val f = ny / zoom
            val x = d.focusX - width / 2f
            val y = d.focusY - height / 2f
            zoom = ny
            flytt(x - (x - skjerm.translationX) * f, y - (y - skjerm.translationY) * f)
            return true
        }
    }).apply { isQuickScaleEnabled = false }

    private val gest = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            visKontroller(!vises)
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

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (zoom > 1f) flytt(skjerm.translationX - dx, skjerm.translationY - dy)
            return true
        }
    })

    init {
        skjerm.surfaceTextureListener = this
        addView(skjerm, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))
        forside.setImageDrawable(liten)
        addView(forside, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(melding, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        midt.addView(flat(context, "-10", "10 sekunder tilbake") { hopp(-10_000) })
        midt.addView(spillKnapp)
        midt.addView(flat(context, "+10", "10 sekunder fram") { hopp(10_000) })
        addView(midt, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        val p = WaddleUi.palette(context)
        glider.progressTintList = ColorStateList.valueOf(p.accent)
        glider.thumb = GradientDrawable().apply {
            setColor(p.text)
            setSize(WaddleUi.dp(context, WaddleTokens.SPACE_3), WaddleUi.dp(context, WaddleTokens.SPACE_6))
        }
        glider.contentDescription = "Spol i videoen"
        glider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(b: SeekBar, ms: Int, fraBruker: Boolean) {
                if (fraBruker) spol(ms)
            }

            override fun onStartTrackingTouch(b: SeekBar) {
                parent.requestDisallowInterceptTouchEvent(true)
                removeCallbacks(skjul)
            }

            override fun onStopTrackingTouch(b: SeekBar) = visKontroller(true)
        })
        val pad = WaddleUi.dp(context, WaddleTokens.SPACE_4)
        kontroller.setBackgroundColor(SLOR)
        kontroller.addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, 0, 0, 0)
            addView(naaTekst)
            addView(tekst(context, " / "))
            addView(totalt)
            addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            addView(fartKnapp)
        })
        kontroller.addView(glider, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        addView(kontroller, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
    }

    fun bunn(px: Int) {
        (kontroller.layoutParams as LayoutParams).bottomMargin = px
        kontroller.requestLayout()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.pointerCount > 1 || zoom > 1f) parent.requestDisallowInterceptTouchEvent(true)
        knip.onTouchEvent(e)
        gest.onTouchEvent(e)
        return true
    }

    override fun onMeasure(b: Int, h: Int) {
        super.onMeasure(b, h)
        if (bredde <= 0 || hoyde <= 0) return
        val s = minOf(measuredWidth / bredde.toFloat(), measuredHeight / hoyde.toFloat())
        skjerm.measure(MeasureSpec.makeMeasureSpec((bredde * s).toInt(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec((hoyde * s).toInt(), MeasureSpec.EXACTLY))
    }

    override fun onSizeChanged(b: Int, h: Int, gb: Int, gh: Int) {
        super.onSizeChanged(b, h, gb, gh)
        zoom = 1f
        flytt(0f, 0f)
    }

    private fun flytt(x: Float, y: Float) {
        val mx = maxOf(0f, (skjerm.width * zoom - width) / 2)
        val my = maxOf(0f, (skjerm.height * zoom - height) / 2)
        skjerm.scaleX = zoom
        skjerm.scaleY = zoom
        skjerm.translationX = x.coerceIn(-mx, mx)
        skjerm.translationY = y.coerceIn(-my, my)
    }

    override fun fram(pa: Boolean) {
        if (framme == pa) return
        framme = pa
        if (pa) start() else lukk()
    }

    override fun slipp() = lukk()

    private fun start() {
        val f = flate ?: return
        if (spiller != null || !framme) return
        val m = MediaPlayer()
        spiller = m
        m.setSurface(f)
        m.setOnVideoSizeChangedListener { _, b, h ->
            bredde = b
            hoyde = h
            requestLayout()
        }
        m.setOnInfoListener { _, hva, _ ->
            if (hva == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) forside.visibility = View.GONE
            false
        }
        m.setOnSeekCompleteListener {
            soker = false
            neste?.let {
                neste = null
                spol(it)
            }
        }
        m.setOnPreparedListener {
            klar = true
            glider.max = maxOf(1, m.duration)
            totalt.text = Media.varighet(m.duration)
            if (maal > 0) spol(maal)
            if (gaar) gaa()
        }
        m.setOnCompletionListener {
            gaar = false
            ferdig = true
            visKnapp()
            visKontroller(true)
        }
        m.setOnErrorListener { _, _, _ ->
            feil()
            true
        }
        try {
            m.setDataSource(context, uri)
            m.prepareAsync()
        } catch (e: Exception) {
            feil()
        }
    }

    private fun feil() {
        lukk()
        midt.visibility = View.GONE
        kontroller.visibility = View.GONE
        melding.text = "Videoen kan ikke spilles av."
    }

    private fun lukk() {
        removeCallbacks(tikk)
        removeCallbacks(skjul)
        if (klar) maal = if (ferdig) 0 else spiller?.currentPosition ?: maal
        spiller?.run {
            setOnErrorListener(null)
            setOnCompletionListener(null)
            release()
        }
        spiller = null
        klar = false
        gaar = false
        ferdig = false
        soker = false
        neste = null
        keepScreenOn = false
        visKnapp()
    }

    fun pause() {
        if (gaar) bytt()
    }

    private fun gaa() {
        val m = spiller
        gaar = true
        visKnapp()
        if (m == null) return start()
        if (!klar) return
        if (ferdig) {
            ferdig = false
            spol(0)
        }
        keepScreenOn = true
        m.start()
        settFart()
        visKontroller(true)
        removeCallbacks(tikk)
        post(tikk)
    }

    private fun bytt() {
        if (!gaar) return gaa()
        gaar = false
        if (klar) spiller?.pause()
        keepScreenOn = false
        visKnapp()
        visKontroller(true)
    }

    private fun spol(ms: Int) {
        maal = ms.coerceIn(0, maxOf(0, glider.max - 1))
        ferdig = false
        visTid(maal)
        val m = spiller ?: return
        if (!klar) return
        if (soker) {
            neste = maal
            return
        }
        soker = true
        forside.visibility = View.GONE
        m.seekTo(maal.toLong(), MediaPlayer.SEEK_CLOSEST)
    }

    private fun hopp(ms: Int) {
        if (!klar) return
        spol((if (soker) maal else spiller?.currentPosition ?: maal) + ms)
        visKontroller(true)
    }

    private fun nesteFart() {
        fart = (fart + 1) % FARTER.size
        fartKnapp.text = FARTER[fart].second
        fartKnapp.contentDescription = "Hastighet ${FARTER[fart].second}"
        if (gaar) settFart()
        visKontroller(true)
    }

    private fun settFart() {
        val m = spiller ?: return
        runCatching { m.playbackParams = m.playbackParams.setSpeed(FARTER[fart].first) }.onFailure {
            fart = 0
            fartKnapp.text = FARTER[0].second
        }
    }

    private fun visKnapp() {
        val navn = if (gaar) "ic_pause" else if (ferdig) "ic_reload" else "ic_play"
        spillKnapp.setImageResource(resources.getIdentifier(navn, "drawable", context.packageName))
        spillKnapp.contentDescription = if (gaar) "Pause" else "Spill av"
    }

    fun visKontroller(pa: Boolean) {
        vises = pa
        midt.visibility = if (pa) View.VISIBLE else View.GONE
        kontroller.visibility = midt.visibility
        synlig(pa)
        removeCallbacks(skjul)
        if (pa && gaar) postDelayed(skjul, 3_000)
    }

    private fun visTid(ms: Int) {
        naaTekst.text = Media.varighet(ms)
        if (!glider.isPressed) glider.progress = ms
    }

    private val skjul = Runnable { if (gaar && !glider.isPressed) visKontroller(false) }

    private val tikk = object : Runnable {
        override fun run() {
            if (!klar || !gaar) return
            if (!soker) spiller?.let { visTid(it.currentPosition) }
            postDelayed(this, 200)
        }
    }

    override fun onSurfaceTextureAvailable(t: SurfaceTexture, b: Int, h: Int) {
        flate = Surface(t)
        start()
    }

    override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, b: Int, h: Int) {}

    override fun onSurfaceTextureUpdated(t: SurfaceTexture) {}

    override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean {
        lukk()
        flate?.release()
        flate = null
        forside.visibility = View.VISIBLE
        return true
    }

    companion object {
        const val SLOR = (WaddleTokens.Dark.BG and 0xFFFFFF) or (0x99 shl 24)
        private val FARTER = listOf(1f to "1×", 2f to "2×", 4f to "4×", 0.5f to "0,5×")

        fun tekst(k: Context, t: String) = WaddleUi.text(k, t, WaddleTokens.TEXT_BASE)

        private fun trykkbar(k: Context, bunn: Drawable?) = WaddleUi.palette(k).let { RippleDrawable(ColorStateList.valueOf(it.muted), bunn, WaddleUi.outline(k, it.text, it.text)) }

        private fun plate(k: Context) = GradientDrawable().apply { setColor(SLOR) }

        fun ikon(k: Context, navn: String, beskrivelse: String, side: Int = WaddleTokens.SPACE_12, trykk: () -> Unit) = WaddleUi.icon(k, navn).apply {
            val px = WaddleUi.dp(k, side)
            setPadding(px / 4, px / 4, px / 4, px / 4)
            background = trykkbar(k, plate(k))
            contentDescription = beskrivelse
            layoutParams = LinearLayout.LayoutParams(px, px)
            setOnClickListener { trykk() }
        }

        private fun flat(k: Context, t: String, navn: String, trykk: () -> Unit): TextView = WaddleUi.text(k, t, bold = true).apply {
            val px = WaddleUi.dp(k, WaddleTokens.SPACE_12)
            gravity = Gravity.CENTER
            minHeight = px
            minWidth = px
            background = trykkbar(k, plate(k))
            contentDescription = navn
            setOnClickListener { trykk() }
        }
    }
}
