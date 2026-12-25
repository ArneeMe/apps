package me.arnee.kamera

import java.io.File
import java.io.RandomAccessFile

object Mp4 {
    enum class Tilstand(val tekst: String) {
        TOM("tom fil"),
        UKJENT("ikke en mp4-fil"),
        UTEN_INDEKS("mp4 uten indeks"),
        AVKORTET("mp4 som mangler slutten"),
        HEL("hel mp4"),
    }

    fun sjekk(fil: File): Tilstand {
        if (fil.length() < 8) return Tilstand.TOM
        RandomAccessFile(fil, "r").use { f ->
            val slutt = f.length()
            var pos = 0L
            var indeks = false
            var data = false
            var antall = 0
            while (pos + 8 <= slutt) {
                f.seek(pos)
                var n = f.readInt().toLong() and 0xFFFFFFFFL
                val type = ByteArray(4).also(f::readFully).toString(Charsets.ISO_8859_1)
                if (antall == 0 && type !in FORSTE) return Tilstand.UKJENT
                if (!type.all { it.isLetterOrDigit() || it == ' ' }) break
                var hode = 8
                if (n == 1L) {
                    if (pos + 16 > slutt) break
                    n = f.readLong()
                    hode = 16
                } else if (n == 0L) {
                    n = slutt - pos
                }
                if (n < hode) break
                val hel = pos + n <= slutt
                if (type == "moov" && hel) indeks = true
                if (type == "mdat" && hel) data = true
                if (!hel) return if (indeks) Tilstand.AVKORTET else Tilstand.UTEN_INDEKS
                pos += n
                antall++
            }
            return if (!indeks) Tilstand.UTEN_INDEKS else if (data) Tilstand.HEL else Tilstand.AVKORTET
        }
    }

    private val FORSTE = setOf("ftyp", "moov", "mdat", "free", "skip", "wide", "styp")
}
