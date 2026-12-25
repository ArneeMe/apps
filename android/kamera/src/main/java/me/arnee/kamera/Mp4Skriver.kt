package me.arnee.kamera

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataOutputStream
import java.io.File
import java.io.RandomAccessFile

class Mp4Skriver(fil: File) : Closeable {
    private class Spor(val skala: Int) {
        val storrelser = ArrayList<Int>()
        val plasser = ArrayList<Long>()
        val nokler = ArrayList<Int>()
        val tider = ArrayList<Long>()
    }

    private val ut = RandomAccessFile(fil, "rw").apply { setLength(0) }
    private val buffer = ByteArrayOutputStream()
    private val start: Long
    private var pos: Long
    private val video = Spor(90000)
    private var lyd: Spor? = null
    private var lydOppsett = ByteArray(0)
    private var kanaler = 1
    private var kodek: Kodek? = null
    private val oppsett = sortedMapOf<Int, ByteArray>()
    private var sistUs = 0L
    private var tidUs = 0L

    val bilder get() = video.storrelser.size
    val varighet get() = if (bilder == 0) 0.0 else (video.tider.last() - video.tider.first()) / 90000.0
    val beskrivelse get() = "${kodek?.navn ?: "ukjent"}, $bilder bilder, ${lyd?.storrelser?.size ?: 0} lydbiter"

    init {
        ut.write(boks("ftyp") {
            writeBytes("isom")
            writeInt(512)
            writeBytes("isomiso2mp41")
        })
        start = ut.filePointer
        ut.write(boks("mdat") { writeLong(0) })
        pos = start + 16
    }

    fun bilde(data: ByteArray, us: Long, nokkel: Boolean) {
        val naler = naler(data)
        val k = kodek ?: finnKodek(naler).also { kodek = it } ?: return
        val egne = if (k == Kodek.H264) 7..8 else 32..34
        val biter = ArrayList<ByteArray>()
        for (n in naler) {
            val type = if (k == Kodek.H264) n[0].toInt() and 0x1F else (n[0].toInt() shr 1) and 0x3F
            if (type in egne) oppsett.getOrPut(type) { n } else biter += n
        }
        if (biter.isEmpty() || (bilder == 0 && !nokkel)) return
        if (bilder > 0) tidUs += (us - sistUs) and 0xFFFFFFFFL
        sistUs = us
        if (nokkel) video.nokler += bilder + 1
        video.tider += tidUs * 9 / 100
        prove(video, biter.fold(ByteArrayOutputStream()) { b, n ->
            b.write(byteArrayOf((n.size shr 24).toByte(), (n.size shr 16).toByte(), (n.size shr 8).toByte(), n.size.toByte()))
            b.write(n)
            b
        }.toByteArray())
    }

    fun lyd(adts: ByteArray) {
        if (bilder == 0 || adts.size < 8 || adts[0] != 0xFF.toByte() || (adts[1].toInt() and 0xF6) != 0xF0) return
        val profil = ((adts[2].toInt() shr 6) and 3) + 1
        val fart = (adts[2].toInt() shr 2) and 15
        val spor = lyd ?: Spor(FARTER.getOrNull(fart) ?: return).also {
            lyd = it
            kanaler = ((adts[2].toInt() and 1) shl 2) or ((adts[3].toInt() shr 6) and 3)
            lydOppsett = byteArrayOf(((profil shl 3) or (fart shr 1)).toByte(), (((fart and 1) shl 7) or (kanaler shl 3)).toByte())
        }
        prove(spor, adts.copyOfRange(if (adts[1].toInt() and 1 == 1) 7 else 9, adts.size))
    }

    fun ferdig(): Boolean {
        tom()
        val k = kodek
        if (k == null || bilder == 0 || oppsett.size < (if (k == Kodek.H264) 2 else 3)) return false
        ut.seek(start + 8)
        ut.writeLong(pos - start)
        ut.seek(pos)
        ut.write(moov(k))
        return true
    }

    override fun close() = ut.close()

    private fun prove(s: Spor, b: ByteArray) {
        s.storrelser += b.size
        s.plasser += pos
        buffer.write(b)
        pos += b.size
        if (buffer.size() > 1 shl 20) tom()
    }

    private fun tom() {
        buffer.writeTo(java.io.FileOutputStream(ut.fd))
        buffer.reset()
    }

    private fun moov(k: Kodek): ByteArray {
        val snitt = if (bilder > 1) (video.tider.last() / (bilder - 1)).toInt() else 6000
        val varigheter = video.tider.zipWithNext { a, b -> (b - a).toInt() } + snitt
        val storrelse = Sps.storrelse(k, oppsett.getValue(if (k == Kodek.H264) 7 else 33)) ?: (1920 to 1080)
        val total = varigheter.sumOf { it.toLong() }
        return boks("moov") {
            write(boks("mvhd") {
                write(ByteArray(12))
                writeInt(90000)
                writeInt(total.toInt())
                writeInt(0x10000)
                writeShort(0x100)
                write(ByteArray(10))
                write(MATRISE)
                write(ByteArray(24))
                writeInt(3)
            })
            write(spor(1, video, varigheter, total, "vide", storrelse, videoType(k, storrelse)))
            lyd?.let { l ->
                val n = List(l.storrelser.size) { 1024 }
                write(spor(2, l, n, n.size * 1024L * 90000 / l.skala, "soun", 0 to 0, lydType(l)))
            }
        }
    }

    private fun spor(id: Int, s: Spor, varigheter: List<Int>, total: Long, slag: String, storrelse: Pair<Int, Int>, type: ByteArray) = boks("trak") {
        write(boks("tkhd") {
            writeInt(3)
            write(ByteArray(8))
            writeInt(id)
            writeInt(0)
            writeInt(total.toInt())
            write(ByteArray(12))
            writeShort(if (slag == "soun") 0x100 else 0)
            writeShort(0)
            write(MATRISE)
            writeInt(storrelse.first shl 16)
            writeInt(storrelse.second shl 16)
        })
        write(boks("mdia") {
            write(boks("mdhd") {
                write(ByteArray(12))
                writeInt(s.skala)
                writeInt(varigheter.sum())
                writeInt(0x55C40000)
            })
            write(boks("hdlr") {
                write(ByteArray(8))
                writeBytes(slag)
                write(ByteArray(13))
            })
            write(boks("minf") {
                write(if (slag == "vide") boks("vmhd") {
                    writeInt(1)
                    write(ByteArray(8))
                } else boks("smhd") { write(ByteArray(8)) })
                write(boks("dinf") {
                    write(boks("dref") {
                        writeInt(0)
                        writeInt(1)
                        write(boks("url ") { writeInt(1) })
                    })
                })
                write(boks("stbl") {
                    write(boks("stsd") {
                        writeInt(0)
                        writeInt(1)
                        write(type)
                    })
                    write(boks("stts") {
                        val grupper = ArrayList<IntArray>()
                        varigheter.forEach { v -> if (grupper.lastOrNull()?.get(1) == v) grupper.last()[0]++ else grupper += intArrayOf(1, v) }
                        writeInt(0)
                        writeInt(grupper.size)
                        grupper.forEach { (n, v) ->
                            writeInt(n)
                            writeInt(v)
                        }
                    })
                    if (slag == "vide") write(liste("stss", s.nokler))
                    write(boks("stsc") {
                        writeInt(0)
                        intArrayOf(1, 1, 1, 1).forEach(::writeInt)
                    })
                    write(boks("stsz") {
                        writeInt(0)
                        writeInt(0)
                        writeInt(s.storrelser.size)
                        s.storrelser.forEach(::writeInt)
                    })
                    write(liste("stco", s.plasser.map { it.toInt() }))
                })
            })
        })
    }

    private fun liste(type: String, tall: List<Int>) = boks(type) {
        writeInt(0)
        writeInt(tall.size)
        tall.forEach(::writeInt)
    }

    private fun videoType(k: Kodek, storrelse: Pair<Int, Int>) = boks(if (k == Kodek.H264) "avc1" else "hvc1") {
        write(ByteArray(6))
        writeShort(1)
        write(ByteArray(16))
        writeShort(storrelse.first)
        writeShort(storrelse.second)
        writeInt(0x480000)
        writeInt(0x480000)
        writeInt(0)
        writeShort(1)
        write(ByteArray(32))
        writeShort(24)
        writeShort(-1)
        write(if (k == Kodek.H264) avcC() else hvcC())
    }

    private fun avcC() = boks("avcC") {
        val sps = oppsett.getValue(7)
        val pps = oppsett.getValue(8)
        writeByte(1)
        write(sps, 1, 3)
        writeByte(0xFF)
        writeByte(0xE1)
        writeShort(sps.size)
        write(sps)
        writeByte(1)
        writeShort(pps.size)
        write(pps)
    }

    private fun hvcC() = boks("hvcC") {
        writeByte(1)
        write(Sps.uten(oppsett.getValue(33), 3), 0, 12)
        writeShort(0xF000)
        writeByte(0xFC)
        writeByte(0xFD)
        writeByte(0xF8)
        writeByte(0xF8)
        writeShort(0)
        writeByte(0x0F)
        writeByte(oppsett.size)
        oppsett.forEach { (type, n) ->
            writeByte(0x80 or type)
            writeShort(1)
            writeShort(n.size)
            write(n)
        }
    }

    private fun lydType(l: Spor) = boks("mp4a") {
        write(ByteArray(6))
        writeShort(1)
        write(ByteArray(8))
        writeShort(kanaler)
        writeShort(16)
        writeInt(0)
        writeInt(l.skala shl 16)
        write(boks("esds") {
            writeInt(0)
            writeByte(3)
            writeByte(23 + lydOppsett.size)
            writeShort(2)
            writeByte(0)
            writeByte(4)
            writeByte(15 + lydOppsett.size)
            writeByte(0x40)
            writeByte(0x15)
            write(ByteArray(11))
            writeByte(5)
            writeByte(lydOppsett.size)
            write(lydOppsett)
            writeByte(6)
            writeByte(1)
            writeByte(2)
        })
    }

    private fun finnKodek(naler: List<ByteArray>): Kodek? = naler.firstNotNullOfOrNull { n ->
        val b = n[0].toInt()
        when {
            b and 0x80 != 0 -> null
            (b shr 1) and 0x3F in 32..33 -> Kodek.H265
            b and 0x1F == 7 -> Kodek.H264
            else -> null
        }
    }

    private fun naler(d: ByteArray): List<ByteArray> {
        val ut = ArrayList<ByteArray>()
        var fra = -1
        var i = 0
        while (i + 2 < d.size) {
            if (d[i + 2] > 1) {
                i += 3
            } else if (d[i] == 0.toByte() && d[i + 1] == 0.toByte() && d[i + 2] == 1.toByte()) {
                if (fra >= 0) legg(ut, d, fra, i)
                fra = i + 3
                i += 3
            } else {
                i++
            }
        }
        if (fra >= 0) legg(ut, d, fra, d.size)
        return ut
    }

    private fun legg(ut: MutableList<ByteArray>, d: ByteArray, fra: Int, til: Int) {
        var slutt = til
        while (slutt > fra && d[slutt - 1] == 0.toByte()) slutt--
        if (slutt - fra > 2) ut += d.copyOfRange(fra, slutt)
    }

    private fun boks(type: String, innhold: DataOutputStream.() -> Unit): ByteArray {
        val b = ByteArrayOutputStream()
        DataOutputStream(b).innhold()
        val mdat = type == "mdat"
        return ByteArrayOutputStream(b.size() + 8).also { u ->
            DataOutputStream(u).run {
                writeInt(if (mdat) 1 else b.size() + 8)
                writeBytes(type)
                b.writeTo(this)
            }
        }.toByteArray()
    }

    private companion object {
        val FARTER = listOf(96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000, 7350)
        val MATRISE = java.nio.ByteBuffer.allocate(36).putInt(0, 0x10000).putInt(16, 0x10000).putInt(32, 0x40000000).array()
    }
}
