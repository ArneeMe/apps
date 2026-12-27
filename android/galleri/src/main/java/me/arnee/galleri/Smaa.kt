package me.arnee.galleri

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.util.Size
import android.widget.ImageView
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

object Smaa {
    private val hoved = Handler(Looper.getMainLooper())
    private val minne = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8 / 1024).toInt()) {
        override fun sizeOf(n: String, b: Bitmap) = b.allocationByteCount / 1024
    }
    private val ko = object : LinkedBlockingDeque<Runnable>() {
        override fun offer(r: Runnable) = offerFirst(r)
    }
    private val traader = ThreadPoolExecutor(4, 4, 10, TimeUnit.SECONDS, ko)

    private fun nokkel(f: Fil) = "${f.uri} ${f.bytes}"

    fun ferdig(f: Fil): Bitmap? = minne.get(nokkel(f))

    fun vis(v: ImageView, f: Fil, side: Int) {
        val n = nokkel(f)
        if (v.tag == n && v.drawable != null) return
        v.tag = n
        val b = minne.get(n)
        v.setImageBitmap(b)
        if (b != null) return
        val k: Context = v.context.applicationContext
        traader.execute {
            if (v.tag != n) return@execute
            val ny = runCatching { k.contentResolver.loadThumbnail(f.uri, Size(side, side), null) }.getOrNull() ?: return@execute
            minne.put(n, ny)
            hoved.post { if (v.tag == n) v.setImageBitmap(ny) }
        }
    }
}
