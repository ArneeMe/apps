package me.arnee.kamera

class Feil(val type: Type, melding: String) : Exception(melding) {
    enum class Type { PASSORD, KONTAKT, STOTTES_IKKE, ANNET }

    companion object {
        fun passord() = Feil(Type.PASSORD, "Feil bruker eller passord.")

        fun kontakt() = Feil(Type.KONTAKT, "Ingen kontakt med kameraet. Sjekk adressen, VPN og at HTTP er på i kameraet.")

        fun stottesIkke(hva: String) = Feil(Type.STOTTES_IKKE, "Kameraet støtter ikke $hva.")

        fun annet(melding: String) = Feil(Type.ANNET, melding)

        fun tekst(e: Throwable) = (e as? Feil)?.message ?: "Noe gikk galt (${e.javaClass.simpleName})."
    }
}
