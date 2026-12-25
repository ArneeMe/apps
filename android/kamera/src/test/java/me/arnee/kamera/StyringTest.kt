package me.arnee.kamera

import java.util.ArrayDeque
import org.junit.Assert.assertEquals
import org.junit.Test

class StyringTest {
    private val ko = ArrayDeque<Runnable>()
    private val sendt = ArrayList<String>()
    private val feil = ArrayList<Throwable>()
    private var svikter = 0
    private val styring = Styring({ ko.add(it) }, {
        sendt += it
        if (svikter-- > 0) throw Feil.kontakt()
    }, { feil += it })

    private fun kjor() {
        while (ko.isNotEmpty()) ko.poll().run()
    }

    @Test
    fun stopperNaarKnappenSlippes() {
        styring.start("Left")
        kjor()
        styring.slipp("Left")
        kjor()
        assertEquals(listOf("Left", "Stop"), sendt)
    }

    @Test
    fun starterIkkeEtterAtKnappenErSluppet() {
        styring.start("Left")
        styring.slipp("Left")
        kjor()
        assertEquals(emptyList<String>(), sendt)
    }

    @Test
    fun proverStoppIgjen() {
        styring.start("Up")
        kjor()
        svikter = 2
        styring.stopp()
        kjor()
        assertEquals(listOf("Up", "Stop", "Stop", "Stop"), sendt)
        assertEquals(0, feil.size)
    }

    @Test
    fun stopperOgsaaNaarStartSviktet() {
        svikter = 1
        styring.start("Up")
        kjor()
        styring.slipp("Up")
        kjor()
        assertEquals(listOf("Up", "Stop"), sendt)
        assertEquals(1, feil.size)
    }

    @Test
    fun nyKnappVinner() {
        styring.start("Left")
        kjor()
        styring.start("Up")
        styring.slipp("Left")
        kjor()
        assertEquals(listOf("Left", "Up"), sendt)
    }
}
