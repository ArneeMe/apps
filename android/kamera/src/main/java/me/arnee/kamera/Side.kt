package me.arnee.kamera

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.view.MotionEvent
import android.view.OrientationEventListener
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import java.util.concurrent.Executor
import me.arnee.design.WaddleUi

open class Side : Activity() {
    var full = false
        private set

    private var laast = false

    private val vinkel by lazy {
        object : OrientationEventListener(this) {
            override fun onOrientationChanged(grader: Int) {
                if (!laast || grader == ORIENTATION_UNKNOWN) return
                val liggende = grader in 60..120 || grader in 240..300
                val staaende = grader !in 30..330
                if (if (full) liggende else staaende) {
                    laast = false
                    folgTelefonen()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        Okt.inne()
        vinkel.enable()
    }

    override fun onStop() {
        vinkel.disable()
        super.onStop()
        Okt.ute()
    }

    open fun kanRotere() = true

    fun folgTelefonen() {
        if (!laast) requestedOrientation = if (kanRotere()) ActivityInfo.SCREEN_ORIENTATION_SENSOR else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    fun <T> hent(gjor: () -> T, ko: Executor = Okt.ko, svar: (Result<T>) -> Unit) = Okt.kjor(ko, gjor) { if (!isDestroyed) svar(it) }

    fun vis(rot: View) {
        rot.setBackgroundColor(WaddleUi.palette(this).bg)
        rot.setOnApplyWindowInsetsListener { v, insets ->
            if (full) {
                v.setPadding(0, 0, 0, 0)
            } else if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                v.setPadding(i.left, i.top, i.right, i.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            }
            insets
        }
        setContentView(rot)
        if (Build.VERSION.SDK_INT >= 30) {
            val lys = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (WaddleUi.isDark(this)) 0 else lys, lys)
        }
        rot.requestApplyInsets()
    }

    open fun visFull(pa: Boolean) {}

    fun byttFull() {
        val pa = !full
        laast = true
        settFull(pa)
        requestedOrientation = if (pa) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    fun folgRotasjon() = settFull(resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)

    override fun onConfigurationChanged(ny: Configuration) {
        super.onConfigurationChanged(ny)
        settFull(ny.orientation == Configuration.ORIENTATION_LANDSCAPE)
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (full) byttFull() else super.onBackPressed()
    }

    private fun settFull(pa: Boolean) {
        full = pa
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.run {
                systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (pa) hide(WindowInsets.Type.systemBars()) else show(WindowInsets.Type.systemBars())
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or if (pa) {
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            } else {
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            }
        }
        visFull(pa)
        window.decorView.requestApplyInsets()
    }

    @SuppressLint("ClickableViewAccessibility")
    fun <V : View> hold(v: V, ned: () -> Unit, opp: () -> Unit): V = v.apply {
        setOnClickListener {
            ned()
            it.postDelayed(opp, 300)
        }
        setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent.requestDisallowInterceptTouchEvent(true)
                    isPressed = true
                    ned()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isPressed = false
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
