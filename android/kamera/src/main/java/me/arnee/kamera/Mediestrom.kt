package me.arnee.kamera

import java.nio.ByteBuffer
import java.nio.ByteOrder

class Mediestrom(private val bilde: (ByteArray, Long, Boolean) -> Unit, private val lyd: (ByteArray) -> Unit) {
    private var data = ByteArray(1 shl 20)
    private var slutt = 0
    private var trenger = 8
    private var sist: ByteArray? = null
    private var sistUs = -1L
    private var overlapp = false

    fun ta(b: ByteArray, fra: Int = 0, antall: Int = b.size) {
        if (slutt + antall > data.size) data = data.copyOf(maxOf(data.size * 2, slutt + antall))
        System.arraycopy(b, fra, data, slutt, antall)
        slutt += antall
        if (slutt >= trenger) les()
    }

    private fun les() {
        val d = ByteBuffer.wrap(data, 0, slutt).order(ByteOrder.LITTLE_ENDIAN)
        var i = 0
        trenger = 8
        while (i + 8 <= slutt) {
            val merke = String(data, i, 4, Charsets.ISO_8859_1)
            val hode = when (merke) {
                "1001", "1002" -> 32
                "00dc", "01dc" -> 24
                "05wb", "01wb" -> 8
                else -> 0
            }
            if (hode == 0) {
                i++
                while (i + 4 <= slutt && !merket(i)) i++
                continue
            }
            if (i + hode > slutt) {
                trenger = hode
                break
            }
            if (hode == 32) {
                i += 32
                continue
            }
            val n = if (hode == 24) d.getInt(i + 8) else d.getShort(i + 4).toInt() and 0xFFFF
            val ekstra = if (hode == 24) d.getInt(i + 12) else 0
            if (n !in 0..MAKS || ekstra !in 0..MAKS) {
                i++
                continue
            }
            val start = i + hode + ekstra
            val neste = start + n + (8 - n % 8) % 8
            if (neste > slutt) {
                trenger = neste - i
                break
            }
            val innhold = data.copyOfRange(start, start + n)
            if (hode == 24) nyttBilde(innhold, d.getInt(i + 16).toLong() and 0xFFFFFFFFL, merke == "00dc") else if (merke == "05wb" && !overlapp) lyd(innhold)
            i = neste
        }
        i = minOf(i, slutt)
        System.arraycopy(data, i, data, 0, slutt - i)
        slutt -= i
    }

    private fun nyttBilde(b: ByteArray, us: Long, nokkel: Boolean) {
        if (b.contentEquals(sist)) return
        if (nokkel) overlapp = sistUs >= 0 && ((sistUs - us) and 0xFFFFFFFFL) < 300_000_000
        if (overlapp) return
        sist = b
        sistUs = us
        bilde(b, us, nokkel)
    }

    private fun merket(i: Int) = data[i] == '0'.code.toByte() && (data[i + 2] == 'd'.code.toByte() || data[i + 2] == 'w'.code.toByte()) ||
        data[i] == '1'.code.toByte() && data[i + 1] == '0'.code.toByte() && data[i + 2] == '0'.code.toByte()

    private companion object {
        const val MAKS = 32 shl 20
    }
}
