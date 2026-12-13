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
    companion object {
        private var synlige = 0
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onStart() {
        super.onStart()
        if (synlige++ == 0) Laas.inne()
    }

    override fun onResume() {
        super.onResume()
        if (this !is LaasActivity && Laas.lukket(this)) startActivity(Intent(this, LaasActivity::class.java))
    }

    override fun onStop() {
        super.onStop()
        if (--synlige == 0) Laas.ute()
    }

    fun side(rot: View) {
        val p = WaddleUi.palette(this)
        val pad = WaddleUi.dp(this, WaddleTokens.SPACE_4)
        rot.setBackgroundColor(p.bg)
        rot.setPadding(pad, pad, pad, pad)
        var tastatur = false
        rot.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                val ime = insets.getInsets(WindowInsets.Type.ime())
                v.setPadding(pad + bars.left, pad + bars.top, pad + bars.right, pad + maxOf(bars.bottom, ime.bottom))
                val apent = ime.bottom > 0
                if (apent && !tastatur && v is ScrollView) v.post {
                    v.findFocus()?.let { f ->
                        val r = Rect(0, 0, f.width, f.height)
                        v.offsetDescendantRectToMyCoords(f, r)
                        val bunn = v.scrollY + v.height - v.paddingBottom
                        if (r.bottom > bunn) v.scrollBy(0, r.bottom - bunn + pad)
                    }
                }
                tastatur = apent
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
}
