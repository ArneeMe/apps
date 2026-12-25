package me.arnee.kamera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.TypedValue
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import java.time.LocalDate
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi

@SuppressLint("ViewConstructor")
class Tidslinje(context: Context, private val velg: (Int) -> Unit) : View(context) {
    private var dag = LocalDate.now()
    private var klipp = emptyList<Klipp>()
    private var naa = Dagslinje.DOGN / 2f
    private var perTime = Video.dp(context, 160).toFloat()
    private var drar = false
    private val farger = WaddleUi.palette(context)
    private val strek = Paint().apply {
        color = farger.border
        strokeWidth = Video.dp(context, 1).toFloat()
    }
    private val blokk = Paint().apply { color = farger.accent }
    private val markor = Paint().apply {
        color = farger.text
        strokeWidth = Video.dp(context, 2).toFloat()
    }
    private val skrift = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = farger.muted
        typeface = WaddleUi.font(context)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, WaddleTokens.TEXT_SM, resources.displayMetrics)
        textAlign = Paint.Align.CENTER
    }

    private val bevegelse = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            drar = true
            flytt(naa + dx / perTime * 3600)
            return true
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            flytt(naa + (e.x - width / 2f) / perTime * 3600)
            velg(naa.toInt())
            return true
        }
    })

    private val skala = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            perTime = (perTime * d.scaleFactor).coerceIn(width / 24f, Video.dp(context, 3600).toFloat())
            drar = true
            invalidate()
            return true
        }
    })

    init {
        setBackgroundColor(farger.surface)
        contentDescription = "Tidslinje. Klippene står også i lista under."
    }

    fun vis(d: LocalDate, k: List<Klipp>) {
        dag = d
        klipp = k
        invalidate()
    }

    fun sett(sekund: Int) {
        if (!drar) flytt(sekund.toFloat())
    }

    private fun flytt(s: Float) {
        naa = s.coerceIn(0f, Dagslinje.DOGN - 1f)
        invalidate()
    }

    override fun onMeasure(b: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(b), Video.dp(context, 72))

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent.requestDisallowInterceptTouchEvent(true)
        skala.onTouchEvent(e)
        if (!skala.isInProgress) bevegelse.onTouchEvent(e)
        if (e.actionMasked == MotionEvent.ACTION_UP && drar) velg(naa.toInt())
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) drar = false
        return true
    }

    private fun x(sekund: Float) = width / 2f + (sekund - naa) / 3600 * perTime

    override fun onDraw(c: Canvas) {
        val h = height.toFloat()
        val tekstlinje = h - Video.dp(context, 10)
        val bunn = h - Video.dp(context, 30)
        val topp = Video.dp(context, 10).toFloat()
        val minst = Video.dp(context, 3)
        klipp.forEach { k ->
            val s = Dagslinje.sekund(dag, k).toFloat()
            val fra = x(s)
            val til = maxOf(x(s + Dagslinje.lengde(k)), fra + minst)
            if (til >= 0 && fra <= width) c.drawRect(fra, topp, til, bunn, blokk)
        }
        val steg = STEG.first { it / 3600f * perTime >= Video.dp(context, 64) || it == STEG.last() }
        for (s in 0..Dagslinje.DOGN step steg) {
            val x = x(s.toFloat())
            if (x < -perTime || x > width + perTime) continue
            c.drawLine(x, bunn, x, bunn + Video.dp(context, 5), strek)
            c.drawText("%02d:%02d".format(s / 3600, s / 60 % 60), x, tekstlinje, skrift)
        }
        c.drawLine(0f, bunn, width.toFloat(), bunn, strek)
        c.drawLine(width / 2f, 0f, width / 2f, bunn + Video.dp(context, 5), markor)
    }

    private companion object {
        val STEG = listOf(60, 300, 900, 1800, 3600, 7200, 10800, 21600)
    }
}
