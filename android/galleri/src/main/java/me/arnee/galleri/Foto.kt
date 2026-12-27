package me.arnee.galleri

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.OverScroller
import java.util.concurrent.Executors
import me.arnee.design.WaddleTokens

@SuppressLint("ViewConstructor")
class Foto(context: Context, uri: Uri, liten: Drawable?, private val trykk: () -> Unit) : FrameLayout(context), Blad {
    private val bilde = ImageView(context).apply { scaleType = ImageView.ScaleType.MATRIX }
    private val melding = Film.tekst(context, "")
    private val m = Matrix()
    private var grunn = 1f
    private var zoom = 1f
    private var x = 0f
    private var y = 0f
    @Volatile private var borte = false
    private val rulle = OverScroller(context)

    override val opptatt get() = zoom > 1.01f

    private val knip = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            zoomTil(zoom * d.scaleFactor, d.focusX, d.focusY)
            return true
        }
    }).apply { isQuickScaleEnabled = false }

    private val gest = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
            rulle.forceFinished(true)
            return true
        }

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            trykk()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            zoomTil(if (opptatt) 1f else 3f, e.x, e.y)
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (opptatt) {
                x -= dx
                y -= dy
                tegn()
            }
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            if (!opptatt) return false
            rulle.fling(x.toInt(), y.toInt(), vx.toInt(), vy.toInt(), -100_000, 100_000, -100_000, 100_000)
            postOnAnimation(gli)
            return true
        }
    })

    private val gli = object : Runnable {
        override fun run() {
            if (!rulle.computeScrollOffset()) return
            x = rulle.currX.toFloat()
            y = rulle.currY.toFloat()
            tegn()
            if (x.toInt() != rulle.currX && y.toInt() != rulle.currY) rulle.forceFinished(true) else postOnAnimation(this)
        }
    }

    init {
        addView(bilde, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(melding, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        bilde.setImageDrawable(liten)
        val app = context.applicationContext
        val maks = maxOf(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels).coerceIn(2_000, 3_200)
        ko.execute {
            if (borte) return@execute
            val d = runCatching {
                ImageDecoder.decodeDrawable(ImageDecoder.createSource(app.contentResolver, uri)) { dekoder, info, _ ->
                    val lengst = maxOf(info.size.width, info.size.height)
                    if (lengst > maks) dekoder.setTargetSize(maxOf(1, info.size.width * maks / lengst), maxOf(1, info.size.height * maks / lengst))
                }
            }
            hoved.post {
                if (borte) return@post
                d.onSuccess {
                    bilde.setImageDrawable(it)
                    (it as? AnimatedImageDrawable)?.start()
                    tegn()
                }.onFailure { melding.text = "Bildet kan ikke vises." }
            }
        }
    }

    private fun zoomTil(ny: Float, fx: Float, fy: Float) {
        val z = ny.coerceIn(1f, 10f)
        val f = z / zoom
        x = fx - (fx - x) * f
        y = fy - (fy - y) * f
        zoom = z
        tegn()
    }

    private fun tegn() {
        val d = bilde.drawable ?: return
        val b = d.intrinsicWidth.toFloat()
        val h = d.intrinsicHeight.toFloat()
        if (width == 0 || b <= 0 || h <= 0) return
        grunn = minOf(width / b, height / h)
        val s = grunn * zoom
        x = if (b * s <= width) (width - b * s) / 2 else x.coerceIn(width - b * s, 0f)
        y = if (h * s <= height) (height - h * s) / 2 else y.coerceIn(height - h * s, 0f)
        m.setScale(s, s)
        m.postTranslate(x, y)
        bilde.imageMatrix = m
    }

    override fun onSizeChanged(b: Int, h: Int, gb: Int, gh: Int) {
        super.onSizeChanged(b, h, gb, gh)
        zoom = 1f
        tegn()
    }

    override fun onInterceptTouchEvent(e: MotionEvent) = true

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.pointerCount > 1 || opptatt) parent.requestDisallowInterceptTouchEvent(true)
        knip.onTouchEvent(e)
        gest.onTouchEvent(e)
        return true
    }

    override fun fram(pa: Boolean) {
        if (!pa && zoom != 1f) {
            zoom = 1f
            tegn()
        }
    }

    override fun slipp() {
        borte = true
        (bilde.drawable as? AnimatedImageDrawable)?.stop()
        bilde.setImageDrawable(null)
    }

    private companion object {
        val ko = Executors.newFixedThreadPool(2)
        val hoved = Handler(Looper.getMainLooper())
    }
}
