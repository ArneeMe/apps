package me.arnee.chat

import java.net.HttpURLConnection
import java.net.URL

class Melding(val rolle: String, val tekst: String)

object Ollama {
    fun adresse(raa: String): String {
        val a = raa.trim().trimEnd('/')
        if (a.isEmpty()) return ""
        val med = if (a.startsWith("http://") || a.startsWith("https://")) a else "http://$a"
        return if (Regex(":\\d+$").containsMatchIn(med.substringAfter("://"))) med else "$med:11434"
    }

    fun feil(e: Throwable): String = when {
        e is java.net.SocketTimeoutException && e.message.orEmpty().contains("connect") -> "Fant ikke PC-en. Sjekk adressen, og at Ollama kjører med OLLAMA_HOST=0.0.0.0."
        e is java.net.SocketTimeoutException -> "PC-en brukte for lang tid på å svare."
        e is java.io.IOException -> "Fant ikke PC-en. Sjekk adressen, og at Ollama kjører med OLLAMA_HOST=0.0.0.0."
        e.message.orEmpty().contains("not found") -> "Modellen finnes ikke på PC-en. Velg en annen i Innstillinger."
        else -> e.message ?: e.javaClass.simpleName
    }

    private fun apne(url: String, lese: Int) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 5_000
        readTimeout = lese
    }

    fun modeller(adresse: String): List<String> {
        val c = apne(adresse(adresse) + "/api/tags", 10_000)
        if (c.responseCode != 200) throw IllegalStateException("PC-en svarte ${c.responseCode}")
        val svar = Json.les(c.inputStream.bufferedReader().use { it.readText() }) as J.Obj
        return (svar["models"] as? J.Arr)?.liste.orEmpty().mapNotNull { (it as? J.Obj)?.tekst("name")?.ifEmpty { null } }.sorted()
    }

    fun vektorer(adresse: String, modell: String, tekster: List<String>): List<FloatArray> {
        val kropp = J.Obj()
        kropp["model"] = J.Str(modell)
        kropp["keep_alive"] = J.Str("30m")
        kropp["options"] = J.Obj().apply { this["num_gpu"] = J.Num("0") }
        kropp["input"] = J.Arr(tekster.map { J.Str(it) as J }.toMutableList())
        val c = apne(adresse(adresse) + "/api/embed", 120_000)
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        c.outputStream.use { it.write(Json.skriv(kropp, innrykk = false).toByteArray()) }
        if (c.responseCode != 200) {
            val feil = runCatching { c.errorStream?.bufferedReader()?.use { (Json.les(it.readText()) as J.Obj).tekst("error") } }.getOrNull()
            throw IllegalStateException(feil?.ifEmpty { null } ?: "PC-en svarte ${c.responseCode}")
        }
        val svar = Json.les(c.inputStream.bufferedReader().use { it.readText() }) as J.Obj
        c.disconnect()
        return (svar["embeddings"] as J.Arr).liste.map { v -> (v as J.Arr).liste.map { (it as J.Num).raa.toFloat() }.toFloatArray() }
    }

    fun gjentar(t: CharSequence): Boolean {
        if (t.length < 600) return false
        val hale = t.subSequence(t.length - 120, t.length).toString()
        var antall = 0
        var i = t.indexOf(hale)
        while (i >= 0 && i < t.length - 120) {
            antall++
            i = t.indexOf(hale, i + 1)
        }
        return antall >= 2
    }

    fun skriv(adresse: String, modell: String, meldinger: List<Melding>, stopp: () -> Boolean = { false }, maks: Int? = null, tilkobling: (HttpURLConnection) -> Unit = {}, varme: Double? = null, bit: (String) -> Unit): String {
        val kropp = J.Obj()
        kropp["model"] = J.Str(modell)
        kropp["stream"] = J.Bool(true)
        kropp["keep_alive"] = J.Str("30m")
        kropp["options"] = J.Obj().apply {
            this["num_predict"] = J.Num((maks ?: 1500).toString())
            this["repeat_penalty"] = J.Num("1.15")
            this["repeat_last_n"] = J.Num("1024")
            if (varme != null) {
                this["temperature"] = J.Num(varme.toString())
                this["seed"] = J.Num((1..Int.MAX_VALUE).random().toString())
            }
        }
        kropp["messages"] = J.Arr(meldinger.map { m ->
            J.Obj().apply {
                this["role"] = J.Str(m.rolle)
                this["content"] = J.Str(m.tekst)
            }
        }.toMutableList())
        val c = apne(adresse(adresse) + "/api/chat", 300_000)
        tilkobling(c)
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        c.outputStream.use { it.write(Json.skriv(kropp, innrykk = false).toByteArray()) }
        if (c.responseCode != 200) {
            val feil = runCatching { c.errorStream?.bufferedReader()?.use { (Json.les(it.readText()) as J.Obj).tekst("error") } }.getOrNull()
            throw IllegalStateException(feil?.ifEmpty { null } ?: "PC-en svarte ${c.responseCode}")
        }
        val alt = StringBuilder()
        c.inputStream.bufferedReader().use { inn ->
            while (true) {
                if (stopp()) break
                val linje = inn.readLine() ?: break
                if (linje.isBlank()) continue
                val o = Json.les(linje) as? J.Obj ?: continue
                val feil = o.tekst("error")
                if (feil.isNotEmpty()) throw IllegalStateException(feil)
                val del = (o["message"] as? J.Obj)?.tekst("content").orEmpty()
                if (del.isNotEmpty()) {
                    alt.append(del)
                    bit(del)
                    if (gjentar(alt)) break
                }
                if ((o["done"] as? J.Bool)?.v == true) break
            }
        }
        c.disconnect()
        return alt.toString()
    }
}
