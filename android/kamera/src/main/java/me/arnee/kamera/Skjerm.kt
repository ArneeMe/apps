package me.arnee.kamera

import android.content.Context
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.FrameLayout

open class Skjerm(context: Context, private val klar: () -> Unit, private val borte: () -> Unit) : FrameLayout(context), SurfaceHolder.Callback {
    private val flate = SurfaceView(context)
    private var bredde = 16
    private var hoyde = 9

    var holder: SurfaceHolder? = null
        private set

    init {
        setBackgroundColor(VideoTokens.BILDE)
        addView(flate, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))
        flate.holder.addCallback(this)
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
        flate.measure(
            MeasureSpec.makeMeasureSpec(fb, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(minOf(h, fb * hoyde / bredde), MeasureSpec.EXACTLY),
        )
    }

    override fun surfaceCreated(h: SurfaceHolder) {
        holder = h
        klar()
    }

    override fun surfaceChanged(h: SurfaceHolder, format: Int, b: Int, hoy: Int) {}

    override fun surfaceDestroyed(h: SurfaceHolder) {
        holder = null
        borte()
    }
}
