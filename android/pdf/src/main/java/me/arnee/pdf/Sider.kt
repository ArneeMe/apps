package me.arnee.pdf

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.OverScroller
import java.util.concurrent.Executor
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi

@SuppressLint("ViewConstructor")
class Sider(context: Context, private val dok: Dokument, private val ko: Executor, private val trykk: () -> Unit, private val byttet: (Int) -> Unit) : View(context) {
    private val hoved = Handler(Looper.getMainLooper())
    private val luft = WaddleUi.dp(context, WaddleTokens.SPACE_2).toFloat()
    private var plan = Oppsett(emptyList(), 1f, luft)
    private var zoom = 1f
    private var x = 0f
    private var y = 0f
    private var naa = -1
    private var ventendeSide = 0
    private var ventendeDel = 0f
    private val bestilt = HashSet<Int>()
    private val bilder = object : LruCache<Int, Bitmap>((Runtime.getRuntime().maxMemory() / 4 / 1024).toInt()) {
        override fun sizeOf(n: Int, b: Bitmap) = b.allocationByteCount / 1024
    }
    private var skarp: Bitmap? = null
    private var skarpX = 0f
    private var skarpY = 0f
    private var skarpZoom = 0f
    private var runde = 0
    @Volatile private var borte = false
    private val maling = Paint(Paint.FILTER_BITMAP_FLAG)
    private val papir = Paint()
    private val rulle = OverScroller(context)
    var topp = 0
    var bunn = 0
    var snudd = false
        set(v) {
            field = v
            maling.colorFilter = if (v) SNU else null
            papir.color = if (v) MORK else Color.WHITE
            invalidate()
        }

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
            zoomTil(if (zoom > 1.05f) 1f else 2.5f, e.x, e.y)
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            flytt(x + dx, y + dy)
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            rulle.fling(x.toInt(), y.toInt(), -vx.toInt(), -vy.toInt(), 0, maksX().toInt(), -topp, maksY().toInt())
            postInvalidateOnAnimation()
            return true
        }
    })

    init {
        papir.color = Color.WHITE
        contentDescription = "Dokumentet"
    }

    private fun maksX() = maxOf(0f, width * zoom - width)
    private fun maksY() = maxOf(-topp.toFloat(), plan.hoyde * zoom - height + bunn)

    private fun flytt(nx: Float, ny: Float) {
        x = nx.coerceIn(0f, maksX())
        y = ny.coerceIn(-topp.toFloat(), maksY())
        val s = plan.side((y + height / 3f) / zoom)
        if (s != naa && width > 0) {
            naa = s
            hoved.post { if (!borte) byttet(s) }
        }
        invalidate()
        hoved.removeCallbacks(skjerp)
        hoved.postDelayed(skjerp, 150)
    }

    private fun zoomTil(ny: Float, fx: Float, fy: Float) {
        val z = ny.coerceIn(1f, 8f)
        val f = z / zoom
        zoom = z
        flytt((x + fx) * f - fx, (y + fy) * f - fy)
    }

    fun plass(): Pair<Int, Float> {
        if (width == 0 || plan.topper.isEmpty()) return ventendeSide to ventendeDel
        val dy = (y + topp) / zoom
        val s = plan.side(dy)
        return s to ((dy - plan.topper[s]) / plan.hoyder[s]).coerceIn(0f, 1f)
    }

    fun ga(side: Int, del: Float = 0f) {
        ventendeSide = side
        ventendeDel = del
        if (width == 0 || plan.topper.isEmpty()) return
        val s = side.coerceIn(0, plan.topper.size - 1)
        rulle.forceFinished(true)
        flytt(x, (plan.topper[s] + plan.hoyder[s] * del) * zoom - topp)
    }

    fun kanter(topp: Int, bunn: Int) {
        if (this.topp == topp && this.bunn == bunn) return
        val (s, d) = plass()
        this.topp = topp
        this.bunn = bunn
        ga(s, d)
    }

    override fun onSizeChanged(b: Int, h: Int, gb: Int, gh: Int) {
        val (s, d) = if (gb == 0) ventendeSide to ventendeDel else {
            val dy = (y + topp) / zoom
            val i = plan.side(dy)
            if (plan.topper.isEmpty()) 0 to 0f else i to ((dy - plan.topper[i]) / plan.hoyder[i]).coerceIn(0f, 1f)
        }
        if (b != gb) {
            bilder.evictAll()
            bestilt.clear()
            runde++
            skarp = null
            plan = Oppsett(dok.storrelser, b.toFloat(), luft)
        }
        ga(s, d)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        knip.onTouchEvent(e)
        if (!knip.isInProgress) gest.onTouchEvent(e)
        return true
    }

    override fun computeScroll() {
        if (rulle.computeScrollOffset()) {
            flytt(rulle.currX.toFloat(), rulle.currY.toFloat())
            postInvalidateOnAnimation()
        }
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(WaddleUi.palette(context).border)
        val synlige = plan.synlige(y / zoom, (y + height) / zoom)
        for (i in synlige) {
            val r = RectF(-x, plan.topper[i] * zoom - y, plan.bredde * zoom - x, (plan.topper[i] + plan.hoyder[i]) * zoom - y)
            c.drawRect(r, papir)
            val b = bilder.get(i)
            if (b != null) c.drawBitmap(b, null, r, maling) else bestill(i)
        }
        skarp?.let { b -> if (skarpZoom == zoom) c.drawBitmap(b, skarpX - x, skarpY - y, maling) }
        for (i in listOf(synlige.last + 1, synlige.first - 1)) if (i in dok.storrelser.indices && bilder.get(i) == null) bestill(i)
    }

    private fun bestill(i: Int) {
        if (!bestilt.add(i)) return
        val b = plan.bredde.toInt().coerceAtLeast(1)
        val h = plan.hoyder[i].toInt().coerceIn(1, b * 6)
        val r = runde
        ko.execute {
            if (borte || r != runde) return@execute
            val bilde = runCatching {
                Bitmap.createBitmap(b, h, Bitmap.Config.ARGB_8888).also {
                    it.eraseColor(Color.WHITE)
                    val (pb, ph) = dok.storrelser[i]
                    dok.tegn(i, it, Matrix().apply { setScale(b.toFloat() / pb, h.toFloat() / ph) })
                }
            }.getOrNull()
            hoved.post {
                if (borte || r != runde) return@post
                if (bilde != null) {
                    bestilt.remove(i)
                    bilder.put(i, bilde)
                }
                invalidate()
            }
        }
    }

    private val skjerp = Runnable {
        if (borte || zoom <= 1.05f || width == 0) {
            skarp = null
            return@Runnable
        }
        val (sx, sy, sz) = Triple(x, y, zoom)
        if (skarp != null && skarpX == sx && skarpY == sy && skarpZoom == sz) return@Runnable
        val p = plan
        val (b, h) = width to height
        ko.execute {
            if (borte || x != sx || y != sy || zoom != sz) return@execute
            val bilde = runCatching {
                Bitmap.createBitmap(b, h, Bitmap.Config.ARGB_8888).also { hele ->
                    val lerret = Canvas(hele)
                    for (i in p.synlige(sy / sz, (sy + h) / sz)) {
                        val oy = p.topper[i] * sz - sy
                        val fra = maxOf(0f, oy).toInt()
                        val til = minOf(h.toFloat(), oy + p.hoyder[i] * sz).toInt()
                        if (til <= fra) continue
                        val del = Bitmap.createBitmap(b, til - fra, Bitmap.Config.ARGB_8888)
                        del.eraseColor(Color.WHITE)
                        val (pb, ph) = dok.storrelser[i]
                        dok.tegn(i, del, Matrix().apply {
                            setScale(p.bredde * sz / pb, p.hoyder[i] * sz / ph)
                            postTranslate(-sx, oy - fra)
                        })
                        lerret.drawBitmap(del, 0f, fra.toFloat(), null)
                        del.recycle()
                    }
                }
            }.getOrNull() ?: return@execute
            hoved.post {
                if (borte || zoom != sz) return@post
                skarp = bilde
                skarpX = sx
                skarpY = sy
                skarpZoom = sz
                invalidate()
            }
        }
    }

    fun slipp() {
        borte = true
        hoved.removeCallbacks(skjerp)
        bilder.evictAll()
        skarp = null
    }

    private companion object {
        const val R = 0.383f
        const val G = 1.287f
        const val B = 0.13f
        val MORK = Color.rgb(13, 13, 13)
        val SNU = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(0.9f - R, -G, -B, 0f, 242f, -R, 0.9f - G, -B, 0f, 242f, -R, -G, 0.9f - B, 0f, 242f, 0f, 0f, 0f, 1f, 0f)))
    }
}
