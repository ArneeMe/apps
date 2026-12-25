package me.arnee.kamera

import android.content.Context
import android.graphics.Color
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.FrameLayout

class Skjerm(context: Context, private val klar: () -> Unit, private val borte: () -> Unit) : FrameLayout(context), SurfaceHolder.Callback {
    private val flate = SurfaceView(context)
    private var bredde = 16
    private var hoyde = 9

    var holder: SurfaceHolder? = null
        private set

    init {
        setBackgroundColor(Color.BLACK)
        addView(flate, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        flate.holder.addCallback(this)
    }

    fun forhold(b: Int, h: Int) {
        if (b <= 0 || h <= 0) return
        bredde = b
        hoyde = h
        requestLayout()
    }

    override fun onMeasure(breddeSpec: Int, hoydeSpec: Int) {
        val plass = MeasureSpec.getSize(breddeSpec)
        val maks = resources.displayMetrics.heightPixels * 3 / 4
        val h = minOf(plass * hoyde / bredde, maks)
        super.onMeasure(
            MeasureSpec.makeMeasureSpec(minOf(plass, h * bredde / hoyde), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY),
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
