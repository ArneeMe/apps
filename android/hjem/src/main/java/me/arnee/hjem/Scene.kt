package me.arnee.hjem

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import me.arnee.design.WaddleTokens

object Farger {
    const val BLEKK = WaddleTokens.Dark.PENGUIN_INK
    const val PAPIR = WaddleTokens.Dark.PENGUIN_PAPER
    val PLATEKANT = Color.parseColor("#4a4a46")
    val GRAA = Color.parseColor("#6a6a65")
    val ASKE = Color.parseColor("#c6c6c0")
    val RIM = Color.parseColor("#8a8a84")
    val ROD = Color.parseColor("#d9644a")
    val LYSROD = Color.parseColor("#e8806a")
    const val GUL = WaddleTokens.Dark.ACCENT
    val LYSGUL = Color.parseColor("#f5b866")
    val BRUN = Color.parseColor("#b86f1e")
    val BLAA = Color.parseColor("#8a9fb0")
    val LYSBLAA = Color.parseColor("#c6d0d6")
    val GRONN = Color.parseColor("#8fae6a")
    val LYSGRONN = Color.parseColor("#a8c483")
    val TEAL = Color.parseColor("#8eaba6")
    val ROSA = Color.parseColor("#b7949f")
    val HAV = Color.parseColor("#465c6a")
    val FLAGGROD = Color.parseColor("#ba0c2f")
    val FLAGGBLAA = Color.parseColor("#00205b")

    fun bland(a: Int, b: Int, t: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).roundToInt().coerceIn(0, 255),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).roundToInt().coerceIn(0, 255),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).roundToInt().coerceIn(0, 255),
    )

    fun demp(a: Int, t: Float) = bland(Color.BLACK, a, t)

    private fun rad(h: Double, vararg f: String) = h to f.map { Color.parseColor(it) }

    private val HIMMEL = listOf(
        rad(-12.0, "#0e0e0d", "#171716", "#21211f", "#2f2f2c"),
        rad(-5.0, "#21211f", "#2f2f2c", "#6a4a42", "#d9644a"),
        rad(0.0, "#4a5058", "#8a9fb0", "#f5b866", "#f0a040"),
        rad(5.0, "#8a9fb0", "#a3b4c2", "#d8c8a8", "#f5b866"),
        rad(14.0, "#8a9fb0", "#a3b4c2", "#c6ccca", "#e4e4df"),
    )
    private val NATTGRAA = Color.parseColor("#1b1b1a")
    private val DAGGRAA = Color.parseColor("#aeb0ae")

    fun himmel(h: Double, s: Slag): List<Int> {
        val i = (0..HIMMEL.size - 2).lastOrNull { h > HIMMEL[it].first } ?: 0
        val (a, fa) = HIMMEL[i]
        val (b, fb) = HIMMEL[i + 1]
        val t = ((h - a) / (b - a)).toFloat().coerceIn(0f, 1f)
        val graa = bland(NATTGRAA, DAGGRAA, lys(h)).let { if (s == Slag.STORM || s == Slag.REGN) bland(it, NATTGRAA, .25f) else it }
        val m = when (s) {
            Slag.KLART -> 0f
            Slag.SKYET -> .6f
            Slag.SNO -> .65f
            Slag.REGN -> .75f
            else -> .85f
        }
        return fa.indices.map { bland(bland(fa[it], fb[it], t), graa, m) }
    }

    fun lys(h: Double) = ((h + 10) / 16).toFloat().coerceIn(0f, 1f)

    fun paa(f: Int) = if (Color.red(f) * .3 + Color.green(f) * .6 + Color.blue(f) * .1 > 105) BLEKK else PAPIR
}

class Scene(private val fugl: List<String>, val bredde: Int, private val flate: Int) {
    val hoyde = flate + 2
    val bilde: Bitmap = Bitmap.createBitmap(bredde, hoyde, Bitmap.Config.ARGB_8888)
    private var lerret = Canvas(bilde)
    private val ut = lerret
    private val verden = Bitmap.createBitmap(bredde, hoyde, Bitmap.Config.ARGB_8888)
    private val iVerden = Canvas(verden)
    private var verdensnokkel = 0
    private val dyphav = Bitmap.createBitmap(bredde, HAVDYP, Bitmap.Config.ARGB_8888)
    private var havnokkel = 0
    private var bunnfarge = 0
    private val figurer = HashMap<Int, Bitmap>()
    private val taake = arrayOfNulls<Bitmap>(4)
    private var taakefarge = 0
    private val punkt = Paint().apply { isFilterBitmap = false }
    private val bak = Bitmap.createBitmap(bredde, hoyde, Bitmap.Config.ARGB_8888)
    private val piksler = IntArray(bredde * hoyde)
    private val m = Paint()
    private var nokkel = 0
    private var skydd = 0f
    private var n = 0
    private var hopp = 0
    private var steg = true
    private var staar = 0
    private val w = bredde
    private val h = hoyde
    var flakY = hoyde * 2 / 3
    var dyp = 0
    var side = 0
    var stup = 0f
    var rull = 0
    var rolig = false
    var tid = 0L
    var sol = 0.0
    var vaer = Met.UKJENT

    val klaer: Klaer
        get() = Instant.ofEpochMilli(tid).atZone(ZoneId.systemDefault()).let { Garderobe.velg(it.monthValue, it.dayOfMonth, it.hour + it.minute / 60.0, vaer, sol) }

    fun hopp() {
        if (!rolig) hopp = 14
    }

    private fun fast(i: Int, s: Int = 1): Float {
        val v = sin(i * 127.1 + s * 311.7) * 43758.5453
        return (v - floor(v)).toFloat()
    }

    private fun mod(a: Float, b: Float) = ((a % b) + b) % b

    private fun r(f: Int, x: Float, y: Float, b: Int, hh: Int) {
        m.color = f
        val a = x.roundToInt().toFloat()
        val c = y.roundToInt().toFloat()
        lerret.drawRect(a, c, a + b, c + hh, m)
    }

    private fun r(f: Int, x: Int, y: Int, b: Int, hh: Int) {
        m.color = f
        lerret.drawRect(x.toFloat(), y.toFloat(), (x + b).toFloat(), (y + hh).toFloat(), m)
    }

    private fun himmel(p: List<Int>) {
        val k = (p + flakY).hashCode()
        if (k == nokkel) return
        nokkel = k
        for (j in 0 until h) {
            val t = min(2.999f, j.toFloat() / max(1, flakY - 14) * 3)
            val i = t.toInt()
            for (x in 0 until w) piksler[j * w + x] = p[if (t - i > (BAYER[(j and 3) * 4 + (x and 3)] + .5f) / 16) i + 1 else i]
        }
        bak.setPixels(piksler, 0, w, 0, 0, w, h)
    }

    private fun fjell(f: Int, grunn: Int, topp: Int, s: Double, sno: Int?) {
        for (i in 0 until w) {
            val x = i + side * topp / 120.0
            val y = (topp * (.5 + .28 * sin(x / 19.0 + s) + .16 * sin(x / 7.3 + s * 2.1) + .08 * sin(x / 2.9 + s * 3))).toFloat()
            val o = (grunn - y).roundToInt()
            r(f, i, o, 1, max(1, grunn - o))
            if (sno != null && y > topp * .6f) r(sno, i, o, 1, max(1, ((y - topp * .6f) * .7f + 1 + sin(x / 2.3)).roundToInt()))
        }
    }

    private fun sky(x: Float, y: Float, s: Int, f: Int) {
        r(f, x + 4 * s, y, 10 * s, 2 * s)
        r(f, x + 2 * s, y + 2 * s, 16 * s, 2 * s)
        r(f, x, y + 4 * s, 22 * s, 3 * s)
    }

    fun tegn(steg: Boolean) {
        this.steg = steg && !rolig
        if (this.steg) n++
        val p = Farger.himmel(sol, vaer.slag)
        val lys = Farger.lys(sol)
        val vann = Farger.bland(p[1], Farger.BLEKK, .45f)
        if (dyp < flate) {
            himmel(p)
            val na = listOf(p, vaer, flakY, side, stup > 0, hopp, (tid / 60_000).toInt()).hashCode()
            if (this.steg || na != verdensnokkel) {
                verdensnokkel = na
                lerret = iVerden
                lerret.drawBitmap(bak, 0f, 0f, null)
                himmellegemer(p, lys)
                landskap(p, lys, vann)
                lerret = ut
            }
            lerret.drawBitmap(verden, 0f, -dyp.toFloat(), null)
        }
        if (side > 0) verksted(p, lys)
        if (stup > 0) {
            if (dyp > 0) hav(vann)
            stupet(stup, lys)
        }
        if (this.steg) skydd += .05f + vaer.vind * .035f
    }

    private fun himmellegemer(p: List<Int>, lys: Float) {
        val s = vaer.slag
        val z = Instant.ofEpochMilli(tid).atZone(ZoneId.systemDefault())
        val t = z.hour + z.minute / 60f
        val grunn = flakY - 10
        if (s != Slag.KLART && s != Slag.SKYET) return
        if (sol < -4) for (i in 0 until 60) {
            val b = fast(i, 3)
            if (s == Slag.SKYET && b < .6f || (n / 8 + i * 7) % 60 < 2) continue
            r(if (b > .8f) Farger.PAPIR else Farger.GRAA, fast(i) * w, fast(i, 2) * (flakY - 60), 1, 1)
        }
        if (sol > -3) {
            val x = w * (.5f + (t - 12.3f) / 14)
            val y = grunn - 38 - (min(sol, 14.0) * 5).toFloat()
            val f = if (sol < 4) Farger.GUL else Farger.LYSGUL
            r(f, x - 4, y - 6, 9, 13)
            r(f, x - 6, y - 4, 13, 9)
            r(Farger.bland(Farger.LYSGUL, Farger.PAPIR, .6f), x - 3, y - 3, 4, 3)
        } else {
            val mt = ((t + 12) % 24 - 12) / 9
            val x = w * (.5f + mt * .42f) - 4
            val y = flakY - 94 + abs(mt) * 34
            MAANE.forEachIndexed { j, (a, b) -> r(Farger.bland(Farger.PAPIR, Farger.BLEKK, .06f), x + a, y + j, b, 1) }
        }
    }

    private fun landskap(p: List<Int>, lys: Float, vf: Int) {
        val s = vaer.slag
        val vind = vaer.vind
        val grunn = flakY - 10
        val antall = when (s) {
            Slag.KLART -> 1
            Slag.TAAKE -> 4
            Slag.STORM -> 8
            else -> 6
        }
        val skyf = Farger.bland(p[1], if (lys > .4f) Farger.PAPIR else Farger.PLATEKANT, if (s == Slag.STORM) .12f else .4f)
        for (i in 0 until antall) sky(mod(fast(i, 5) * (w + 60) + skydd * (.6f + i % 3 * .3f) - side * .15f, w + 60f) - 50, 18 + fast(i, 6) * flakY * .5f, 1 + i % 2, skyf)
        val kaldt = s == Slag.SNO || vaer.grader < 0
        fjell(Farger.bland(p[2], Farger.BLEKK, .28f), grunn, 46, 1.2, if (kaldt) Farger.demp(Farger.ASKE, .25f + .7f * lys) else null)
        fjell(Farger.bland(p[2], Farger.BLEKK, .5f), grunn, 28, 4.1, null)
        if (lys < .55f) for (i in 0 until 7) r(Farger.LYSGUL, mod(10 + fast(i, 8) * (w - 20) - side * .3f, w.toFloat()), grunn - 2 - fast(i, 9) * 7, 1, 1)
        val flo = (5 * sin(2 * PI * (tid / 3.6e6) / 12.42)).roundToInt()
        val vann = grunn - 2 - flo
        r(vf, 0, vann, w, h * 2)
        val urol = if (s == Slag.STORM) 3 else if (s == Slag.REGN) 2 else 1
        val glimt = Farger.bland(vf, p[3], .45f)
        for (j in 0 until 18) for (i in 0 until 4 + j % 3) {
            val y = vann + 2 + j * j * .42f + j * 2 + if (urol > 1) (sin(n / 6.0 + i + j) * urol * .6).toFloat() else 0f
            val x = mod(fast(i, j + 11) * (w + 20) + n * (.08f + vind * .012f) * (if (j % 2 == 1) 1 else -1), w + 20f) - 10
            r(glimt, x, y, (3 + (j shr 1) + fast(j, i) * 4).toInt(), 1)
        }
        val sokk = if (stup > 0) (3 * sin(min(1f, stup / .34f) * PI)).toFloat() else 0f
        val fy = (flakY + sokk - flo * .4f + if (rolig) 0f else (sin(n / 16.0) * (.6 + min(vind, 20) * .11)).toFloat()).roundToInt()
        val fx = w / 2 - side
        flak(p, lys, fx, fy)
        val kl = klaer
        val pust = if (hopp > 0) -(sin((14 - hopp) / 14.0 * PI) * 12).roundToInt() else 0
        if (hopp > 0 && steg) hopp--
        staar = fy - 47 + pust
        if (kl == Klaer.MAI) {
            r(Farger.ASKE, fx - 45, fy - 104, 2, 105)
            r(Farger.GUL, fx - 46, fy - 107, 4, 3)
            flagg(fx - 43, fy - 102, 2, 9.0)
        }
        if (stup == 0f && side == 0) {
            pingvin(fx - 30, staar, kl, if (lys > .5f) Farger.PLATEKANT else Farger.RIM)
            if (kl == Klaer.MAI) {
                val vift = if (rolig) 0 else (sin(n / 4.0) * 2).roundToInt()
                r(Farger.BRUN, fx + 28, staar + 2 + vift, 1, 26)
                flagg(fx + 29, staar + 2 + vift, 1, 5.0)
            }
        }
        if (kl == Klaer.NATT && !rolig && stup == 0f && side == 0) for (i in 0 until 3) {
            val a = (n * .7f + i * 22) % 66
            val k = if (a > 40) 2 else 1
            val zx = (fx + 26 + a * .3f).roundToInt()
            val zy = (fy - 50 - a * .6f).roundToInt()
            for (j in 0 until 4) {
                r(Farger.PAPIR, zx + j * k, zy, k, k)
                r(Farger.PAPIR, zx + (3 - j) * k, zy + j * k, k, k)
                r(Farger.PAPIR, zx + j * k, zy + 3 * k, k, k)
            }
        }
        nedbor(p, lys, fx, fy, kl)
    }

    private fun flagg(x: Int, y: Int, s: Int, fart: Double) {
        for (i in 0 until 22) {
            val o = if (rolig) 0 else (sin(i / 3.5 - n / fart * 2) * min(1.6, i / 6.0) * s).roundToInt()
            for ((fra, til) in listOf(0 to 6, 6 to 7, 7 to 9, 9 to 10, 10 to 16)) {
                val f = if (i in 7..8 || fra == 7) Farger.FLAGGBLAA else if (i == 6 || i == 9 || til - fra == 1) Farger.PAPIR else Farger.FLAGGROD
                r(f, x + i * s, y + fra * s + o, s, (til - fra) * s)
            }
        }
    }

    private fun flak(p: List<Int>, lys: Float, fx: Int, fy: Int) {
        val is0 = Farger.demp(Farger.bland(Farger.PAPIR, p[3], .18f), .45f + .55f * lys)
        val skygge = Farger.demp(Farger.bland(Farger.BLAA, p[2], .15f), .45f + .6f * lys)
        val mork = Farger.demp(Farger.bland(Farger.GRAA, p[1], .3f), .4f + .6f * lys)
        r(is0, fx - 46, fy, 92, 3)
        r(is0, fx - 52, fy + 3, 105, 3)
        r(is0, fx - 50, fy + 6, 99, 2)
        r(skygge, fx - 50, fy + 8, 99, 4)
        r(skygge, fx - 44, fy + 12, 86, 3)
        r(mork, fx - 40, fy + 15, 76, 3)
        r(mork, fx - 30, fy + 18, 52, 2)
        for (i in 0 until 9) r(mork, fx - 46 + i * 11 + fast(i, 20) * 5, fy + 8 + fast(i, 21) * 3, 1, 4)
        if (vaer.slag == Slag.SNO) {
            val f = Farger.demp(Farger.PAPIR, .52f + .48f * lys)
            for (i in -46 until 46) {
                val a = abs(i)
                val u = if (a < 14) 0 else (min(2f, min((46 - a) / 4f, (a - 13) / 3f)) * (.8f + .35f * sin(i / 9.0).toFloat())).roundToInt()
                if (u > 0) r(f, fx + i, fy - u, 1, u + 1)
            }
        }
        r(skygge, fx - 13, fy, 26, 1)
    }

    private fun bakKlokka(x: Float, y: Float) = y < 56 && abs(x - w / 2f) < 42

    private fun nedbor(p: List<Int>, lys: Float, fx: Int, fy: Int, kl: Klaer) {
        val s = vaer.slag
        if (s == Slag.REGN || s == Slag.STORM) {
            val storm = s == Slag.STORM
            val f = if (lys > .5f) Farger.bland(Farger.PAPIR, Farger.BLEKK, .06f) else Farger.BLAA
            val skraa = if (storm) .8f else .17f
            for (i in 0 until if (storm) 150 else 90) {
                val y = (fast(i, 30) * h + n * (5 + i % 3)) % h
                val x = mod(fast(i, 31) * (w + 80) - y * skraa, w + 20f)
                if (bakKlokka(x, y) || kl == Klaer.REGN && abs(x - (fx + 26)) < 22 && y > fy - 76 && y < fy) continue
                r(f, x, y, 1, 4)
                if (storm) r(f, x + 1, y - 3, 1, 3)
            }
        }
        if (s == Slag.SNO) for ((k, lag) in listOf(Triple(90, .3f, .5f), Triple(60, .5f, .8f), Triple(34, .8f, 1f)).withIndex()) {
            val (antall, fart, styrke) = lag
            val f = Farger.bland(p[2], Farger.PAPIR, styrke)
            for (i in 0 until antall) {
                val y = (fast(i, 40 + k) * h + n * fart * (.85f + fast(i, 50) * .3f)) % h
                val x = mod(fast(i, 44 + k) * w + (sin(n / (30.0 - k * 4) + i * 2.4) * (1.5 + k)).toFloat() + n * vaer.vind * .02f * (k + 1), w.toFloat())
                if (!bakKlokka(x, y)) r(f, x, y, 1, 1)
            }
        }
        if (s == Slag.TAAKE) {
            val f = Farger.bland(p[2], Farger.PAPIR, .25f * lys)
            if (f != taakefarge) {
                taakefarge = f
                taake.fill(null)
            }
            for (j in 0 until 7) {
                val y = flakY - 86 + j * 17
                val d = floor(n * .12 * (if (j % 2 == 1) 1 else -1)).toInt()
                val b = taake[y and 3] ?: Bitmap.createBitmap(w + 4, 7, Bitmap.Config.ARGB_8888).also { b ->
                    for (k in 0 until 7) for (i in 0 until w + 4) if (BAYER[((y + k) and 3) * 4 + (i and 3)] < (if (k < 2 || k > 4) 4 else 9)) b.setPixel(i, k, f)
                    taake[y and 3] = b
                }
                lerret.drawBitmap(b, -(d and 3).toFloat(), y.toFloat(), null)
            }
        }
    }

    private fun hav(over: Int) {
        if (over != havnokkel) {
            havnokkel = over
            val vf = Farger.bland(over, Farger.HAV, .55f)
            val lag = listOf(0f, .25f, .45f, .62f, .78f, .9f, 1f).map { Farger.bland(vf, Farger.BLEKK, it) }
            val rader = IntArray(w * HAVDYP)
            for (y in 0 until HAVDYP) {
                val t = min(lag.size - 1.001f, y / 54f)
                val k = t.toInt()
                val e = (t - k - .45f) / .55f
                for (x in 0 until w) rader[y * w + x] = lag[if (e > (BAYER[(y and 3) * 4 + (x and 3)] + .5f) / 16) k + 1 else k]
            }
            dyphav.setPixels(rader, 0, w, 0, 0, w, HAVDYP)
            bunnfarge = lag.last()
        }
        val topp = flate - dyp
        val overflate = dyphav.getPixel(0, 0)
        val y0 = topp - rull
        if (y0 + HAVDYP < h) r(bunnfarge, 0, max(topp, y0 + HAVDYP), w, h)
        lerret.save()
        lerret.clipRect(0, max(0, topp), w, h)
        lerret.drawBitmap(dyphav, 0f, y0.toFloat(), null)
        lerret.restore()
        if (topp > 0) for (x in 0 until w) {
            val o = (2 + 1.6 * sin(x / 8.0 + dyp / 9.0 + n / 9.0) + sin(x / 3.7 - dyp / 6.0)).roundToInt().coerceAtLeast(0)
            r(overflate, x, topp - o, 1, o)
            r(Farger.LYSBLAA, x, topp - o, 1, 1)
        }
        for (i in 0 until 9) {
            val hoyre = i % 2 == 1
            val y = (topp + 70 + i * 62 - rull + sin(n / 22.0 + i) * 3).roundToInt()
            if (y < topp || y > h) continue
            val x = (mod(fast(i, 60) * w + n * (if (hoyre) 1 else -1) * (.15f + fast(i, 61) * .2f), w + 30f) - 15).roundToInt()
            val f = listOf(Farger.ROD, Farger.GUL, Farger.TEAL, Farger.ROSA)[i % 4]
            FISK.forEachIndexed { j, l -> l.forEachIndexed { k, c -> if (c == '#') r(f, x + if (hoyre) k else 5 - k, y + j, 1, 1) } }
            r(f, x + if (hoyre) -2 else 6, y + 1, 2, 1)
            r(f, x + if (hoyre) -2 else 6, y + 3, 2, 1)
            r(Farger.BLEKK, x + if (hoyre) 4 else 1, y + 1, 1, 1)
        }
        val fx = w / 2 - 30
        for (i in 0 until 12) {
            val y = h - (fast(i, 70) * h + n * (.5f + fast(i, 71) * .5f)) % h
            val x = (if (i < 5) fx + 30f + i * 3 else fast(i, 72) * w) + (sin(n / 9.0 + i) * 2).toFloat()
            val s = if (i % 3 == 0) 2 else 1
            if (y > topp + 3) r(Farger.LYSBLAA, x, y, s, s)
        }
    }

    private fun verksted(p: List<Int>, lys: Float) {
        val t = side.toFloat() / w
        val x0 = w - side
        val bakke = VERKBAKKE - rull
        val sno = Farger.demp(Farger.bland(Farger.PAPIR, p[3], .15f), .5f + .5f * lys)
        val is1 = Farger.demp(Farger.bland(Farger.BLAA, p[2], .15f), .45f + .55f * lys)
        val vegg = Farger.bland(Farger.bland(Farger.HAV, p[1], .3f), Farger.BLEKK, .62f)
        val fuge = Farger.bland(vegg, Farger.BLEKK, .35f)
        val lyst = Farger.bland(vegg, Farger.LYSBLAA, .1f)
        iglo(x0 + w - 24, bakke, sno, is1, fuge)
        kasser(x0 + 7, bakke)
        r(vegg, x0, bakke + 6, side + 1, max(1, h - bakke))
        for (rad in 0..(h / 14 + 1)) {
            val y = bakke + 12 + rad * 14
            if (y > h) break
            r(fuge, x0, y, side + 1, 1)
            r(lyst, x0, y + 1, side + 1, 1)
            var x = x0 + (if (rad % 2 == 0) 0 else 13)
            while (x < w) {
                r(fuge, x, y - 13, 1, 13)
                x += 26
            }
        }
        r(sno, x0, bakke, side + 1, 4)
        r(is1, x0, bakke + 4, side + 1, 3)
        for (i in 0 until w / 5) if (fast(i, 90) > .55f) r(is1, x0 + i * 5, bakke + 7, 2, 1 + (fast(i, 91) * 5).toInt())
        val y = staar + (bakke - 47 - staar) * mykt(t) - 22 * sin(t * PI).toFloat() + (sin(t * PI * 7) * 1.5 * (1 - t)).toFloat()
        val ox = w / 2 - 30
        for ((fra, til, kl) in listOf(Triple(-1, x0, klaer), Triple(x0, w + 1, Klaer.HJELM))) {
            if (til <= 0 || fra >= w) continue
            lerret.save()
            lerret.clipRect(fra, 0, til, h)
            pingvin(ox, y.roundToInt(), kl, if (lys > .5f) Farger.PLATEKANT else Farger.RIM)
            lerret.restore()
        }
    }

    private fun iglo(cx: Int, bakke: Int, sno: Int, skygge: Int, fuge: Int) {
        for (j in 0 until 26) {
            val b = sqrt(28.0 * 28 - (j * 28 / 26.0) * (j * 28 / 26.0)).roundToInt()
            r(if (j % 7 == 6) skygge else sno, cx - b, bakke - 1 - j, b * 2, 1)
            if (j % 7 != 6) for (k in -2..2) r(skygge, cx + k * 13 + (if (j / 7 % 2 == 0) 0 else 6), bakke - 1 - j, if (abs(k * 13) < b - 6) 1 else 0, 1)
        }
        r(skygge, cx - 13, bakke - 17, 20, 17)
        r(sno, cx - 11, bakke - 19, 16, 3)
        r(fuge, cx - 10, bakke - 14, 14, 14)
        r(Farger.GUL, cx - 6, bakke - 11, 6, 7)
        r(Farger.LYSGUL, cx - 5, bakke - 10, 3, 3)
    }

    private fun kasser(x: Int, bakke: Int) {
        fun kasse(x: Int, y: Int, b: Int, hh: Int) {
            r(Farger.BRUN, x, y, b, hh)
            r(Farger.LYSGUL, x, y, b, 1)
            r(Farger.BLEKK, x, y + hh / 2, b, 1)
            r(Farger.GUL, x + b / 2 - 1, y + hh / 2 - 1, 3, 3)
        }
        kasse(x, bakke - 12, 18, 12)
        kasse(x + 3, bakke - 21, 13, 9)
        r(Farger.GRAA, x + 21, bakke - 14, 2, 14)
        r(Farger.ASKE, x + 18, bakke - 17, 8, 4)
    }

    private fun mykt(t: Float) = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    private fun stupet(p: Float, lys: Float) {
        val topp = flate - dyp
        val treff = flate * (1 - kamera(PLASK)) - 34
        val kant = if (lys > .5f) Farger.PLATEKANT else Farger.RIM
        val y: Float
        val x: Float
        var vri = 0f
        var bred = 1f
        var hoy = 1f
        when {
            p < SATS -> {
                val u = mykt(p / SATS)
                y = staar.toFloat()
                x = 0f
                bred = 1 + .12f * u
                hoy = 1 - .2f * u
            }
            p < PLASK -> {
                val u = (p - SATS) / (PLASK - SATS)
                y = staar + (treff - staar) * u - 4 * HOPP * u * (1 - u)
                x = UT * u
                val strekk = if (u < .15f) 1 - (1 - u / .15f) * 1.4f else 1 - mykt((u - .15f) / .5f)
                bred = 1 - .1f * strekk
                hoy = 1 + .14f * strekk
                vri = 168 * mykt((u - .3f) / .7f)
            }
            else -> {
                val u = (p - PLASK) / (1 - PLASK)
                y = treff + (24 - treff) * mykt(u) + 22 * sin(u * PI).toFloat() * (1 - u)
                x = UT * (1 - mykt(u))
                vri = 168 + 192 * mykt(u / .62f)
            }
        }
        val flyt = mykt((p - .8f) / .2f)
        val oy = y - rull + (sin(n / 11.0) * 2 * flyt).toFloat()
        val ox = w / 2 - 30 + x + (sin(n / 26.0) * 6 * flyt).toFloat()
        if (oy > -90) {
            val delt = p >= SATS && topp < oy + 60 && topp > oy - 40
            if (p < PLASK || delt) figur(ox, oy, klaer, kant, vri, bred, hoy, -40, topp)
            if (topp < oy + 90 && p >= SATS) figur(ox, oy, Klaer.DYKK, Farger.GRAA, vri, bred, hoy, topp, h)
        }
        plask((p - PLASK + .02f) / .36f, topp, oy)
    }

    private fun figur(ox: Float, oy: Float, kl: Klaer, kant: Int, vri: Float, bred: Float, hoy: Float, fra: Int, til: Int) {
        if (til <= 0 || fra >= til) return
        lerret.save()
        lerret.clipRect(0, fra, w, til)
        val rett = vri % 360 == 0f
        lerret.translate((ox + 30).roundToInt().toFloat(), (oy + if (rett) 48f else 24f).roundToInt().toFloat())
        if (!rett) lerret.rotate(vri)
        lerret.scale(bred, hoy)
        lerret.drawBitmap(bildeAv(kl, kant, false), -30f - FX, (if (rett) -48f else -24f) - FY, punkt)
        lerret.restore()
    }

    private fun plask(s: Float, topp: Int, oy: Float) {
        if (s <= 0 || s >= 1) return
        val x0 = w / 2 + UT * .9f
        for (i in 0 until 46) {
            val side = fast(i, 80) * 2 - 1
            val dy = (34 + 74 * fast(i, 81)) * (1 - abs(side) * .55f) * (4 * s * (1 - s)) - 12 * s
            val b = if (i % 3 == 0) 2 else 1
            if (dy > 0) r(if (i % 3 == 0) Farger.PAPIR else Farger.LYSBLAA, x0 + side * (12 + 46 * s), topp - dy, b, b)
        }
        val soyle = (26 * sin(min(1f, s * 1.6f) * PI)).toInt()
        for (j in 0 until soyle) (5 * (1 - j / 27f)).roundToInt().let { b -> r(if (j % 3 == 0) Farger.LYSBLAA else Farger.PAPIR, x0 - b, (topp - j).toFloat(), b * 2, 1) }
        val skum = (12 + s * 46).toInt()
        val styrke = if (s < .7f) 2 else 1
        r(Farger.PAPIR, x0 - skum, topp - 3f, skum / 2, styrke)
        r(Farger.PAPIR, x0 + skum / 2, topp - 3f, skum / 2, styrke)
        r(Farger.LYSBLAA, x0 - skum - 4, topp - 1f, skum * 2 + 8, styrke)
        for (i in 0 until 34) {
            val by = oy + 40 - s * (16 + 76 * fast(i, 83)) + fast(i, 84) * 20
            if (by > topp + 2) r(Farger.LYSBLAA, x0 * (1 - s) + w / 2f * s + (fast(i, 82) * 2 - 1) * (14 + 22 * s), by, 1 + i % 3 / 2, 1 + i % 3 / 2)
        }
    }

    private fun bildeAv(kl: Klaer, kant: Int, blunk: Boolean): Bitmap = figurer.getOrPut((kl.ordinal * 2 + if (blunk) 1 else 0) * 31 + kant) {
        val b = Bitmap.createBitmap(FX + 88, FY + 52, Bitmap.Config.ARGB_8888)
        val for0 = lerret
        lerret = Canvas(b)
        tegnFigur(FX, FY, kl, kant, blunk)
        lerret = for0
        b
    }

    private fun pingvin(ox: Int, oy: Int, kl: Klaer, kant: Int) =
        lerret.drawBitmap(bildeAv(kl, kant, kl == Klaer.NATT || !rolig && n % 90 < 3), (ox - FX).toFloat(), (oy - FY).toFloat(), null)

    private fun tegnFigur(ox: Int, oy: Int, kl: Klaer, kant: Int, blunk: Boolean) {
        fun q(f: Int, x: Int, y: Int, b: Int = 1, hh: Int = 1) = r(f, ox + x * 2, oy + y * 2, b * 2, hh * 2)
        for ((dx, dy) in listOf(-1 to 0, 1 to 0, 0 to -1)) fugl.forEachIndexed { j, l -> l.forEachIndexed { i, c -> if (c != ' ') r(kant, ox + i * 2 + dx, oy + j * 2 + dy, 2, 2) } }
        fugl.forEachIndexed { j, l ->
            l.forEachIndexed { i, c ->
                if (c != ' ') q(if (c == '#') Farger.BLEKK else Farger.PAPIR, i, j)
                if (c == ':') {
                    r(Farger.BLEKK, ox + i * 2, oy + j * 2, 1, 1)
                    r(Farger.BLEKK, ox + i * 2 + 1, oy + j * 2 + 1, 1, 1)
                }
            }
        }
        if (blunk && kl != Klaer.DYKK) {
            q(Farger.PAPIR, 10, 7, 3, 3)
            q(Farger.PAPIR, 17, 7, 3, 3)
            q(Farger.BLEKK, 10, 8, 4)
            q(Farger.BLEKK, 16, 8, 4)
        }
        fun skjerf(a: Int, b: Int) {
            q(a, 4, 12, 22, 3)
            for (i in 6 until 25 step 4) q(b, i, 12, 2, 3)
            q(a, 19, 15, 4, 6)
            q(b, 19, 17, 4)
            q(b, 19, 19, 4)
            q(a, 19, 21)
            q(a, 21, 21)
        }
        fun trekk(f: Int, l: Int) {
            q(f, 3, 14, 24)
            q(f, 4, 15, 22)
            q(f, 5, 16, 20)
            q(f, 6, 17, 18, 2)
            q(f, 7, 19, 16, 2)
            q(l, 5, 14, 20)
            q(Farger.BLEKK, 5, 15, 1, 3)
            q(Farger.BLEKK, 24, 15, 1, 3)
        }
        when (kl) {
            Klaer.LUE -> {
                q(Farger.LYSROD, 13, -6, 4, 3)
                q(Farger.PAPIR, 14, -6)
                q(Farger.ROD, 10, -3, 10)
                q(Farger.ROD, 8, -2, 14, 2)
                q(Farger.ROD, 7, 0, 16, 2)
                for (i in 9 until 22 step 4) q(Farger.LYSROD, i, -2, 1, 4)
                q(Farger.PAPIR, 6, 2, 18, 2)
                for (i in 7 until 24 step 2) q(Farger.ASKE, i, 2, 1, 2)
                skjerf(Farger.ROD, Farger.PAPIR)
            }
            Klaer.REGN -> {
                q(Farger.LYSGUL, 11, -3, 8)
                q(Farger.GUL, 9, -2, 12, 2)
                q(Farger.GUL, 8, 0, 14, 2)
                q(Farger.BRUN, 8, 1, 14)
                q(Farger.GUL, 4, 2, 22, 2)
                q(Farger.LYSGUL, 4, 2, 22)
                trekk(Farger.GUL, Farger.LYSGUL)
                q(Farger.BRUN, 14, 15, 1, 6)
                q(Farger.PAPIR, 16, 16)
                q(Farger.PAPIR, 16, 18)
                q(Farger.GRAA, 28, -9, 1, 23)
                q(Farger.GRAA, 26, 14, 3)
                q(Farger.GRAA, 26, 13)
                q(Farger.ROD, 24, -13, 9)
                q(Farger.ROD, 21, -12, 15)
                q(Farger.ROD, 19, -11, 19)
                q(Farger.ROD, 18, -10, 21)
                q(Farger.ROD, 17, -9, 23)
                for (i in listOf(22, 28, 34)) q(Farger.LYSROD, i, -12, 1, 4)
                for (i in listOf(17, 22, 28, 34, 39)) q(Farger.BLEKK, i, -8)
            }
            Klaer.SOL -> {
                for (a in listOf(8, 16)) {
                    q(Farger.PLATEKANT, a, 5, 6, 6)
                    q(Farger.GUL, a + 1, 6, 4, 4)
                    q(Farger.LYSGUL, a + 1, 6, 2)
                    q(Farger.PAPIR, a + 1, 7)
                }
                q(Farger.PLATEKANT, 14, 6, 2)
                q(Farger.GRAA, 5, 6, 3)
                q(Farger.GRAA, 22, 6, 3)
                trekk(Farger.BLAA, Farger.LYSBLAA)
                for ((i, j) in listOf(8 to 16, 12 to 18, 16 to 16, 20 to 18)) {
                    q(Farger.PAPIR, i, j, 2)
                    q(Farger.PAPIR, i, j + 1)
                }
            }
            Klaer.NATT -> {
                q(Farger.BLAA, 8, 0, 14, 2)
                q(Farger.BLAA, 10, -2, 13, 2)
                q(Farger.BLAA, 13, -4, 12, 2)
                q(Farger.BLAA, 18, -5, 8)
                q(Farger.BLAA, 24, -3, 3, 4)
                q(Farger.BLAA, 25, 1, 2, 2)
                q(Farger.LYSBLAA, 10, -2, 2, 4)
                q(Farger.LYSBLAA, 15, -4, 2, 6)
                q(Farger.LYSBLAA, 20, -5, 2, 6)
                q(Farger.PAPIR, 24, 3, 4, 3)
                q(Farger.PAPIR, 6, 2, 18, 2)
            }
            Klaer.NISSE -> {
                q(Farger.ROD, 8, 0, 14, 2)
                q(Farger.ROD, 10, -2, 13, 2)
                q(Farger.ROD, 13, -4, 11, 2)
                q(Farger.ROD, 16, -5, 8)
                q(Farger.ROD, 23, -3, 3, 4)
                q(Farger.LYSROD, 10, -2, 2)
                q(Farger.PAPIR, 23, 1, 4, 3)
                q(Farger.PAPIR, 6, 2, 18, 2)
                skjerf(Farger.GRONN, Farger.LYSGRONN)
            }
            Klaer.FEST -> {
                for (j in 0 until 9) {
                    val b = 2 + floor(j * 1.4).toInt()
                    q(listOf(Farger.ROD, Farger.GUL, Farger.PAPIR)[j % 3], 15 - ceil(b / 2.0).toInt(), -7 + j, b)
                }
                q(Farger.GUL, 14, -9, 2, 2)
                q(Farger.ROD, 11, 14, 3, 3)
                q(Farger.ROD, 16, 14, 3, 3)
                q(Farger.LYSROD, 14, 15, 2)
                q(Farger.ROD, 11, 13, 1, 5)
                q(Farger.ROD, 18, 13, 1, 5)
            }
            Klaer.MAI -> {
                q(Farger.BLEKK, 9, -8, 12, 9)
                q(Farger.PLATEKANT, 10, -8, 1, 6)
                q(Farger.FLAGGROD, 9, -2, 12)
                q(Farger.PAPIR, 9, -1, 12)
                q(Farger.FLAGGBLAA, 9, 0, 12)
                q(Farger.BLEKK, 5, 1, 20, 2)
                q(Farger.GRAA, 5, 1, 20)
                q(Farger.FLAGGROD, 8, 14, 5, 3)
                q(Farger.PAPIR, 9, 15, 3)
                q(Farger.FLAGGBLAA, 10, 15)
                q(Farger.FLAGGROD, 8, 17, 1, 4)
                q(Farger.PAPIR, 10, 17, 1, 5)
                q(Farger.FLAGGBLAA, 12, 17, 1, 4)
            }
            Klaer.HJELM -> {
                q(Farger.LYSGUL, 12, -3, 6)
                q(Farger.GUL, 10, -2, 10)
                q(Farger.GUL, 8, -1, 14, 3)
                q(Farger.LYSGUL, 13, -3, 3, 5)
                q(Farger.BRUN, 7, 2, 16)
                q(Farger.GUL, 5, 2, 20)
                q(Farger.BRUN, 5, 3, 20)
            }
            Klaer.DYKK -> {
                q(Farger.PLATEKANT, 6, 5, 18)
                q(Farger.PLATEKANT, 8, 5, 14, 7)
                q(Farger.LYSBLAA, 9, 6, 5, 5)
                q(Farger.LYSBLAA, 16, 6, 5, 5)
                q(Farger.PLATEKANT, 14, 8, 2, 3)
                q(Farger.BLEKK, 11, 8, 2, 2)
                q(Farger.BLEKK, 17, 8, 2, 2)
                q(Farger.PAPIR, 9, 6, 2)
                q(Farger.PAPIR, 16, 6, 2)
                q(Farger.GUL, 25, -3, 2, 12)
                q(Farger.ROD, 25, -4, 2, 2)
                q(Farger.GUL, 22, 9, 5)
            }
        }
    }

    companion object {
        const val VERKBAKKE = 74
        const val SATS = .14f
        private const val PLASK = .52f
        private const val HOPP = 52
        private const val UT = 32f
        private const val HAVDYP = 325
        private const val FX = 4
        private const val FY = 30

        fun kamera(p: Float) = ((p - SATS) / (1 - SATS)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

        private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
        private val MAANE = listOf(3 to 4, 2 to 4, 1 to 4, 0 to 4, 0 to 4, 0 to 4, 0 to 5, 1 to 5, 2 to 7, 3 to 5)
        private val FISK = listOf("  ##  ", "##### ", "######", "##### ", "  ##  ")
    }
}
