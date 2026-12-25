package me.arnee.kamera

import java.util.concurrent.Executor

class Styring(private val ko: Executor, private val send: (String) -> Unit, private val feil: (Throwable) -> Unit) {
    @Volatile
    private var onsket: String? = null
    private var kanBevegeSeg = false

    fun start(op: String) {
        onsket = op
        ko.execute {
            if (onsket != op) return@execute
            kanBevegeSeg = true
            try {
                send(op)
            } catch (e: Exception) {
                feil(e)
            }
        }
    }

    fun slipp(op: String) {
        if (onsket == op) stopp()
    }

    fun stopp() {
        onsket = null
        ko.execute {
            if (!kanBevegeSeg) return@execute
            var siste: Exception? = null
            repeat(3) {
                try {
                    send("Stop")
                    kanBevegeSeg = false
                    return@execute
                } catch (e: Exception) {
                    siste = e
                }
            }
            siste?.let(feil)
        }
    }
}
