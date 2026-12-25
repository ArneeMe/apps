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

class Api(private val adresse: Adresse, private val bruker: String, private val passord: String) {
    private var token: String? = null
    private var utloper = 0L
    private var avvist = false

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
            zoom = valgfritt { zoom(kall("GetZoomFocus", kanal(0), 1)) },
        )
    }

    fun ptz(op: String, hastighet: Int? = null, punkt: Int? = null) {
        val p = kanal(0).put("op", op)
        if (hastighet != null) p.put("speed", hastighet)
        if (punkt != null) p.put("id", punkt)
        kall("PtzCtrl", p)
    }

    fun zoomTil(pos: Int) {
        kall("StartZoomFocus", JSONObject().put("ZoomFocus", kanal(0).put("op", "ZoomPos").put("pos", pos)))
    }

    fun snu() {
        val isp = kall("GetIsp", kanal(0)).getJSONObject("value").optJSONObject("Isp")
        if (isp == null || !isp.has("rotation") || !isp.has("mirroring")) throw Feil.stottesIkke("å snu bildet")
        listOf("rotation", "mirroring").forEach { isp.put(it, 1 - isp.getInt(it)) }
        kall("SetIsp", JSONObject().put("Isp", isp))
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

    fun hent(navn: String, fil: File, avbrutt: () -> Boolean, framdrift: (Long, Long) -> Unit) {
        val kilde = navn.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
        for (forsok in 0..1) {
            val c = apne("cmd=Download&source=$kilde&output=klipp.mp4&token=${logginn()}")
            try {
                nett {
                    if (c.responseCode != 200) throw Feil.annet("Kameraet svarte med ${c.responseCode}.")
                    if (c.contentType.orEmpty().startsWith("text/")) {
                        val svar = JSONArray(c.inputStream.use(::tekst)).getJSONObject(0)
                        if (forsok == 0 && kode(svar) == IKKE_INNLOGGET) glem() else throw feil(svar, "å hente opptak")
                    } else {
                        val lengde = c.contentLengthLong
                        if (lengde > (fil.parentFile?.usableSpace ?: Long.MAX_VALUE)) throw Feil.annet("Det er ikke nok plass på telefonen til klippet.")
                        lagre(c.inputStream, fil, lengde, avbrutt, framdrift)
                        return
                    }
                }
            } finally {
                c.disconnect()
            }
        }
    }

    private fun lagre(inn: InputStream, fil: File, lengde: Long, avbrutt: () -> Boolean, framdrift: (Long, Long) -> Unit) {
        var lest = 0L
        fil.outputStream().use { ut ->
            val b = ByteArray(65536)
            while (!avbrutt()) {
                val n = inn.read(b)
                if (n < 0 || avbrutt()) break
                try {
                    ut.write(b, 0, n)
                } catch (e: IOException) {
                    throw Feil.annet("Klarte ikke å lagre klippet. Sjekk om telefonen er full.")
                }
                lest += n
                framdrift(lest, lengde)
            }
        }
        if (avbrutt()) return
        if (lest == 0L || (lengde >= 0 && lest < lengde)) throw Feil.kontakt()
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

    private fun zoom(svar: JSONObject): Zoom {
        val naa = svar.getJSONObject("value").getJSONObject("ZoomFocus").getJSONObject("zoom").getInt("pos")
        val omrade = svar.getJSONObject("range").getJSONObject("ZoomFocus").getJSONObject("zoom").getJSONObject("pos")
        return Zoom(omrade.getInt("min"), omrade.getInt("max"), naa)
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
            "StartZoomFocus" to "zoom",
            "GetPtzPreset" to "faste posisjoner",
            "SetPtzPreset" to "å lagre posisjoner",
            "GetIsp" to "å snu bildet",
            "SetIsp" to "å snu bildet",
            "Search" to "søk i opptak",
        )
    }
}
