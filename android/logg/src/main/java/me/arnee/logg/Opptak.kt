package me.arnee.logg

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

class Opptak(private val mappe: File, private val ferdig: (File) -> Unit) {
    companion object {
        @Volatile
        var aktiv: Opptak? = null
    }

    private val rate = 16_000
    private val id = System.currentTimeMillis()

    @Volatile
    private var pa = false
    private var trad: Thread? = null

    @Volatile
    var naa: File? = null
        private set

    @SuppressLint("MissingPermission")
    fun start() {
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val mikrofon = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, rate * 2))
        pa = true
        trad = Thread {
            val buffer = ByteArray(3200)
            var nr = 0
            var fil = File(mappe, "$id-%03d.wav".format(nr))
            var ut = apne(fil)
            var lengde = 0
            var stille = 0
            mikrofon.startRecording()
            while (pa) {
                val n = mikrofon.read(buffer, 0, buffer.size)
                if (n <= 0) continue
                ut.write(buffer, 0, n)
                lengde += n
                stille = if (styrke(buffer, n) < 600) stille + n else 0
                if ((lengde >= rate * 2 * 30 && stille >= rate * 2 * 6 / 10) || lengde >= rate * 2 * 60) {
                    lukk(ut, lengde)
                    naa = null
                    ferdig(fil)
                    nr++
                    fil = File(mappe, "$id-%03d.wav".format(nr))
                    ut = apne(fil)
                    lengde = 0
                    stille = 0
                }
            }
            mikrofon.stop()
            mikrofon.release()
            lukk(ut, lengde)
            naa = null
            if (lengde >= rate * 2 / 2) ferdig(fil) else fil.delete()
        }.apply { start() }
    }

    fun stopp() {
        pa = false
        trad?.join()
    }

    private fun apne(fil: File) = RandomAccessFile(fil, "rw").apply {
        naa = fil
        setLength(0)
        write(ByteArray(44))
    }

    private fun lukk(ut: RandomAccessFile, lengde: Int) {
        ut.seek(0)
        ut.write(hode(lengde))
        ut.close()
    }

    private fun styrke(buffer: ByteArray, n: Int): Double {
        var sum = 0.0
        var i = 0
        while (i + 1 < n) {
            val v = ((buffer[i + 1].toInt() shl 8) or (buffer[i].toInt() and 0xff)).toDouble()
            sum += v * v
            i += 2
        }
        return sqrt(sum / maxOf(1, n / 2))
    }

    private fun hode(lengde: Int) = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray())
        putInt(36 + lengde)
        put("WAVE".toByteArray())
        put("fmt ".toByteArray())
        putInt(16)
        putShort(1)
        putShort(1)
        putInt(rate)
        putInt(rate * 2)
        putShort(2)
        putShort(16)
        put("data".toByteArray())
        putInt(lengde)
    }.array()
}
