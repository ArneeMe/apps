package me.arnee.design

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs

object WaddleUi {
    class Palette(val bg: Int, val surface: Int, val border: Int, val text: Int, val muted: Int, val accent: Int, val onAccent: Int)

    fun isDark(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private val dark = Palette(WaddleTokens.Dark.BG, WaddleTokens.Dark.SURFACE, WaddleTokens.Dark.BORDER, WaddleTokens.Dark.TEXT, WaddleTokens.Dark.MUTED, WaddleTokens.Dark.ACCENT, WaddleTokens.Dark.ON_ACCENT)
    private val light = Palette(WaddleTokens.Light.BG, WaddleTokens.Light.SURFACE, WaddleTokens.Light.BORDER, WaddleTokens.Light.TEXT, WaddleTokens.Light.MUTED, WaddleTokens.Light.ACCENT, WaddleTokens.Light.ON_ACCENT)

    fun palette(context: Context): Palette = if (isDark(context)) dark else light

    fun dp(context: Context, value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    private var regular: Typeface? = null
    private var boldFace: Typeface? = null
    private val icons = HashMap<String, Int>()

    fun font(context: Context, bold: Boolean = false): Typeface {
        (if (bold) boldFace else regular)?.let { return it }
        val id = context.resources.getIdentifier(if (bold) "waddle_mono_bold" else "waddle_mono", "font", context.packageName)
        val face = if (id != 0) context.resources.getFont(id) else Typeface.MONOSPACE
        if (bold) boldFace = face else regular = face
        return face
    }

    fun text(context: Context, value: CharSequence, size: Float = WaddleTokens.TEXT_BASE, bold: Boolean = false, muted: Boolean = false) =
        TextView(context).apply {
            text = value
            textSize = size
            typeface = font(context, bold)
            val p = palette(context)
            setTextColor(if (muted) p.muted else p.text)
        }

    private fun gap(context: Context, value: Int, vertical: Boolean) = GradientDrawable().apply {
        if (vertical) setSize(0, dp(context, value)) else setSize(dp(context, value), 0)
    }

    fun column(context: Context, spacing: Int = WaddleTokens.SPACE_3) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        dividerDrawable = gap(context, spacing, true)
        showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
    }

    fun row(context: Context, spacing: Int = WaddleTokens.SPACE_2) = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        dividerDrawable = gap(context, spacing, false)
        showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
    }

    fun outline(context: Context, fill: Int, stroke: Int) = GradientDrawable().apply {
        setColor(fill)
        setStroke(dp(context, WaddleTokens.BORDER_WIDTH), stroke)
        cornerRadius = dp(context, WaddleTokens.RADIUS_SM).toFloat()
    }

    fun box(context: Context) = column(context).apply {
        val p = palette(context)
        val pad = dp(context, WaddleTokens.SPACE_4)
        background = outline(context, p.surface, p.border)
        setPadding(pad, pad, pad, pad)
    }

    fun button(context: Context, label: String, primary: Boolean = false, onClick: (View) -> Unit) =
        Button(context).apply {
            val p = palette(context)
            text = label
            isAllCaps = false
            stateListAnimator = null
            textSize = WaddleTokens.TEXT_BASE
            typeface = font(context, primary)
            minHeight = dp(context, 48)
            minimumHeight = dp(context, 48)
            setPadding(dp(context, WaddleTokens.SPACE_4), 0, dp(context, WaddleTokens.SPACE_4), 0)
            setTextColor(if (primary) p.onAccent else p.text)
            background = outline(context, if (primary) p.accent else p.bg, if (primary) p.accent else p.border)
            setOnClickListener(onClick)
        }

    fun icon(context: Context, name: String, size: Int = 24, color: Int = palette(context).text) =
        ImageView(context).apply {
            val id = icons.getOrPut(name) { context.resources.getIdentifier("ic_" + name.replace('-', '_'), "drawable", context.packageName) }
            if (id != 0) setImageResource(id)
            imageTintList = ColorStateList.valueOf(color)
            layoutParams = LinearLayout.LayoutParams(dp(context, size), dp(context, size))
        }

    fun divider(context: Context) = View(context).apply {
        setBackgroundColor(palette(context).border)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, WaddleTokens.BORDER_WIDTH))
    }

    fun listRow(context: Context, title: CharSequence, detail: CharSequence? = null, iconName: String? = null) =
        row(context, WaddleTokens.SPACE_3).apply {
            val pad = dp(context, WaddleTokens.SPACE_3)
            setPadding(0, pad, 0, pad)
            if (iconName != null) addView(icon(context, iconName))
            val lines = column(context, WaddleTokens.SPACE_1)
            lines.addView(text(context, title))
            if (detail != null) lines.addView(text(context, detail, WaddleTokens.TEXT_SM, muted = true))
            addView(lines, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }

    private class Screen(context: Context) : ScrollView(context) {
        var page: Any? = null
        var onRefresh: (() -> Unit)? = null
        private var refreshing = false
        private var pulling = false
        private var startX = 0f
        private var startY = 0f
        private var offset = 0f
        private var animator: ValueAnimator? = null
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private val rest = dp(context, WaddleTokens.SPACE_12).toFloat()
        private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette(context).muted
            typeface = font(context)
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, WaddleTokens.TEXT_SM, resources.displayMetrics)
            textAlign = Paint.Align.CENTER
        }

        fun refreshing(value: Boolean) {
            if (refreshing == value) return
            refreshing = value
            if (!pulling) slide(if (value) rest else 0f)
        }

        private fun move(value: Float) {
            offset = value
            getChildAt(0)?.translationY = value
            invalidate()
        }

        private fun slide(to: Float) {
            animator?.cancel()
            animator = ValueAnimator.ofFloat(offset, to).apply {
                duration = WaddleTokens.MOTION_BASE
                addUpdateListener { move(it.animatedValue as Float) }
                start()
            }
        }

        override fun onViewAdded(child: View) {
            super.onViewAdded(child)
            child.translationY = offset
        }

        override fun dispatchTouchEvent(e: MotionEvent): Boolean {
            val refresh = onRefresh ?: return super.dispatchTouchEvent(e)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = e.x
                    startY = e.y
                    pulling = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val y = e.y - startY
                    if (scrollY > 0 && !pulling) {
                        startX = e.x
                        startY = e.y
                    } else if (!pulling && !refreshing && y > slop && y > abs(e.x - startX)) {
                        pulling = true
                        animator?.cancel()
                        val cancel = MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_CANCEL }
                        super.dispatchTouchEvent(cancel)
                        cancel.recycle()
                    }
                    if (pulling) {
                        move((y - slop).coerceIn(0f, rest * 4) / 2)
                        return true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (pulling) {
                    pulling = false
                    val chosen = e.actionMasked == MotionEvent.ACTION_UP && offset >= rest
                    if (chosen) refreshing = true
                    slide(if (chosen) rest else 0f)
                    if (chosen) refresh()
                    return true
                }
            }
            return pulling || super.dispatchTouchEvent(e)
        }

        override fun dispatchDraw(canvas: Canvas) {
            super.dispatchDraw(canvas)
            if (offset <= 0f) return
            val value = if (refreshing) "Oppdaterer" else if (offset >= rest) "Slipp for å oppdatere" else "Dra ned for å oppdatere"
            label.alpha = (255 * minOf(1f, offset / rest)).toInt()
            canvas.drawText(value, width / 2f, paddingTop + offset / 2, label)
        }
    }

    fun refreshable(activity: Activity, refreshing: Boolean, onRefresh: () -> Unit) {
        val screen = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as? Screen ?: return
        screen.onRefresh = onRefresh
        screen.refreshing(refreshing)
    }

    fun screen(activity: Activity, content: View, page: Any? = null) {
        val p = palette(activity)
        (activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as? Screen)?.let { old ->
            old.removeAllViews()
            old.addView(content)
            if (old.page != page) old.scrollTo(0, 0)
            old.page = page
            return
        }
        val pad = dp(activity, WaddleTokens.SPACE_4)
        val scroll = Screen(activity).apply {
            this.page = page
            setBackgroundColor(p.bg)
            addView(content)
            setPadding(pad, pad, pad, pad)
            setOnApplyWindowInsetsListener { view, insets ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(WindowInsets.Type.systemBars())
                    val ime = insets.getInsets(WindowInsets.Type.ime())
                    view.setPadding(pad + bars.left, pad + bars.top, pad + bars.right, pad + maxOf(bars.bottom, ime.bottom))
                } else {
                    @Suppress("DEPRECATION")
                    view.setPadding(pad + insets.systemWindowInsetLeft, pad + insets.systemWindowInsetTop, pad + insets.systemWindowInsetRight, pad + insets.systemWindowInsetBottom)
                }
                insets
            }
        }
        activity.setContentView(scroll)
        activity.window.decorView.setBackgroundColor(p.bg)
        if (Build.VERSION.SDK_INT >= 30) {
            val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            activity.window.insetsController?.setSystemBarsAppearance(if (isDark(activity)) 0 else light, light)
        }
    }
}
