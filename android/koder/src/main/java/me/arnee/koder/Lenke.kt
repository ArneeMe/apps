package me.arnee.koder

import java.net.URLDecoder
import java.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

class Import(val koder: List<Kode>, val hoppetOver: Int)

object Lenke {
    private const val FLYTT = "otpauth-migration://"

    fun gjelder(tekst: String) = tekst.startsWith("otpauth://", true) || tekst.startsWith(FLYTT, true)

    fun les(tekst: String): Import {
        val t = tekst.trim()
        return if (t.startsWith(FLYTT, true)) flytting(t) else en(t).let { Import(listOfNotNull(it), if (it == null) 1 else 0) }
    }

    fun fil(tekst: String): Import {
        val lenker = ArrayList<String>()
        fun finn(v: Any?) {
            when (v) {
                is JSONObject -> v.keys().forEach { finn(v.get(it)) }
                is JSONArray -> repeat(v.length()) { finn(v.get(it)) }
                is String -> if (gjelder(v) || v.startsWith("steam://", true)) lenker += v
            }
        }
        val t = tekst.trim().removePrefix("\uFEFF")
        if (t.startsWith("{") || t.startsWith("[")) finn(JSONTokener(t).nextValue())
        else t.lines().map { it.trim() }.filter { gjelder(it) }.forEach { lenker += it }
        val alle = lenker.map { les(it) }
        return Import(alle.flatMap { it.koder }, alle.sumOf { it.hoppetOver })
    }

    private fun dekod(s: String) = URLDecoder.decode(s.replace("+", "%2B"), "UTF-8")

    private fun param(lenke: String) = lenke.substringAfter('?', "").substringBefore('#').split("&").filter { '=' in it }
        .associate { it.substringBefore("=").lowercase() to dekod(it.substringAfter("=")) }

    private fun navn(merke: String, utsteder: String): Pair<String, String> {
        val foran = if (':' in merke) merke.substringBefore(":").trim() else ""
        val konto = if (':' in merke) merke.substringAfter(":").trim() else merke.trim()
        val tjeneste = utsteder.trim().ifEmpty { foran }
        return if (tjeneste.isEmpty()) konto.ifEmpty { "Uten navn" } to "" else tjeneste to konto
    }

    private fun en(lenke: String): Kode? = runCatching {
        if (!lenke.startsWith("otpauth://totp/", true)) return null
        val p = param(lenke)
        val (tjeneste, konto) = navn(dekod(lenke.substring("otpauth://totp/".length).substringBefore('?')), p["issuer"].orEmpty())
        Kode(
            tjeneste, konto, Base32.les(p["secret"].orEmpty())!!,
            p["algorithm"]?.uppercase()?.replace("-", "")?.removePrefix("HMAC") ?: "SHA1",
            p["digits"]?.toInt() ?: 6, p["period"]?.toInt() ?: 30,
        )
    }.getOrNull()

    private class Felt(val nr: Int, val tall: Long, val data: ByteArray)

    private fun felter(d: ByteArray): List<Felt> {
        var i = 0
        fun varint(): Long {
            var v = 0L
            var skift = 0
            while (true) {
                val b = d[i++].toInt()
                v = v or ((b and 0x7F).toLong() shl skift)
                if (b and 0x80 == 0) return v
                skift += 7
                require(skift < 64)
            }
        }
        val ut = ArrayList<Felt>()
        while (i < d.size) {
            val merke = varint()
            val nr = (merke shr 3).toInt()
            when ((merke and 7).toInt()) {
                0 -> ut += Felt(nr, varint(), ByteArray(0))
                2 -> {
                    val n = varint()
                    require(n in 0..(d.size - i).toLong())
                    ut += Felt(nr, 0, d.copyOfRange(i, i + n.toInt()))
                    i += n.toInt()
                }
                else -> throw IllegalArgumentException()
            }
        }
        return ut
    }

    private fun flytting(lenke: String): Import = runCatching {
        val data = Base64.getMimeDecoder().decode(param(lenke)["data"].orEmpty().replace(' ', '+').replace('-', '+').replace('_', '/'))
        val alle = felter(data).filter { it.nr == 1 }.map { post ->
            runCatching {
                val f = felter(post.data)
                fun tekst(nr: Int) = f.lastOrNull { it.nr == nr }?.data?.toString(Charsets.UTF_8).orEmpty()
                fun tall(nr: Int) = f.lastOrNull { it.nr == nr }?.tall ?: 0L
                require(tall(6) == 2L)
                val (tjeneste, konto) = navn(tekst(2), tekst(3))
                val algoritme = mapOf(0L to "SHA1", 1L to "SHA1", 2L to "SHA256", 3L to "SHA512").getValue(tall(4))
                Kode(tjeneste, konto, f.last { it.nr == 1 }.data, algoritme, if (tall(5) == 2L) 8 else 6)
            }.getOrNull()
        }
        Import(alle.filterNotNull(), alle.count { it == null })
    }.getOrElse { Import(emptyList(), 1) }
}
