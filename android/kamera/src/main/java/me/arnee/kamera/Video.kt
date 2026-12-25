package me.arnee.kamera

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

object VideoTokens {
    const val BAK = 0xFF0F0F12.toInt()
    const val BILDE = 0xFF000000.toInt()
    const val FLATE = 0xFF1C1C21.toInt()
    const val KANT = 0xFF34343C.toInt()
    const val TEKST = 0xFFF3F3F6.toInt()
    const val SVAK = 0xFFA3A3AE.toInt()
    const val AKSENT = 0xFF5AA2FF.toInt()
    const val PA_AKSENT = 0xFF06121F.toInt()
    const val DIREKTE = 0xFFFF5252.toInt()
    const val SLOR = 0x8C000000.toInt()
    const val TRYKK = 0x33FFFFFF

    const val LITE = 8
    const val VANLIG = 16
    const val STOR = 24
    const val KNAPP = 48
    const val HOVEDKNAPP = 64
    const val RUNDING = 12

    const val LITEN_TEKST = 13f
    const val VANLIG_TEKST = 15f
    const val STOR_TEKST = 20f
}

object Video {
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    fun dp(k: Context, v: Int) = (v * k.resources.displayMetrics.density).toInt()

    fun flate(k: Context, farge: Int, runding: Int = VideoTokens.RUNDING, kant: Int? = null) = GradientDrawable().apply {
        setColor(farge)
        cornerRadius = dp(k, runding).toFloat()
        if (kant != null) setStroke(dp(k, 1), kant)
    }

    private fun trykkbar(bunn: Drawable?, maske: Drawable) = RippleDrawable(ColorStateList.valueOf(VideoTokens.TRYKK), bunn, maske)

    fun tekst(k: Context, t: CharSequence, storrelse: Float = VideoTokens.VANLIG_TEKST, fet: Boolean = false, svak: Boolean = false) = TextView(k).apply {
        text = t
        textSize = storrelse
        if (fet) typeface = medium
        setTextColor(if (svak) VideoTokens.SVAK else VideoTokens.TEKST)
    }

    fun rad(k: Context) = LinearLayout(k).apply { gravity = Gravity.CENTER_VERTICAL }

    fun kolonne(k: Context, luft: Int = 0) = LinearLayout(k).apply {
        orientation = LinearLayout.VERTICAL
        if (luft > 0) {
            dividerDrawable = GradientDrawable().apply { setSize(0, dp(k, luft)) }
            showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
        }
    }

    fun ikon(k: Context, bilde: Int, navn: String, side: Int = VideoTokens.KNAPP, bunn: Int? = null, trykk: () -> Unit) = ImageView(k).apply {
        setImageResource(bilde)
        imageTintList = ColorStateList.valueOf(VideoTokens.TEKST)
        scaleType = ImageView.ScaleType.FIT_CENTER
        val px = dp(k, side)
        setPadding(px / 4, px / 4, px / 4, px / 4)
        background = trykkbar(bunn?.let { flate(k, it, side) }, flate(k, VideoTokens.TEKST, side))
        contentDescription = navn
        layoutParams = LinearLayout.LayoutParams(px, px)
        setOnClickListener { trykk() }
    }

    fun knapp(k: Context, t: String, valgt: Boolean = false, trykk: () -> Unit) = tekst(k, t, fet = true).apply {
        gravity = Gravity.CENTER
        isSingleLine = true
        minHeight = dp(k, VideoTokens.KNAPP)
        minWidth = dp(k, VideoTokens.KNAPP)
        setPadding(dp(k, VideoTokens.VANLIG), 0, dp(k, VideoTokens.VANLIG), 0)
        merk(this, valgt)
        setOnClickListener { trykk() }
    }

    fun merk(v: TextView, valgt: Boolean) {
        v.setTextColor(if (valgt) VideoTokens.PA_AKSENT else VideoTokens.TEKST)
        v.background = trykkbar(flate(v.context, if (valgt) VideoTokens.AKSENT else VideoTokens.FLATE), flate(v.context, VideoTokens.TEKST))
        v.isSelected = valgt
    }

    fun valg(k: Context, navn: List<String>, valgt: Int, velg: (Int) -> Unit) = rad(k).apply {
        background = flate(k, VideoTokens.FLATE)
        navn.forEachIndexed { i, n -> addView(knapp(k, n, i == valgt) { if (i != valgt) velg(i) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)) }
    }

    fun felt(k: Context, navn: String, type: Int = InputType.TYPE_CLASS_TEXT) = EditText(k).apply {
        hint = navn
        inputType = type
        isSingleLine = true
        textSize = VideoTokens.VANLIG_TEKST
        typeface = Typeface.DEFAULT
        setTextColor(VideoTokens.TEKST)
        setHintTextColor(VideoTokens.SVAK)
        minHeight = dp(k, VideoTokens.KNAPP)
        val pad = dp(k, VideoTokens.VANLIG)
        setPadding(pad, 0, pad, 0)
        background = flate(k, VideoTokens.FLATE, kant = VideoTokens.KANT)
    }

    fun bred() = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
}
