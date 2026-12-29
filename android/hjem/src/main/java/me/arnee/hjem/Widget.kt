package me.arnee.hjem

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.widget.RemoteViews
import me.arnee.design.WaddleTokens

class Vert(k: Context) : AppWidgetHost(k, WIDGETVERT) {
    override fun onCreateView(k: Context, id: Int, info: AppWidgetProviderInfo?): AppWidgetHostView = WaddleWidget(k)
}

class WaddleWidget(k: Context) : AppWidgetHostView(k) {
    private val sjekk = Runnable { fargelegg() }
    var egneFarger = false
        set(v) {
            field = v
            fargelegg()
        }

    override fun updateAppWidget(v: RemoteViews?) {
        super.updateAppWidget(v)
        removeCallbacks(sjekk)
        postDelayed(sjekk, 200)
    }

    override fun onLayout(endret: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(endret, l, t, r, b)
        if (!endret) return
        removeCallbacks(sjekk)
        postDelayed(sjekk, 200)
    }

    private fun fargelegg() {
        if (egneFarger) return setLayerType(LAYER_TYPE_NONE, null)
        val (stigning, start) = toner(prove())
        val fra = WaddleTokens.Dark.BG
        val til = WaddleTokens.Dark.TEXT
        fun rad(skift: Int): FloatArray {
            val a = fra shr skift and 255
            val b = (til shr skift and 255) - a
            return floatArrayOf(.3f * stigning * b / 255, .59f * stigning * b / 255, .11f * stigning * b / 255, 0f, a + start * b)
        }
        setLayerType(LAYER_TYPE_HARDWARE, Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(rad(16) + rad(8) + rad(0) + floatArrayOf(0f, 0f, 0f, 1f, 0f))) })
    }

    private fun prove(): IntArray {
        val p = IntArray(BREDDE * HOYDE)
        if (width == 0 || height == 0) return p
        runCatching {
            val b = Bitmap.createBitmap(BREDDE, HOYDE, Bitmap.Config.ARGB_8888)
            Canvas(b).run {
                scale(BREDDE / width.toFloat(), HOYDE / height.toFloat())
                draw(this)
            }
            b.getPixels(p, 0, BREDDE, 0, 0, BREDDE, HOYDE)
        }
        return p
    }

    companion object {
        private const val BREDDE = 48
        private const val HOYDE = 32

        private fun lys(f: Int) = ((f shr 16 and 255) * .3f + (f shr 8 and 255) * .59f + (f and 255) * .11f) / 255

        fun toner(p: IntArray): Pair<Float, Float> {
            val dekket = p.filter { it ushr 24 > 127 }
            if (dekket.isEmpty()) return 1f to 0f
            val bunn = if (dekket.size > p.size / 2) dekket.groupBy { (lys(it) * 15).toInt() }.maxBy { it.value.size }.value.map { lys(it) }.average().toFloat()
            else if (dekket.map { lys(it) }.average() < .5) 1f else 0f
            return if (bunn > .5f) -1 / bunn to 1f else 1 / (1 - bunn) to -bunn / (1 - bunn)
        }
    }
}
