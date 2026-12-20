package me.arnee.logg

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Opptak(val fil: File) {
    private val rate = 16_000

    @Volatile
    private var pa = false
    private var trad: Thread? = null

    @SuppressLint("MissingPermission")
    fun start() {
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val mikrofon = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, rate * 2))
        pa = true
        trad = Thread {
            val buffer = ByteArray(4096)
            var lengde = 0
            RandomAccessFile(fil, "rw").use { ut ->
                ut.setLength(0)
                ut.write(ByteArray(44))
                mikrofon.startRecording()
                while (pa) {
                    val n = mikrofon.read(buffer, 0, buffer.size)
                    if (n > 0) {
                        ut.write(buffer, 0, n)
                        lengde += n
                    }
                }
                mikrofon.stop()
                mikrofon.release()
                ut.seek(0)
                ut.write(hode(lengde))
            }
        }.apply { start() }
    }

    fun stopp() {
        pa = false
        trad?.join()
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
