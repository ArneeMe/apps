package me.arnee.kamera

import android.annotation.SuppressLint
import android.app.Activity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import java.util.concurrent.Executor
import me.arnee.design.WaddleUi

open class Side : Activity() {
    val bred get() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    val fyll get() = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

    override fun onStart() {
        super.onStart()
        Okt.inne()
    }

    override fun onStop() {
        super.onStop()
        Okt.ute()
    }

    fun <T> hent(gjor: () -> T, ko: Executor = Okt.ko, svar: (Result<T>) -> Unit) = Okt.kjor(ko, gjor) { if (!isDestroyed) svar(it) }

    fun valg(navn: List<String>, valgt: Int, velg: (Int) -> Unit) = WaddleUi.row(this).apply {
        navn.forEachIndexed { i, n ->
            addView(WaddleUi.button(this@Side, n, primary = i == valgt) { if (i != valgt) velg(i) }.apply { isSelected = i == valgt }, fyll)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun hold(navn: String, ned: () -> Unit, opp: () -> Unit): Button = WaddleUi.button(this, navn) { v ->
        ned()
        v.postDelayed(opp, 300)
    }.apply {
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.parent.requestDisallowInterceptTouchEvent(true)
                    v.isPressed = true
                    ned()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    opp()
                }
            }
            true
        }
        addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}

            override fun onViewDetachedFromWindow(v: View) = opp()
        })
    }
}
