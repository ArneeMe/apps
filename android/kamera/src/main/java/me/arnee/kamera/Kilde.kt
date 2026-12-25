package me.arnee.kamera

import android.media.MediaDataSource
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

class Kilde(val fil: File) : MediaDataSource() {
    private val las = Object()
    private val leser by lazy { RandomAccessFile(fil, "r") }
    private var lest = 0L
    private var lengde = -1L

    @Volatile
    var ferdig = false
        private set

    @Volatile
    var lukket = false
        private set

    @Volatile
    var feil: Throwable? = null
        private set

    fun framdrift(nyLest: Long, av: Long) = synchronized(las) {
        lest = nyLest
        lengde = av
        las.notifyAll()
    }

    fun slutt(e: Throwable?) = synchronized(las) {
        feil = e
        if (e == null) {
            lest = fil.length()
            lengde = lest
            ferdig = true
        }
        las.notifyAll()
    }

    fun andel(): Float = synchronized(las) { if (ferdig) 1f else if (lengde > 0) lest.toFloat() / lengde else 0f }

    override fun getSize(): Long = synchronized(las) {
        while (lest == 0L && !stans()) las.wait()
        lengde
    }

    override fun readAt(pos: Long, b: ByteArray, fra: Int, antall: Int): Int = synchronized(las) {
        if (antall == 0) return 0
        while (pos >= lest && !stans()) las.wait()
        if (lukket || feil != null) throw IOException()
        if (pos >= lest) return -1
        leser.seek(pos)
        leser.read(b, fra, minOf(antall.toLong(), lest - pos).toInt())
    }

    override fun close() = synchronized(las) {
        if (!lukket) {
            lukket = true
            runCatching { leser.close() }
            las.notifyAll()
        }
    }

    private fun stans() = ferdig || lukket || feil != null
}
