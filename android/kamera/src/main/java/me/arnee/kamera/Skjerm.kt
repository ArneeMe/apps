package me.arnee.kamera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.Surface
import android.view.TextureView
import android.widget.FrameLayout
import me.arnee.design.WaddleTokens

@SuppressLint("ViewConstructor")
class Skjerm(context: Context, private val klar: () -> Unit, private val borte: () -> Unit) : FrameLayout(context), TextureView.SurfaceTextureListener {
    private val bilde = TextureView(context)
    private var bredde = 16
    private var hoyde = 9
    private var zoom = 1f

    var harBilde = false
        private set

    var flate: Surface? = null
        private set

    private val knip = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            val ny = (zoom * d.scaleFactor).coerceIn(1f, 8f)
            val f = ny / zoom
            val x = d.focusX - width / 2f
            val y = d.focusY - height / 2f
            zoom = ny
            flytt(x - (x - bilde.translationX) * f, y - (y - bilde.translationY) * f)
            return true
        }
    }).apply { isQuickScaleEnabled = false }

    private val dra = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (zoom > 1f) flytt(bilde.translationX - dx, bilde.translationY - dy)
            return true
        }
    })

    init {
        setBackgroundColor(WaddleTokens.Dark.BG)
        addView(bilde, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))
        bilde.surfaceTextureListener = this
        bilde.alpha = 0f
    }

    fun gest(e: MotionEvent) {
        if (e.pointerCount > 1 || zoom > 1f) parent.requestDisallowInterceptTouchEvent(true)
        knip.onTouchEvent(e)
        dra.onTouchEvent(e)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        gest(e)
        return true
    }

    fun tom() {
        nullstill()
        harBilde = false
        bilde.alpha = 0f
    }

    fun nullstill() {
        zoom = 1f
        flytt(0f, 0f)
    }

    private fun flytt(x: Float, y: Float) {
        val mx = maxOf(0f, (bilde.width * zoom - width) / 2)
        val my = maxOf(0f, (bilde.height * zoom - height) / 2)
        bilde.scaleX = zoom
        bilde.scaleY = zoom
        bilde.translationX = x.coerceIn(-mx, mx)
        bilde.translationY = y.coerceIn(-my, my)
    }

    fun forhold(b: Int, h: Int) {
        if (b <= 0 || h <= 0) return
        bredde = b
        hoyde = h
        requestLayout()
    }

    override fun onMeasure(breddeSpec: Int, hoydeSpec: Int) {
        val b = MeasureSpec.getSize(breddeSpec)
        val h = if (MeasureSpec.getMode(hoydeSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(hoydeSpec)
        } else {
            minOf(b * hoyde / bredde, resources.displayMetrics.heightPixels / 2)
        }
        super.onMeasure(MeasureSpec.makeMeasureSpec(b, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
        val fb = minOf(b, h * bredde / hoyde)
        bilde.measure(
            MeasureSpec.makeMeasureSpec(fb, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(minOf(h, fb * hoyde / bredde), MeasureSpec.EXACTLY),
        )
    }

    override fun onSizeChanged(b: Int, h: Int, gb: Int, gh: Int) {
        super.onSizeChanged(b, h, gb, gh)
        nullstill()
    }

    override fun onSurfaceTextureAvailable(t: SurfaceTexture, b: Int, h: Int) {
        flate = Surface(t)
        klar()
    }

    override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, b: Int, h: Int) {}

    override fun onSurfaceTextureUpdated(t: SurfaceTexture) {
        bilde.alpha = 1f
        harBilde = true
    }

    override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean {
        val f = flate
        flate = null
        borte()
        f?.release()
        return true
    }
}
