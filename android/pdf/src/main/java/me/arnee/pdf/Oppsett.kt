package me.arnee.pdf

class Oppsett(storrelser: List<Pair<Int, Int>>, val bredde: Float, private val luft: Float) {
    val hoyder = storrelser.map { (b, h) -> bredde * h / maxOf(1, b) }
    val topper = FloatArray(hoyder.size)
    val hoyde: Float

    init {
        var y = 0f
        hoyder.forEachIndexed { i, h ->
            topper[i] = y
            y += h + luft
        }
        hoyde = maxOf(0f, y - luft)
    }

    fun side(y: Float): Int {
        if (topper.isEmpty()) return 0
        val i = topper.binarySearch(y)
        return (if (i >= 0) i else -i - 2).coerceIn(0, topper.size - 1)
    }

    fun synlige(fra: Float, til: Float): IntRange = if (topper.isEmpty()) IntRange.EMPTY else side(fra)..side(til)
}
