package me.arnee.kamera

import java.util.Base64

enum class Kodek(val mime: String, val navn: String) { H264("video/avc", "H.264"), H265("video/hevc", "H.265") }

class Sdp(val kodek: Kodek, val type: Int, val kontroll: String, val oppsett: List<ByteArray>) {
    companion object {
        fun les(tekst: String): Sdp? {
            val linjer = tekst.lines().map { it.trim() }
            val fra = linjer.indexOfFirst { it.startsWith("m=video") }
            if (fra < 0) return null
            val video = linjer.drop(fra + 1).takeWhile { !it.startsWith("m=") }
            val typer = linjer[fra].split(" ").drop(3).mapNotNull { it.toIntOrNull() }
            for (type in typer) {
                val navn = video.firstOrNull { it.startsWith("a=rtpmap:$type ") }?.substringAfter(' ')?.substringBefore('/')?.uppercase()
                val kodek = when (navn) {
                    "H264" -> Kodek.H264
                    "H265", "HEVC" -> Kodek.H265
                    else -> continue
                }
                val fmtp = video.firstOrNull { it.startsWith("a=fmtp:$type ") }?.substringAfter(' ').orEmpty()
                    .split(";").associate { it.substringBefore('=').trim().lowercase() to it.substringAfter('=', "").trim() }
                val oppsett = listOf("sprop-vps", "sprop-sps", "sprop-pps", "sprop-parameter-sets")
                    .flatMap { fmtp[it].orEmpty().split(",") }
                    .mapNotNull { runCatching { Base64.getDecoder().decode(it) }.getOrNull()?.takeIf { b -> b.isNotEmpty() } }
                return Sdp(kodek, type, video.firstOrNull { it.startsWith("a=control:") }?.substringAfter(':').orEmpty(), oppsett)
            }
            return null
        }
    }
}
