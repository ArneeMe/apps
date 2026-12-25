package me.arnee.kamera

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.YearMonth
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class Api(private val adresse: Adresse, private val bruker: String, private val passord: String, private val stille: Int = 15000) {
    private var token: String? = null
    private var utloper = 0L
    private var avvist = false
    private val lest = HashMap<String, JSONObject>()

    @Volatile
    private var virker = "Port 9000"

    fun kamera(): Kamera {
        val info = kall("GetDevInfo").getJSONObject("value").optJSONObject("DevInfo") ?: JSONObject()
        val evner = Evner.les(
            kall("GetAbility", JSONObject().put("User", JSONObject().put("userName", bruker)))
                .getJSONObject("value").getJSONObject("Ability"),
        )
        val porter = valgfritt { kall("GetNetPort").getJSONObject("value").getJSONObject("NetPort") }
        val stier = HashMap<String, String>()
        for (kanal in if (evner.toLinser) 0..1 else 0..0) {
            val url = valgfritt { kall("GetRtspUrl", kanal(kanal)).getJSONObject("value").getJSONObject("rtspUrl") } ?: continue
            if (url.optInt("channel", kanal) != kanal) continue
            sti(url.optString("mainStream"))?.let { stier["0${kanal + 1}main"] = it }
            sti(url.optString("subStream"))?.let { stier["0${kanal + 1}sub"] = it }
        }
        return Kamera(
            modell = info.optString("model").ifEmpty { "Ukjent modell" },
            fastvare = info.optString("firmVer"),
            evner = evner,
            rtspPort = porter?.optInt("rtspPort", 554) ?: 554,
            rtspPa = porter?.optInt("rtspEnable", 1) != 0,
            stier = stier,
            kjennerRetning = evner.dreie && valgfritt { retning() }?.let { it.pan != null || it.tilt != null } == true,
        )
    }

    fun ptz(op: String, hastighet: Int? = null, punkt: Int? = null) {
        val p = kanal(0).put("op", op)
        if (hastighet != null) p.put("speed", hastighet)
        if (punkt != null) p.put("id", punkt)
        kall("PtzCtrl", p)
    }

    fun retning(): Retning {
        val o = kall("GetPtzCurPos", JSONObject().put("PtzCurPos", kanal(0))).getJSONObject("value").getJSONObject("PtzCurPos")
        fun tall(navn: String) = if (o.has(navn)) o.getInt(navn) else null
        return Retning(tall("Ppos"), tall("Tpos"))
    }

    fun innstillinger(): List<Innstilling.Verdi> {
        lest.clear()
        Innstilling.entries.map { it.les }.distinct().forEach { cmd -> valgfritt { kall(cmd, kanal(0), 1) }?.let { lest[cmd] = it } }
        return Innstilling.entries.mapNotNull { i -> lest[i.les]?.let(i::verdi) }
    }

    fun sett(i: Innstilling, verdi: Any) {
        val svar = lest.getOrPut(i.les) { kall(i.les, kanal(0), 1) }
        val param = i.endret(svar, verdi)
        kall(i.sett, param)
        i.husk(svar, param)
    }

    fun folsomhet(): List<Pair<Folsomhet, Int>> = Folsomhet.entries.mapNotNull { f ->
        valgfritt { kall(f.les, f.sporsmal()) }?.let(f::verdi)?.let { f to it }
    }

    fun settFolsomhet(f: Folsomhet, verdi: Int) {
        kall(f.sett, f.endring(verdi))
    }

    fun punkter(): List<Punkt> = allePunkter().filter { it.optInt("enable") == 1 }
        .map { Punkt(it.optInt("id"), it.optString("name")) }

    fun lagrePunkt(navn: String) {
        val alle = allePunkter()
        val brukt = alle.filter { it.optInt("enable") == 1 }.map { it.optInt("id") }.toSet()
        val ledig = alle.map { it.optInt("id") }.filter { it !in brukt }.minOrNull()
            ?: (0..63).firstOrNull { it !in brukt }
            ?: throw Feil.annet("Kameraet har ikke plass til flere posisjoner.")
        kall("SetPtzPreset", JSONObject().put("PtzPreset", kanal(0).put("enable", 1).put("id", ledig).put("name", navn)))
    }

    fun sjekkKort() {
        val kort = valgfritt { kall("GetHddInfo").getJSONObject("value").getJSONArray("HddInfo") } ?: return
        if (kort.length() == 0) throw Feil.annet("Det er ikke noe minnekort i kameraet.")
        if ((0 until kort.length()).none { kort.getJSONObject(it).optInt("mount", 1) == 1 }) throw Feil.annet("Kameraet får ikke lest minnekortet.")
    }

    fun dager(maned: YearMonth, linse: Linse, hoy: Boolean): Set<LocalDate> =
        Opptak.dager(kall("Search", Opptak.sok(maned.atDay(1).atStartOfDay(), maned.atEndOfMonth().atTime(23, 59, 59), linse, hoy, true)).getJSONObject("value"), maned)

    fun klipp(dag: LocalDate, linse: Linse, hoy: Boolean): List<Klipp> =
        Opptak.klipp(kall("Search", Opptak.sok(dag.atStartOfDay(), dag.atTime(23, 59, 59), linse, hoy, false)).getJSONObject("value"))

    fun hent(k: Klipp, linse: Linse, hoy: Boolean, fil: File, henting: Henting) {
        var feil: Feil? = null
        var best = Mp4.Tilstand.TOM
        val ny = File(fil.path + ".ny")
        val veier = listOf<Pair<String, (File) -> Unit>>(
            "Port 9000" to { f -> henting.hentOpptak(Baichuan(adresse.finn(), mediePort(), bruker, passord), k, linse, hoy, f) },
            "Playback" to { f -> hent("Playback", k.navn, f, henting) },
            "Download" to { f -> hent("Download", k.navn, f, henting) },
        )
        try {
            for ((navn, vei) in veier.sortedBy { it.first != virker }) {
                if (henting.avbrutt) return
                ny.delete()
                val start = System.nanoTime()
                try {
                    vei(ny)
                } catch (e: Exception) {
                    if (henting.avbrutt) return
                    val sek = (System.nanoTime() - start) / 1_000_000_000
                    henting.merk("$navn: ${(e as? Feil)?.message ?: e.javaClass.simpleName} etter $sek s, ${henting.lest} byte")
                    val f = e as? Feil ?: Feil.annet("Kameraet svarte, men ga ikke fra seg opptaket.")
                    if (f.type == Feil.Type.PASSORD) throw f
                    if (feil == null) feil = f
                    continue
                }
                if (henting.avbrutt) return
                val tilstand = Mp4.sjekk(ny)
                henting.merk("$navn: ${tilstand.tekst}")
                if (tilstand > best) {
                    best = tilstand
                    if (!ny.renameTo(fil)) throw Feil.annet("Klarte ikke å lagre klippet. Sjekk om telefonen er full.")
                }
                if (best == Mp4.Tilstand.HEL) {
                    virker = navn
                    return
                }
            }
        } finally {
            ny.delete()
        }
        if (best < Mp4.Tilstand.AVKORTET) throw feil ?: Feil.annet("Kameraet sendte ikke et klipp som kan spilles.")
    }

    private fun mediePort() = valgfritt { kall("GetNetPort").getJSONObject("value").getJSONObject("NetPort").optInt("mediaPort", 9000) }?.takeIf { it > 0 } ?: 9000

    private fun hent(cmd: String, navn: String, fil: File, henting: Henting) {
        val kilde = navn.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
        val start = Regex("(\\d{8})_(\\d{6})").find(navn)?.let { "&start=${it.groupValues[1]}${it.groupValues[2]}" }.orEmpty()
        for (forsok in 0..1) {
            val token = logginn()
            val svar = henting.hent(adresse.finn(), adresse.port, "/cgi-bin/api.cgi?cmd=$cmd&source=$kilde&output=klipp.mp4$start&token=$token", fil, stille)
            henting.merk("$cmd: ${svar.kode} ${svar.type}, ${henting.lest} av ${henting.lengde} byte")
            if (svar.kode !in 200..299) throw Feil.annet("Kameraet svarte med ${svar.kode} da klippet skulle hentes.")
            val tekst = svar.tekst ?: return
            val json = nett { JSONArray(tekst).getJSONObject(0) }
            if (kode(json) != IKKE_INNLOGGET || forsok == 1) throw feil(json, "å hente klipp")
            glem()
        }
    }

    @Synchronized
    fun loggut() {
        val t = token ?: return
        glem()
        runCatching { send("Logout", JSONObject(), 0, t) }
    }

    @Synchronized
    fun provIgjen() {
        avvist = false
    }

    @Synchronized
    private fun glem() {
        token = null
    }

    @Synchronized
    private fun logginn(): String {
        token?.let { if (System.currentTimeMillis() < utloper) return it }
        if (avvist) throw Feil.passord()
        val inn = JSONObject().put("User", JSONObject().put("userName", bruker).put("password", passord))
        val svar = send("Login", inn, 0, "null")
        if (svar.optInt("code", -1) != 0) throw feil(svar, "innlogging").also { avvist = it.type == Feil.Type.PASSORD }
        val t = svar.getJSONObject("value").getJSONObject("Token")
        utloper = System.currentTimeMillis() + (t.optLong("leaseTime", 3600) - 60) * 1000
        return t.getString("name").also { token = it }
    }

    private fun kall(cmd: String, param: JSONObject = JSONObject(), action: Int = 0): JSONObject {
        var svar = send(cmd, param, action, logginn())
        if (kode(svar) == IKKE_INNLOGGET) {
            glem()
            svar = send(cmd, param, action, logginn())
        }
        if (svar.optInt("code", -1) != 0) throw feil(svar, NAVN[cmd] ?: cmd)
        return svar
    }

    private fun send(cmd: String, param: JSONObject, action: Int, token: String): JSONObject {
        val kropp = JSONArray().put(JSONObject().put("cmd", cmd).put("action", action).put("param", param)).toString().toByteArray()
        val c = apne("cmd=$cmd&token=$token")
        return try {
            nett {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setFixedLengthStreamingMode(kropp.size)
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(kropp) }
                if (c.responseCode in 300..399) throw Feil.annet("Kameraet godtar ikke HTTP. Slå på HTTP i nettinnstillingene til kameraet.")
                if (c.responseCode != 200) throw Feil.annet("Kameraet svarte med ${c.responseCode}.")
                JSONArray(c.inputStream.use(::tekst)).getJSONObject(0)
            }
        } finally {
            c.disconnect()
        }
    }

    private fun apne(sporring: String): HttpURLConnection {
        val url = URL("http://${Adresse.iUrl(adresse.finn())}:${adresse.port}/cgi-bin/api.cgi?$sporring")
        return (url.openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 10000
            instanceFollowRedirects = false
        }
    }

    private inline fun <T> nett(gjor: () -> T): T = try {
        gjor()
    } catch (e: IOException) {
        throw Feil.kontakt()
    } catch (e: JSONException) {
        throw Feil.annet("Svaret kom ikke fra et Reolink-kamera, eller appen forstår det ikke.")
    }

    private fun <T> valgfritt(gjor: () -> T): T? = try {
        gjor()
    } catch (e: JSONException) {
        null
    } catch (e: Feil) {
        if (e.type == Feil.Type.PASSORD || e.type == Feil.Type.KONTAKT) throw e
        null
    }

    private fun allePunkter(): List<JSONObject> {
        val liste = kall("GetPtzPreset", kanal(0)).getJSONObject("value").optJSONArray("PtzPreset") ?: return emptyList()
        return (0 until liste.length()).map { liste.getJSONObject(it) }
    }

    private fun kanal(nr: Int) = JSONObject().put("channel", nr)

    private fun sti(url: String) = runCatching { URI(url).rawPath.trimStart('/') }.getOrNull()?.ifEmpty { null }

    private fun tekst(s: InputStream) = s.readBytes().toString(Charsets.UTF_8)

    private fun kode(svar: JSONObject) = svar.optJSONObject("error")?.optInt("rspCode") ?: 0

    private fun feil(svar: JSONObject, hva: String): Feil {
        val detalj = svar.optJSONObject("error")?.optString("detail").orEmpty().lowercase()
        return when {
            "locked" in detalj -> Feil.annet("Kameraet har låst innloggingen etter for mange forsøk. Vent litt.")
            kode(svar) == -5 || "max session" in detalj -> Feil.annet("For mange er logget inn på kameraet. Vent litt.")
            kode(svar) == IKKE_INNLOGGET -> Feil.annet("Kameraet avsluttet innloggingen. Prøv igjen.")
            kode(svar) == -7 || "password" in detalj || "invalid user" in detalj -> Feil.passord()
            kode(svar) == -9 || "not support" in detalj || "ability error" in detalj -> Feil.stottesIkke(hva)
            else -> Feil.annet("Kameraet svarte med feil ${kode(svar)} på $hva.")
        }
    }

    private companion object {
        const val IKKE_INNLOGGET = -6
        val NAVN = mapOf(
            "PtzCtrl" to "styring",
            "GetPtzPreset" to "faste posisjoner",
            "SetPtzPreset" to "å lagre posisjoner",
            "SetMdAlarm" to "å endre følsomheten",
            "SetAiAlarm" to "å endre følsomheten",
            "SetIsp" to "å endre bildet",
            "SetOsd" to "å endre teksten i bildet",
            "SetEnc" to "å endre lyden",
            "SetWhiteLed" to "å styre lyskasteren",
            "SetIrLights" to "å styre nattlyset",
            "SetPowerLed" to "å styre statuslampen",
            "Search" to "søk i opptak",
        )
    }
}
