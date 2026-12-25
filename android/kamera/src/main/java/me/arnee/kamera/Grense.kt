package me.arnee.kamera

class Grense(private val op: String) {
    private var sist: Int? = null
    private var like = 0

    fun naadd(r: Retning): Boolean {
        val naa = if (op == "Left" || op == "Right") r.pan else r.tilt
        like = if (naa != null && naa == sist) like + 1 else 0
        sist = naa
        return like >= 2
    }

    fun tekst() = when (op) {
        "Left" -> "Helt til venstre"
        "Right" -> "Helt til høyre"
        "Up" -> "Helt opp"
        else -> "Helt ned"
    }
}
