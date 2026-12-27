package me.arnee.galleri

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.roundToInt
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi

interface Blad {
    val opptatt: Boolean
    fun fram(pa: Boolean)
    fun slipp()
}

@SuppressLint("ViewConstructor")
class Bla(context: Context, private val lag: (Int) -> View, private val byttet: (Int) -> Unit) : FrameLayout(context) {
    private val blader = HashMap<Int, View>()
    private val slop = ViewConfiguration.get(context).scaledPagingTouchSlop
    private val fling = ViewConfiguration.get(context).scaledMinimumFlingVelocity * 4
    private val luft = WaddleUi.dp(context, WaddleTokens.SPACE_4)
    private var antall = 0
    private var forskyvning = 0f
    private var startX = 0f
    private var startY = 0f
    private var drar = false
    private var fart: VelocityTracker? = null
    private var animasjon: ValueAnimator? = null
    var plass = 0
        private set

    val naa get() = blader[plass]

    fun sett(antall: Int, plass: Int) {
        animasjon?.cancel()
        blader.values.forEach { (it as Blad).slipp() }
        blader.clear()
        removeAllViews()
        this.antall = antall
        this.plass = plass.coerceIn(0, maxOf(0, antall - 1))
        forskyvning = 0f
        if (antall > 0) ordne()
    }

    fun slipp() = blader.values.forEach { (it as Blad).slipp() }

    private fun ordne() {
        val skal = (plass - 1..plass + 1).filter { it in 0 until antall }
        (blader.keys - skal.toSet()).toList().forEach { i ->
            blader.remove(i)?.let {
                (it as Blad).slipp()
                removeView(it)
            }
        }
        skal.forEach { i -> if (i !in blader) blader[i] = lag(i).also { addView(it, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) } }
        blader.forEach { (i, v) -> (v as Blad).fram(i == plass) }
        flytt()
        byttet(plass)
    }

    private fun flytt() = blader.forEach { (i, v) ->
        v.translationX = (i - plass) * (width + luft) + forskyvning
        v.visibility = if (abs(v.translationX) < width + luft || width == 0 && i == plass) View.VISIBLE else View.INVISIBLE
    }

    override fun onSizeChanged(b: Int, h: Int, gb: Int, gh: Int) {
        super.onSizeChanged(b, h, gb, gh)
        forskyvning = 0f
        flytt()
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = e.x
                startY = e.y
                drar = false
                fart?.recycle()
                fart = VelocityTracker.obtain()
            }
            MotionEvent.ACTION_POINTER_DOWN -> startX = Float.NaN
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - startX
                if (!startX.isNaN() && animasjon?.isRunning != true && abs(dx) > slop && abs(dx) > abs(e.y - startY) * 1.5f && (naa as? Blad)?.opptatt != true) {
                    drar = true
                    startX = e.x
                }
            }
        }
        fart?.addMovement(e)
        return drar
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        fart?.addMovement(e)
        if (!drar) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - startX
                val kant = plass == 0 && dx > 0 || plass == antall - 1 && dx < 0
                forskyvning = if (kant) dx / 4 else dx
                flytt()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                drar = false
                val v = fart?.run {
                    computeCurrentVelocity(1_000)
                    xVelocity
                } ?: 0f
                val steg = when {
                    e.actionMasked == MotionEvent.ACTION_CANCEL -> 0
                    v < -fling && forskyvning < 0 -> 1
                    v > fling && forskyvning > 0 -> -1
                    else -> -(forskyvning / maxOf(1, width)).roundToInt()
                }
                ga(steg)
            }
        }
        return true
    }

    fun ga(steg: Int) {
        val til = steg.coerceIn(-1, 1).takeIf { plass + it in 0 until antall } ?: 0
        val slutt = -til * (width + luft).toFloat()
        animasjon?.cancel()
        animasjon = ValueAnimator.ofFloat(forskyvning, slutt).apply {
            duration = WaddleTokens.MOTION_BASE
            addUpdateListener {
                forskyvning = it.animatedValue as Float
                flytt()
                if (it.animatedFraction >= 1f) {
                    plass += til
                    forskyvning = 0f
                    if (til != 0) ordne() else flytt()
                }
            }
            start()
        }
    }
}
