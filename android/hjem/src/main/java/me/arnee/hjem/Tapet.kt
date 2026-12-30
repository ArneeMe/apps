package me.arnee.hjem

import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder

class Tapet : WallpaperService() {
    companion object {
        fun iBruk(k: Context) = runCatching { WallpaperManager.getInstance(k).wallpaperInfo?.packageName == k.packageName }.getOrDefault(false)

        fun velg(k: Activity): Boolean = listOf(
            Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(k, Tapet::class.java)),
            Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER),
        ).any { runCatching { k.startActivity(it) }.isSuccess }
    }

    override fun onCreateEngine(): Engine = Motor()

    private inner class Motor : Engine() {
        private val lager = Lager(this@Tapet)
        private val fugl = resources.openRawResource(R.raw.fugl).bufferedReader().readLines().drop(4).take(24)
        private val punkt = maxOf(1, (3 * resources.displayMetrics.density).toInt())
        private val maling = Paint().apply { isFilterBitmap = false }
        private val maal = Rect()
        private val ko = Handler(Looper.getMainLooper())
        private var scene: Scene? = null
        private var varsel: List<Punkt> = emptyList()
        private var sted = lager.sted
        private val tikk = object : Runnable {
            override fun run() {
                tegn(true)
                if (isVisible) ko.postDelayed(this, 50)
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, b: Int, h: Int) {
            super.onSurfaceChanged(holder, format, b, h)
            scene = Scene(fugl, (b + punkt - 1) / punkt, h / punkt)
            hent()
            tegn(false)
        }

        override fun onVisibilityChanged(synlig: Boolean) {
            ko.removeCallbacks(tikk)
            if (!synlig) return
            hent()
            ko.post(tikk)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            ko.removeCallbacks(tikk)
            scene = null
            super.onSurfaceDestroyed(holder)
        }

        private fun hent() {
            varsel = Met.lagret(this@Tapet)
            sted = lager.sted
            lager.flakY.takeIf { it > 0 }?.let { scene?.flakY = it }
        }

        private fun tegn(steg: Boolean) {
            val s = scene ?: return
            s.tid = System.currentTimeMillis()
            s.sol = Sol.hoyde(s.tid, sted.lat, sted.lon)
            s.vaer = Met.ved(varsel, s.tid)
            s.tegn(steg)
            val flate = surfaceHolder
            val c = runCatching { flate.lockHardwareCanvas() }.getOrNull() ?: return
            maal.set(0, 0, s.bredde * punkt, s.hoyde * punkt)
            runCatching { c.drawBitmap(s.bilde, null, maal, maling) }
            runCatching { flate.unlockCanvasAndPost(c) }
        }
    }
}
