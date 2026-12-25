package me.arnee.kamera

object Sps {

    fun storrelse(kodek: Kodek, nal: ByteArray): Pair<Int, Int>? = runCatching {
        if (kodek == Kodek.H264) h264(Bits(nal, 1)) else h265(Bits(nal, 2))
    }.getOrNull()?.takeIf { it.first in 16..16384 && it.second in 16..16384 }

    private fun h264(b: Bits): Pair<Int, Int> {
        val profil = b.les(8)
        b.hopp(16)
        b.ue()
        var kroma = 1
        var delt = false
        if (profil in listOf(100, 110, 122, 244, 44, 83, 86, 118, 128, 138, 139, 134, 135)) {
            kroma = b.ue()
            if (kroma == 3) delt = b.flagg()
            b.ue()
            b.ue()
            b.hopp(1)
            if (b.flagg()) repeat(if (kroma == 3) 12 else 8) { if (b.flagg()) skalering(b, if (it < 6) 16 else 64) }
        }
        b.ue()
        when (b.ue()) {
            0 -> b.ue()
            1 -> {
                b.hopp(1)
                b.se()
                b.se()
                repeat(b.ue()) { b.se() }
            }
        }
        b.ue()
        b.hopp(1)
        val bredde = (b.ue() + 1) * 16
        val enheter = b.ue() + 1
        val bareBilder = b.flagg()
        val hoyde = enheter * 16 * if (bareBilder) 1 else 2
        if (!bareBilder) b.hopp(1)
        b.hopp(1)
        if (!b.flagg()) return bredde to hoyde
        val x = if (!delt && kroma in 1..2) 2 else 1
        val y = (if (!delt && kroma == 1) 2 else 1) * if (bareBilder) 1 else 2
        val v = b.ue()
        val h = b.ue()
        val topp = b.ue()
        val bunn = b.ue()
        return bredde - (v + h) * x to hoyde - (topp + bunn) * y
    }

    private fun skalering(b: Bits, antall: Int) {
        var siste = 8
        var neste = 8
        repeat(antall) {
            if (neste != 0) neste = (siste + b.se() + 256) % 256
            if (neste != 0) siste = neste
        }
    }

    private fun h265(b: Bits): Pair<Int, Int> {
        b.hopp(4)
        val lag = b.les(3)
        b.hopp(1)
        b.hopp(96)
        if (lag > 0) {
            val finnes = List(lag) { b.flagg() to b.flagg() }
            b.hopp((8 - lag) * 2)
            finnes.forEach { (profil, niva) ->
                if (profil) b.hopp(88)
                if (niva) b.hopp(8)
            }
        }
        b.ue()
        val kroma = b.ue()
        if (kroma == 3) b.hopp(1)
        val bredde = b.ue()
        val hoyde = b.ue()
        if (!b.flagg()) return bredde to hoyde
        val x = if (kroma in 1..2) 2 else 1
        val y = if (kroma == 1) 2 else 1
        val v = b.ue()
        val h = b.ue()
        val topp = b.ue()
        val bunn = b.ue()
        return bredde - (v + h) * x to hoyde - (topp + bunn) * y
    }

    private class Bits(nal: ByteArray, fra: Int) {
        private val data = renset(nal, fra)
        private var pos = 0

        fun flagg() = les(1) == 1

        fun les(antall: Int): Int {
            var v = 0
            repeat(antall) {
                v = (v shl 1) or ((data[pos shr 3].toInt() shr (7 - (pos and 7))) and 1)
                pos++
            }
            return v
        }

        fun hopp(antall: Int) {
            pos += antall
        }

        fun ue(): Int {
            var nuller = 0
            while (!flagg()) nuller++
            return (1 shl nuller) - 1 + les(nuller)
        }

        fun se(): Int {
            val v = ue()
            return if (v % 2 == 0) -v / 2 else (v + 1) / 2
        }

        private fun renset(nal: ByteArray, fra: Int): ByteArray {
            val ut = java.io.ByteArrayOutputStream()
            var nuller = 0
            for (i in fra until nal.size) {
                val b = nal[i].toInt()
                if (nuller >= 2 && b == 3) {
                    nuller = 0
                    continue
                }
                nuller = if (b == 0) nuller + 1 else 0
                ut.write(b)
            }
            return ut.toByteArray()
        }
    }
}
