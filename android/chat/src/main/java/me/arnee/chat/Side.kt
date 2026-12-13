package me.arnee.chat

import android.app.Activity
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.ScrollView
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi

open class Side : Activity() {
    val under = HashMap<View, View>()

    private object Teller {
        var synlige = 0
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onStart() {
        super.onStart()
        if (Teller.synlige++ == 0) Laas.inne()
    }

    override fun onResume() {
        super.onResume()
        if (this !is LaasActivity && Laas.lukket(this)) startActivity(Intent(this, LaasActivity::class.java))
    }

    override fun onStop() {
        super.onStop()
        if (--Teller.synlige == 0) Laas.ute()
    }

    fun side(rot: View) {
        val p = WaddleUi.palette(this)
        val pad = WaddleUi.dp(this, WaddleTokens.SPACE_4)
        rot.setBackgroundColor(p.bg)
        rot.setPadding(pad, pad, pad, pad)
        var tastatur = 0
        rot.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                val ime = insets.getInsets(WindowInsets.Type.ime())
                v.setPadding(pad + bars.left, pad + bars.top, pad + bars.right, pad + maxOf(bars.bottom, ime.bottom))
                if (ime.bottom > 0 && ime.bottom != tastatur && v is ScrollView) etterLayout(v) { visFokus(v, pad) }
                tastatur = ime.bottom
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(pad + insets.systemWindowInsetLeft, pad + insets.systemWindowInsetTop, pad + insets.systemWindowInsetRight, pad + insets.systemWindowInsetBottom)
            }
            insets
        }
        setContentView(rot)
        window.decorView.setBackgroundColor(p.bg)
        if (Build.VERSION.SDK_INT >= 30) {
            val lys = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (WaddleUi.isDark(this)) 0 else lys, lys)
        }
        rot.requestApplyInsets()
    }

    fun rulle(innhold: View) = ScrollView(this).apply { addView(innhold) }

    private fun etterLayout(v: View, gjor: () -> Unit) {
        v.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                v.viewTreeObserver.removeOnPreDrawListener(this)
                gjor()
                return true
            }
        })
        v.requestLayout()
    }

    fun visFokus(v: ScrollView, pad: Int = WaddleUi.dp(this, WaddleTokens.SPACE_4)) {
        val f = v.findFocus() ?: return
        val r = Rect(0, 0, f.width, f.height)
        v.offsetDescendantRectToMyCoords(f, r)
        val under = under[f]?.let { u ->
            val ru = Rect(0, 0, u.width, u.height)
            v.offsetDescendantRectToMyCoords(u, ru)
            ru.bottom
        } ?: r.bottom
        val bunn = v.scrollY + v.height - v.paddingBottom
        val mal = minOf(maxOf(r.bottom, under), r.top + v.height - v.paddingTop - v.paddingBottom)
        if (mal > bunn) v.scrollBy(0, mal - bunn + pad)
    }

}
