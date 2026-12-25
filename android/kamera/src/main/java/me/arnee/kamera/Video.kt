package me.arnee.kamera

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.drawable.Drawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler
import me.arnee.felles.R as F

object Video {
    const val SLOR = (WaddleTokens.Dark.BG and 0xFFFFFF) or (0x99 shl 24)
    const val KNAPP = WaddleTokens.SPACE_12
    const val HOVEDKNAPP = KNAPP + WaddleTokens.SPACE_4

    fun dp(k: Context, v: Int) = WaddleUi.dp(k, v)

    fun farger(k: Context) = WaddleUi.palette(k)

    fun mork(k: Context): Context = ContextThemeWrapper(k, F.style.Waddle).apply {
        applyOverrideConfiguration(Configuration().apply { uiMode = Configuration.UI_MODE_NIGHT_YES })
    }

    private fun trykkbar(k: Context, bunn: Drawable?) =
        RippleDrawable(ColorStateList.valueOf(farger(k).muted), bunn, WaddleUi.outline(k, farger(k).text, farger(k).text))

    fun tekst(k: Context, t: CharSequence, storrelse: Float = WaddleTokens.TEXT_BASE, fet: Boolean = false, svak: Boolean = false) =
        WaddleUi.text(k, t, storrelse, fet, svak)

    fun merke(k: Context, t: String) = tekst(k, t, WaddleTokens.TEXT_SM, fet = true).apply {
        val pad = dp(k, WaddleTokens.SPACE_2)
        setBackgroundColor(SLOR)
        setPadding(pad, pad / 2, pad, pad / 2)
    }

    fun rad(k: Context) = LinearLayout(k).apply { gravity = Gravity.CENTER_VERTICAL }

    fun kolonne(k: Context, luft: Int = 0) = WaddleUi.column(k, luft)

    fun ikon(k: Context, bilde: Int, navn: String, side: Int = KNAPP, bunn: Drawable? = null, trykk: () -> Unit) = ImageView(k).apply {
        setImageResource(bilde)
        imageTintList = ColorStateList.valueOf(farger(k).text)
        scaleType = ImageView.ScaleType.FIT_CENTER
        val px = dp(k, side)
        setPadding(px / 4, px / 4, px / 4, px / 4)
        background = trykkbar(k, bunn)
        contentDescription = navn
        layoutParams = LinearLayout.LayoutParams(px, px)
        setOnClickListener { trykk() }
    }

    fun knapp(k: Context, t: String, valgt: Boolean = false, trykk: () -> Unit) = tekst(k, t, fet = valgt).apply {
        gravity = Gravity.CENTER
        isSingleLine = true
        minHeight = dp(k, KNAPP)
        minWidth = dp(k, KNAPP)
        setPadding(dp(k, WaddleTokens.SPACE_3), 0, dp(k, WaddleTokens.SPACE_3), 0)
        merk(this, valgt)
        setOnClickListener { trykk() }
    }

    fun ikonknapp(k: Context, ikon: Int, t: String, valgt: Boolean, trykk: () -> Unit) = knapp(k, t, trykk = trykk).apply {
        val p = farger(k)
        val side = dp(k, WaddleTokens.SPACE_6)
        setCompoundDrawablesRelative(k.getDrawable(ikon)?.mutate()?.apply {
            setTint(if (valgt) p.accent else p.text)
            setBounds(0, 0, side, side)
        }, null, null, null)
        compoundDrawablePadding = dp(k, WaddleTokens.SPACE_2)
        gravity = Gravity.CENTER_VERTICAL
        isSelected = valgt
    }

    fun flatKnapp(k: Context, t: String, navn: String, trykk: () -> Unit) = tekst(k, t, fet = true).apply {
        gravity = Gravity.CENTER
        minHeight = dp(k, KNAPP)
        minWidth = dp(k, KNAPP)
        background = trykkbar(k, null)
        contentDescription = navn
        setOnClickListener { trykk() }
    }

    fun merk(v: TextView, valgt: Boolean) {
        val p = farger(v.context)
        v.setTextColor(if (valgt) p.onAccent else p.text)
        v.background = trykkbar(v.context, WaddleUi.outline(v.context, if (valgt) p.accent else p.bg, if (valgt) p.accent else p.border))
        v.isSelected = valgt
    }

    fun valg(k: Context, navn: List<String>, valgt: Int, velg: (Int) -> Unit) = WaddleUi.row(k).apply {
        navn.forEachIndexed { i, n -> addView(knapp(k, n, i == valgt) { if (i != valgt) velg(i) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)) }
    }

    fun felt(k: Context, navn: String, type: Int = InputType.TYPE_CLASS_TEXT) = Deler.felt(k, navn).apply {
        inputType = type
        typeface = WaddleUi.font(k)
    }

    fun bred() = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
}
