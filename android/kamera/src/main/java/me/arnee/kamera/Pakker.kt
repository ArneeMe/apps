package me.arnee.kamera

import java.io.ByteArrayOutputStream

class Bilde(val data: ByteArray, val nokkel: Boolean, val tid: Long, val oppsett: Oppsett)

class Oppsett(val kodek: Kodek, val deler: List<ByteArray>) {
    val storrelse = Sps.storrelse(kodek, deler[if (kodek == Kodek.H264) 0 else 1])

    fun lik(annet: Oppsett?) = annet != null && deler.size == annet.deler.size && deler.indices.all { deler[it].contentEquals(annet.deler[it]) }
}

class Pakker(private val sdp: Sdp, private val mottak: (Bilde) -> Unit) {
    private val hevc = sdp.kodek == Kodek.H265
    private val oppsett = arrayOfNulls<ByteArray>(if (hevc) 3 else 2)
    private var gjeldende: Oppsett? = null
    private val bilde = ByteArrayOutputStream()
    private var harBilde = false
    private var nokkel = false
    private var bit: ByteArrayOutputStream? = null
    private var sekvens = -1
    private var rtpTid = 0L
    private var startet = false
    private var venterNokkel = true

    init {
        sdp.oppsett.forEach(::huskOppsett)
    }

    fun ta(p: ByteArray, lengde: Int) {
        if (lengde < 12 || (p[0].toInt() and 0xC0) != 0x80 || (p[1].toInt() and 0x7F) != sdp.type) return
        val b0 = p[0].toInt()
        val nr = u16(p, 2)
        val t = ((u16(p, 4).toLong() shl 16) or u16(p, 6).toLong())
        var fra = 12 + (b0 and 0x0F) * 4
        if (b0 and 0x10 != 0) {
            if (fra + 4 > lengde) return
            fra += 4 + u16(p, fra + 2) * 4
        }
        val til = if (b0 and 0x20 != 0) lengde - (p[lengde - 1].toInt() and 0xFF) else lengde
        if (fra >= til) return

        if (sekvens >= 0 && nr != (sekvens + 1) and 0xFFFF) forkast()
        sekvens = nr
        if (!startet) {
            startet = true
            rtpTid = t
        }
        if (t != rtpTid and 0xFFFFFFFFL) {
            ferdig()
            rtpTid += (t - rtpTid).toInt()
        }
        if (hevc) h265(p, fra, til) else h264(p, fra, til)
        if (p[1].toInt() and 0x80 != 0) ferdig()
    }

    private fun h264(p: ByteArray, fra: Int, til: Int) {
        when (p[fra].toInt() and 0x1F) {
            in 1..23 -> nal(p.copyOfRange(fra, til))
            24 -> samlet(p, fra + 1, til)
            28 -> {
                if (til - fra < 3) return
                val fu = p[fra + 1].toInt()
                delt(p, fra + 2, til, fu, byteArrayOf(((p[fra].toInt() and 0xE0) or (fu and 0x1F)).toByte()))
            }
        }
    }

    private fun h265(p: ByteArray, fra: Int, til: Int) {
        if (til - fra < 3) return
        when ((p[fra].toInt() shr 1) and 0x3F) {
            in 0..47 -> nal(p.copyOfRange(fra, til))
            48 -> samlet(p, fra + 2, til)
            49 -> {
                val fu = p[fra + 2].toInt()
                delt(p, fra + 3, til, fu, byteArrayOf(((p[fra].toInt() and 0x81) or ((fu and 0x3F) shl 1)).toByte(), p[fra + 1]))
            }
        }
    }

    private fun samlet(p: ByteArray, fra: Int, til: Int) {
        var i = fra
        while (i + 2 <= til) {
            val n = u16(p, i)
            i += 2
            if (n == 0 || i + n > til) return
            nal(p.copyOfRange(i, i + n))
            i += n
        }
    }

    private fun delt(p: ByteArray, fra: Int, til: Int, fu: Int, hode: ByteArray) {
        if (fu and 0x80 != 0) bit = ByteArrayOutputStream().apply { write(hode) }
        val b = bit ?: return
        b.write(p, fra, til - fra)
        if (fu and 0x40 != 0) {
            bit = null
            nal(b.toByteArray())
        }
    }

    private fun nal(n: ByteArray) {
        if (huskOppsett(n)) return
        val type = type(n)
        if (hevc && type < 32 || !hevc && type in 1..5) harBilde = true
        if (hevc && type in 16..21 || !hevc && type == 5) nokkel = true
        bilde.write(START)
        bilde.write(n)
    }

    private fun huskOppsett(n: ByteArray): Boolean {
        val plass = if (hevc) type(n) - 32 else type(n) - 7
        if (plass !in oppsett.indices) return false
        if (!oppsett[plass].contentEquals(n)) {
            oppsett[plass] = n
            gjeldende = if (oppsett.all { it != null }) Oppsett(sdp.kodek, oppsett.map { it!! }) else null
        }
        return true
    }

    private fun type(n: ByteArray) = if (hevc) (n[0].toInt() shr 1) and 0x3F else n[0].toInt() and 0x1F

    private fun ferdig() {
        val o = gjeldende
        if (harBilde && o != null && (nokkel || !venterNokkel)) {
            venterNokkel = false
            mottak(Bilde(bilde.toByteArray(), nokkel, rtpTid * 100 / 9, o))
        }
        if (harBilde) tom()
    }

    private fun forkast() {
        tom()
        bit = null
        venterNokkel = true
    }

    private fun tom() {
        bilde.reset()
        harBilde = false
        nokkel = false
    }

    private fun u16(p: ByteArray, i: Int) = ((p[i].toInt() and 0xFF) shl 8) or (p[i + 1].toInt() and 0xFF)

    companion object {
        val START = byteArrayOf(0, 0, 0, 1)
    }
}
