package me.arnee.kamera

object Kobling {
    fun finn(stier: List<String>, ny: () -> Rtsp, stoppet: () -> Boolean): String? {
        var brudd: Feil? = null
        for (sti in stier) {
            if (stoppet()) return null
            val r = ny()
            var ok = false
            try {
                ok = r.apne(sti) != null
            } catch (e: Feil) {
                if (e.type != Feil.Type.KONTAKT || !r.tilkoblet) throw e
                brudd = e
            } finally {
                if (!ok) r.close()
            }
            if (ok) return sti
        }
        throw brudd ?: Feil.stottesIkke("denne strømmen")
    }
}
