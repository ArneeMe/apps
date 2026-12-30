package me.arnee.hjem

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PorterDuff
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.RemoteViews
import android.widget.TextView
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi

class Vert(private val k: Context) : AppWidgetHost(k, WIDGETVERT) {
    override fun onCreateView(c: Context, id: Int, info: AppWidgetProviderInfo?): AppWidgetHostView = WaddleWidget(c, "$id" in Lager(k).egneFarger)
}

enum class Bilde { TOMT, IKON, FLATE, MOTIV }

class WaddleWidget(k: Context, private val urort: Boolean = false) : AppWidgetHostView(k) {
    private val lister = HashSet<View>()
    private var ustilt = true

    override fun updateAppWidget(v: RemoteViews?) {
        super.updateAppWidget(v)
        ustilt = true
        if (width > 0) stil()
    }

    override fun onLayout(endret: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(endret, l, t, r, b)
        if (endret) ustilt = true
        stil()
    }

    private fun stil() {
        if (!ustilt || width == 0) return
        ustilt = false
        if (!urort) for (i in 0 until childCount) runCatching { stil(getChildAt(i)) }
    }

    private fun stor(v: View) = v.width.toLong() * v.height > width.toLong() * height * 6 / 10

    private fun stil(v: View) {
        v.clipToOutline = false
        v.background?.let { bakgrunn(v, it) }
        when (v) {
            is TextView -> tekst(v)
            is ImageView -> bilde(v)
            is ProgressBar -> {
                v.progressTintList = ColorStateList.valueOf(WaddleTokens.Dark.ACCENT)
                v.indeterminateTintList = v.progressTintList
                v.progressBackgroundTintList = ColorStateList.valueOf(Farger.PLATEKANT)
            }
            is ViewGroup -> {
                if (v is AbsListView && lister.add(v)) v.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                    ustilt = true
                    stil()
                }
                for (i in 0 until v.childCount) stil(v.getChildAt(i))
            }
        }
    }

    private fun bakgrunn(v: View, d: Drawable) {
        if (v.width == 0 || v.height == 0 || d is Ramme) return
        val p = prove(d, v.width, v.height)
        if (p.count { it ushr 24 > 60 } < p.size / 10) return
        if (stor(v)) v.setBackgroundColor(WaddleTokens.Dark.BG) else if (slag(p) != Bilde.MOTIV) v.background = Ramme(v.context)
    }

    private fun tekst(v: TextView) {
        val f = v.currentTextColor
        if (f != WaddleTokens.Dark.TEXT && f != WaddleTokens.Dark.MUTED) v.setTextColor(if (dempet(f)) WaddleTokens.Dark.MUTED else WaddleTokens.Dark.TEXT)
        val fet = v.typeface?.isBold == true
        v.typeface = WaddleUi.font(v.context, fet)
        v.letterSpacing = -.05f
        v.compoundDrawableTintList = ColorStateList.valueOf(WaddleTokens.Dark.TEXT)
    }

    private fun bilde(v: ImageView) {
        val d = v.drawable ?: return
        if (v.width == 0 || v.height == 0) return
        val b = if (d.intrinsicWidth > 0) d.intrinsicWidth else v.width
        val h = if (d.intrinsicHeight > 0) d.intrinsicHeight else v.height
        when (slag(prove(d, b, h))) {
            Bilde.IKON -> v.setColorFilter(WaddleTokens.Dark.TEXT, PorterDuff.Mode.SRC_IN)
            Bilde.FLATE -> if (stor(v)) v.setColorFilter(WaddleTokens.Dark.BG, PorterDuff.Mode.SRC_IN)
            else -> if (v.colorFilter != null) v.clearColorFilter()
        }
    }

    private fun prove(d: Drawable, b: Int, h: Int): IntArray {
        val p = IntArray(SIDE * SIDE)
        val kart = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val for0 = d.copyBounds()
        val filter = d.colorFilter
        d.colorFilter = null
        d.setBounds(0, 0, b, h)
        Canvas(kart).run {
            scale(SIDE / b.toFloat(), SIDE / h.toFloat())
            d.draw(this)
        }
        d.bounds = for0
        d.colorFilter = filter
        kart.getPixels(p, 0, SIDE, 0, 0, SIDE, SIDE)
        kart.recycle()
        return p
    }

    private class Ramme(k: Context) : android.graphics.drawable.LayerDrawable(arrayOf(WaddleUi.outline(k, WaddleTokens.Dark.BG, Farger.PLATEKANT)))

    companion object {
        private const val SIDE = 24

        private fun lys(f: Int) = ((f shr 16 and 255) * .3 + (f shr 8 and 255) * .59 + (f and 255) * .11) / 255

        private fun metning(f: Int) = listOf(f shr 16 and 255, f shr 8 and 255, f and 255).let { it.max() - it.min() }

        fun dempet(f: Int) = f ushr 24 < 200 || lys(f) in .3..0.7 && metning(f) < 60

        fun slag(p: IntArray): Bilde {
            val synlig = p.filter { it ushr 24 > 127 }
            if (synlig.size < p.size / 50) return Bilde.TOMT
            val snitt = listOf(16, 8, 0).map { s -> synlig.sumOf { it shr s and 255 } / synlig.size }
            val avvik = synlig.sumOf { f -> listOf(16, 8, 0).withIndex().sumOf { (i, s) -> kotlin.math.abs((f shr s and 255) - snitt[i]) } } / synlig.size
            return if (avvik > 36) Bilde.MOTIV else if (synlig.size > p.size * .9) Bilde.FLATE else Bilde.IKON
        }
    }
}
