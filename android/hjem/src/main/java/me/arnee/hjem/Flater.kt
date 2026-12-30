package me.arnee.hjem

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.PowerManager
import android.provider.Settings
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi

fun Context.dp(v: Int) = WaddleUi.dp(this, v)

class SceneFlate(context: Context, private val fugl: List<String>) : View(context) {
    private val ingen = Paint().apply { isFilterBitmap = false }
    private val maal = Rect()
    val punkt = maxOf(1, (3 * resources.displayMetrics.density).toInt())
    var scene: Scene? = null
        private set
    var klargjor: (Scene) -> Unit = {}
    var paaTikk: (Int) -> Unit = {}
    var rest = 0
    private var gaar = false
    private var teller = 0
    private val tikk = object : Runnable {
        override fun run() {
            teller++
            oppdater(true)
            paaTikk(teller)
            if (gaar) postDelayed(this, if (scene?.rolig == true) 1_000 else 50)
        }
    }

    override fun onSizeChanged(b: Int, h: Int, gb: Int, gh: Int) {
        if (b == 0 || h == 0) return
        scene = Scene(fugl, (b + punkt - 1) / punkt, h / punkt)
        sjekkRo()
        oppdater()
        val bredde = scene!!.bredde
        val flate = h / punkt
        Thread {
            val prove = Scene(fugl, bredde, flate)
            for (i in 0..160) {
                prove.stup = if (i < 90) i / 90f else 0f
                prove.dyp = (Scene.kamera(prove.stup) * flate).toInt()
                prove.side = if (i < 90) 0 else (i - 90) * bredde / 70
                prove.vaer = Vaer(Slag.entries[i % Slag.entries.size], 0, 5)
                prove.tegn(i % 3 == 0)
            }
        }.apply { priority = Thread.MIN_PRIORITY }.start()
    }

    fun oppdater(steg: Boolean = false) {
        val s = scene ?: return
        klargjor(s)
        s.tegn(steg)
        invalidate()
    }

    private fun sjekkRo() {
        val uten = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        scene?.rolig = uten || context.getSystemService(PowerManager::class.java).isPowerSaveMode
    }

    fun start() {
        sjekkRo()
        gaar = true
        removeCallbacks(tikk)
        post(tikk)
    }

    fun stopp() {
        gaar = false
        removeCallbacks(tikk)
    }

    override fun onDraw(c: Canvas) {
        val s = scene ?: return
        maal.set(0, -rest, s.bredde * punkt, s.hoyde * punkt - rest)
        c.drawBitmap(s.bilde, null, maal, ingen)
    }
}

class Rot(context: Context) : FrameLayout(context) {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var x0 = 0f
    private var y0 = 0f
    private var retning = 0
    private var sperret = false
    var sisteX = 0f
        private set
    var sisteY = 0f
        private set
    var fanger: (Float, Float) -> View? = { _, _ -> null }
    private var fanget: View? = null
    var drar: ((MotionEvent) -> Unit)? = null
        set(v) {
            field = v
            if (v != null) {
                val a = MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, sisteX, sisteY, 0)
                super.dispatchTouchEvent(a)
                a.recycle()
            }
        }
    var kanDykke: (Float, Float) -> Boolean = { _, _ -> false }
    var dykk: (Float, Float?) -> Unit = { _, _ -> }
    var side: (Float, Float?) -> Unit = { _, _ -> }
    private var fart: VelocityTracker? = null

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        sisteX = e.x
        sisteY = e.y
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            fart?.recycle()
            fart = VelocityTracker.obtain()
        }
        fart?.addMovement(e)
        drar?.let {
            it(e)
            return true
        }
        if (e.actionMasked == MotionEvent.ACTION_DOWN) fanget = fanger(e.x, e.y)
        fanget?.let {
            e.offsetLocation(-it.left.toFloat(), -it.top.toFloat())
            return it.dispatchTouchEvent(e)
        }
        return super.dispatchTouchEvent(e)
    }

    fun slipp() {
        retning = 0
        sperret = true
    }

    private fun begynner(e: MotionEvent): Boolean {
        if (sperret || retning != 0) return retning != 0
        val dx = e.x - x0
        val dy = e.y - y0
        if (hypot(dx, dy) < slop) return false
        retning = if (!kanDykke(x0, y0)) 0 else if (dy < 0 && -dy > abs(dx)) OPP else if (dx < 0 && -dx > abs(dy)) VENSTRE else 0
        sperret = retning == 0
        return !sperret
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = e.x
                y0 = e.y
                retning = 0
                sperret = false
            }
            MotionEvent.ACTION_MOVE -> return begynner(e)
        }
        return false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (begynner(e)) if (retning == OPP) dykk(y0 - e.y, null) else side(x0 - e.x, null)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (retning != 0) {
                fart?.computeCurrentVelocity(1_000)
                val slapp = e.actionMasked == MotionEvent.ACTION_UP
                if (retning == OPP) dykk(if (slapp) y0 - e.y else 0f, if (slapp) -(fart?.yVelocity ?: 0f) else 0f)
                else side(if (slapp) x0 - e.x else 0f, if (slapp) -(fart?.xVelocity ?: 0f) else 0f)
                retning = 0
            }
        }
        return true
    }

    private companion object {
        const val OPP = 1
        const val VENSTRE = 2
    }
}

class Verksted(context: Context, private val hjem: (Float, Float?) -> Unit) : ScrollView(context) {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var x0 = 0f
    private var y0 = 0f
    private var drar = false
    private var sperret = false
    private var fart: VelocityTracker? = null

    init {
        isVerticalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
    }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        val u = MotionEvent.obtain(e).apply { setLocation(e.rawX, e.rawY) }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = e.rawX
                y0 = e.rawY
                drar = false
                sperret = false
                fart?.recycle()
                fart = VelocityTracker.obtain()
            }
            MotionEvent.ACTION_MOVE -> if (!drar && !sperret && hypot(e.rawX - x0, e.rawY - y0) > slop) {
                drar = e.rawX > x0 && e.rawX - x0 > abs(e.rawY - y0)
                sperret = !drar
                if (drar) {
                    val a = MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_CANCEL }
                    super.dispatchTouchEvent(a)
                    a.recycle()
                }
            }
        }
        fart?.addMovement(u)
        u.recycle()
        if (!drar) return super.dispatchTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> hjem(e.rawX - x0, null)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                fart?.computeCurrentVelocity(1_000)
                hjem(e.rawX - x0, if (e.actionMasked == MotionEvent.ACTION_UP) fart?.xVelocity ?: 0f else 0f)
                drar = false
            }
        }
        return true
    }
}

class Hav(context: Context, private val opp: () -> Unit) : ScrollView(context) {
    private var y0 = Float.NaN

    init {
        isVerticalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
    }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> y0 = if (scrollY == 0) e.rawY else Float.NaN
            MotionEvent.ACTION_MOVE -> if (!y0.isNaN() && scrollY == 0 && e.rawY - y0 > context.dp(56)) {
                y0 = Float.NaN
                opp()
            }
        }
        return super.dispatchTouchEvent(e)
    }
}

@SuppressLint("ViewConstructor")
class Snor(context: Context) : HorizontalScrollView(context) {
    private val maling = Paint()
    var farge = 0
        set(v) {
            field = v
            invalidate()
        }
    val rad = object : LinearLayout(context) {
        override fun dispatchDraw(c: Canvas) {
            val y = context.dp(6).toFloat()
            maling.color = farge
            c.drawRect(0f, y, maxOf(width, this@Snor.width).toFloat(), y + context.dp(WaddleTokens.BORDER_WIDTH), maling)
            super.dispatchDraw(c)
            maling.color = WaddleTokens.Dark.ACCENT
            for (i in 0 until childCount) getChildAt(i).let { if (it.visibility == VISIBLE) (it.left + it.width / 2f).let { x -> c.drawRect(x - context.dp(3), 0f, x + context.dp(3), context.dp(20).toFloat(), maling) } }
        }
    }.apply {
        setPadding(context.dp(20), context.dp(14), context.dp(8), context.dp(8))
        clipToPadding = false
        clipChildren = false
    }

    init {
        isHorizontalScrollBarEnabled = false
        clipChildren = false
        isFillViewport = true
        addView(rad)
    }

    fun svai(n: Int, vind: Int) {
        for (i in 0 until rad.childCount) rad.getChildAt(i).apply {
            pivotX = width / 2f
            pivotY = 0f
            rotation = (sin(n / 18.0 + i * 1.3) * minOf(4.0, .25 + vind * .18)).toFloat()
        }
    }
}

class Styrke(context: Context) : View(context) {
    private val maling = Paint()
    private var naa = 0
    private var maks = 1

    fun sett(t: Pair<Int, Int>) {
        if (t.first == naa && t.second == maks) return
        naa = t.first
        maks = maxOf(1, t.second)
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val ruter = 12
        val fulle = if (naa == 0) 0 else maxOf(1, Math.round(naa * ruter / maks.toFloat()))
        val luft = context.dp(2)
        val b = (width - luft * (ruter - 1)) / ruter.toFloat()
        for (i in 0 until ruter) {
            maling.color = if (i < fulle) WaddleTokens.Dark.ACCENT else Farger.PLATEKANT
            c.drawRect(i * (b + luft), 0f, i * (b + luft) + b, height.toFloat(), maling)
        }
    }
}

class Oppheng(context: Context, private val hold: () -> Unit) : FrameLayout(context) {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var x0 = 0f
    private var y0 = 0f
    private var holdt = false
    private val lang = Runnable {
        holdt = true
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        hold()
    }

    private fun folg(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = e.x
                y0 = e.y
                holdt = false
                postDelayed(lang, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> if (hypot(e.x - x0, e.y - y0) > slop) removeCallbacks(lang)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(lang)
        }
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        folg(e)
        return holdt
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked != MotionEvent.ACTION_DOWN) folg(e)
        return true
    }
}

interface Himmelbruk {
    fun ledig(): Boolean
    fun paaFugl(x: Float, y: Float): Boolean
    fun kakk(x: Float, y: Float)
    fun hold()
    fun pek(rawX: Float, rawY: Float, slipp: Boolean)
    fun skriver()
    fun skrevet(streker: List<Strek>, pauser: List<Long>, sist: Boolean): Boolean
}

@SuppressLint("ViewConstructor")
class TegneFlate(context: Context, private val bruk: Himmelbruk) : View(context) {
    private val maling = Paint()
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val streker = ArrayList<ArrayList<Pair<Float, Float>>>()
    private var naa = ArrayList<Pair<Float, Float>>()
    private var skriver = false
    private var holder = false
    private var avbrutt = false
    private var sist = false
    private val pauser = ArrayList<Long>()
    private var ned = 0L
    private var opp = 0L
    val opptatt get() = streker.isNotEmpty()
    private val tolk = object : Runnable {
        override fun run() {
            if (bruk.skrevet(streker.toList(), pauser.toList(), sist)) {
                tomt()
            } else {
                sist = true
                postDelayed(this, LENGER)
            }
        }
    }
    private val hold = Runnable {
        holder = true
        bruk.hold()
    }

    fun avbryt() {
        removeCallbacks(tolk)
        removeCallbacks(hold)
        avbrutt = true
        tomt()
    }

    private fun tomt() {
        streker.clear()
        pauser.clear()
        invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) avbrutt = !bruk.ledig()
        if (avbrutt) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                removeCallbacks(tolk)
                skriver = false
                holder = false
                naa = arrayListOf(e.x to e.y)
                ned = e.eventTime
                if (streker.isEmpty() && bruk.paaFugl(e.x, e.y)) postDelayed(hold, 260)
            }
            MotionEvent.ACTION_MOVE -> {
                if (holder) {
                    bruk.pek(e.rawX, e.rawY, false)
                    return true
                }
                for (i in 0 until e.historySize) naa += e.getHistoricalX(i) to e.getHistoricalY(i)
                naa += e.x to e.y
                if (!skriver && hypot(e.x - naa[0].first, e.y - naa[0].second) > if (opptatt) slop / 3 else slop) {
                    skriver = true
                    removeCallbacks(hold)
                    streker += naa
                    pauser += ned - opp
                    bruk.skriver()
                }
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(hold)
                if (!skriver && opptatt) {
                    skriver = true
                    streker += naa
                    pauser += ned - opp
                }
                if (skriver) opp = e.eventTime
                if (holder) bruk.pek(e.rawX, e.rawY, true) else if (streker.isNotEmpty()) {
                    sist = false
                    postDelayed(tolk, PAUSE)
                } else bruk.kakk(e.x, e.y)
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(hold)
                tomt()
            }
        }
        return true
    }

    override fun onDraw(c: Canvas) {
        val rute = context.dp(3)
        for ((farge, kant) in listOf(Farger.BLEKK to context.dp(1), WaddleTokens.Dark.ACCENT to 0)) for (s in streker) for (i in s.indices) {
            maling.color = farge
            val (a, b) = s[i]
            val (x, y) = s[maxOf(0, i - 1)]
            val l = maxOf(1, (hypot(a - x, b - y) / rute).toInt())
            for (k in 0 until l) {
                val u = ((x + (a - x) * k / l) / rute).toInt() * rute.toFloat()
                val v = ((y + (b - y) * k / l) / rute).toInt() * rute.toFloat()
                c.drawRect(u - kant, v - kant, u + rute + kant, v + rute + kant, maling)
            }
        }
    }

    private companion object {
        const val PAUSE = 500L
        const val LENGER = 450L
    }
}

class KantFlate(context: Context) : View(context) {
    private val maling = Paint()
    var farge = 0
        set(v) {
            field = v
            invalidate()
        }

    override fun onDraw(c: Canvas) {
        maling.color = farge
        val x = width / 2f
        c.drawRect(x - context.dp(2), 0f, x + context.dp(2), height.toFloat(), maling)
    }

    override fun onLayout(endret: Boolean, l: Int, t: Int, r: Int, b: Int) {
        systemGestureExclusionRects = listOf(Rect(0, 0, width, height))
    }
}
