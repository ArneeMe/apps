package me.arnee.sms

import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager

data class Samtale(val id: Long, val adresser: List<String>, val utdrag: String, val tid: Long, val lest: Boolean)

data class Melding(val tid: Long, val fraMeg: Boolean, val tekst: String, val bilder: List<Uri>, val feilet: Boolean, val levert: Boolean = false, val fra: String? = null, val sim: Int = Sim.INGEN, val reaksjoner: MutableList<String> = mutableListOf())

class Kontakt(val navn: String, val nummer: String)

object Lager {
    private val navn = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val bilder = object : android.util.LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val bakgrunn = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val hoved = android.os.Handler(android.os.Looper.getMainLooper())
    @Volatile var sisteSamtaler: List<Samtale>? = null
    val sisteMeldinger = java.util.concurrent.ConcurrentHashMap<Long, List<Melding>>()

    fun <T> last(jobb: () -> T, ferdig: (T) -> Unit) {
        bakgrunn.execute {
            val resultat = runCatching(jobb).getOrNull() ?: return@execute
            hoved.post { ferdig(resultat) }
        }
    }

    fun bildeFraMinne(uri: Uri, bredde: Int): Bitmap? = bilder.get("$uri@$bredde")

    fun kanSvare(adresse: String) = adresse.none { it.isLetter() }

    fun standard(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 29 && context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_SMS)) return true
        return Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
    }

    fun navn(context: Context, adresse: String): String = navn.getOrPut(adresse) {
        runCatching {
            context.contentResolver.query(
                Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(adresse)),
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null,
            )?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: adresse
    }

    private fun adresser(context: Context): Map<String, String> {
        val kart = mutableMapOf<String, String>()
        context.contentResolver.query(Uri.parse("content://mms-sms/canonical-addresses"), null, null, null, null)?.use { c ->
            val id = c.getColumnIndex("_id")
            val adresse = c.getColumnIndex("address")
            while (c.moveToNext()) kart[c.getString(id)] = c.getString(adresse)
        }
        return kart
    }

    fun samtaler(context: Context): List<Samtale> {
        val kart = adresser(context)
        val liste = mutableListOf<Samtale>()
        context.contentResolver.query(
            Uri.parse("content://mms-sms/conversations?simple=true"),
            arrayOf("_id", "recipient_ids", "snippet", "date", "read"), null, null, "date DESC",
        )?.use { c ->
            while (c.moveToNext()) {
                val mottakere = (c.getString(1) ?: "").split(" ").mapNotNull { kart[it] }
                liste += Samtale(c.getLong(0), mottakere, c.getString(2) ?: "", c.getLong(3), c.getInt(4) == 1)
            }
        }
        return liste
    }

    fun traad(context: Context, adresse: String): Long = Telephony.Threads.getOrCreateThreadId(context, adresse)

    fun meldinger(context: Context, traad: Long, gruppe: Boolean = false): List<Melding> {
        val liste = mutableListOf<Melding>()
        context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms.BODY, Telephony.Sms.STATUS, Telephony.Sms.SUBSCRIPTION_ID),
            "${Telephony.Sms.THREAD_ID} = ?", arrayOf(traad.toString()), "${Telephony.Sms.DATE} DESC",
        )?.use { c ->
            while (liste.size < MAKS && c.moveToNext()) {
                val type = c.getInt(1)
                liste += Melding(c.getLong(0), type != Telephony.Sms.MESSAGE_TYPE_INBOX, c.getString(2) ?: "", emptyList(), type == Telephony.Sms.MESSAGE_TYPE_FAILED, c.getInt(3) == Telephony.Sms.STATUS_COMPLETE, sim = c.getInt(4))
            }
        }
        class Rad(val id: Long, val dato: Long, val boks: Int, val sim: Int)
        val rader = mutableListOf<Rad>()
        context.contentResolver.query(
            Telephony.Mms.CONTENT_URI,
            arrayOf(Telephony.Mms._ID, Telephony.Mms.DATE, Telephony.Mms.MESSAGE_BOX, Telephony.Mms.SUBSCRIPTION_ID),
            "${Telephony.Mms.THREAD_ID} = ?", arrayOf(traad.toString()), "${Telephony.Mms.DATE} DESC",
        )?.use { c -> while (rader.size < MAKS && c.moveToNext()) rader += Rad(c.getLong(0), c.getLong(1), c.getInt(2), c.getInt(3)) }
        val tekster = mutableMapOf<Long, MutableList<String>>()
        val bildeliste = mutableMapOf<Long, MutableList<Uri>>()
        rader.map { it.id }.chunked(500).forEach { ider ->
            context.contentResolver.query(
                Uri.parse("content://mms/part"), arrayOf("_id", "ct", "text", "mid"),
                "mid IN (${ider.joinToString(",")})", null, null,
            )?.use { d ->
                while (d.moveToNext()) {
                    val type = d.getString(1) ?: ""
                    val mid = d.getLong(3)
                    when {
                        type == "text/plain" -> d.getString(2)?.let { tekster.getOrPut(mid) { mutableListOf() } += it }
                        type.startsWith("image/") -> bildeliste.getOrPut(mid) { mutableListOf() } += Uri.parse("content://mms/part/${d.getLong(0)}")
                    }
                }
            }
        }
        rader.forEach { r ->
            val fra = if (gruppe && r.boks == Telephony.Mms.MESSAGE_BOX_INBOX) {
                context.contentResolver.query(Uri.parse("content://mms/${r.id}/addr"), arrayOf("address"), "type = 137", null, null)?.use { a -> if (a.moveToFirst()) a.getString(0) else null }
            } else null
            liste += Melding(r.dato * 1000, r.boks != Telephony.Mms.MESSAGE_BOX_INBOX, tekster[r.id].orEmpty().joinToString("\n"), bildeliste[r.id].orEmpty(), r.boks == Telephony.Mms.MESSAGE_BOX_FAILED, fra = fra, sim = r.sim)
        }
        return slaSammen(liste.sortedBy { it.tid }).takeLast(MAKS)
    }

    private const val MAKS = 300

    fun lagreListe(context: Context, liste: List<Samtale>) {
        val a = org.json.JSONArray()
        liste.take(200).forEach { s ->
            a.put(org.json.JSONObject().apply {
                put("id", s.id)
                put("adresser", org.json.JSONArray(s.adresser))
                put("navn", org.json.JSONArray(s.adresser.map { navn[it] ?: it }))
                put("utdrag", s.utdrag.take(200))
                put("tid", s.tid)
                put("lest", s.lest)
            })
        }
        runCatching { java.io.File(context.filesDir, "samtaler.json").writeText(a.toString()) }
    }

    fun lesListe(context: Context): List<Samtale>? = runCatching {
        val a = org.json.JSONArray(java.io.File(context.filesDir, "samtaler.json").readText())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val adr = o.getJSONArray("adresser").let { x -> (0 until x.length()).map { x.getString(it) } }
            val nv = o.getJSONArray("navn").let { x -> (0 until x.length()).map { x.getString(it) } }
            adr.zip(nv).forEach { (ad, n) -> navn.putIfAbsent(ad, n) }
            Samtale(o.getLong("id"), adr, o.getString("utdrag"), o.getLong("tid"), o.getBoolean("lest"))
        }
    }.getOrNull()

    private fun slaSammen(liste: List<Melding>): List<Melding> {
        val ut = mutableListOf<Melding>()
        for (m in liste) {
            val r = if (m.bilder.isEmpty()) Reaksjoner.tolk(m.tekst) else null
            val mal = r?.let { reaksjon -> ut.lastOrNull { Reaksjoner.passer(reaksjon.sitat, it.tekst) } }
            if (r != null && mal != null) {
                val hvem = if (m.fraMeg) "Meg" else ""
                val merke = listOf(hvem, r.ord).filter { it.isNotEmpty() }.joinToString(": ")
                if (r.fjernet) mal.reaksjoner.remove(merke) else mal.reaksjoner += merke
            } else {
                ut += m
            }
        }
        return ut
    }

    private fun arkiverte(k: Context): Set<Long> = runCatching {
        val grupper = k.contentResolver.query(ContactsContract.Groups.CONTENT_URI, arrayOf("_id"), "title='Arkiv' AND deleted=0", null, null)?.use { c -> generateSequence { if (c.moveToNext()) c.getLong(0) else null }.toList() }.orEmpty()
        if (grupper.isEmpty()) emptySet() else k.contentResolver.query(ContactsContract.Data.CONTENT_URI, arrayOf("contact_id"), "mimetype='vnd.android.cursor.item/group_membership' AND data1 IN (${grupper.joinToString(",")})", null, null)?.use { c -> generateSequence { if (c.moveToNext()) c.getLong(0) else null }.toSet() }.orEmpty()
    }.getOrDefault(emptySet())

    fun kontakter(context: Context, tekst: String): List<Kontakt> {
        if (tekst.isBlank()) return emptyList()
        val arkiv = arkiverte(context)
        val liste = mutableListOf<Pair<Boolean, Kontakt>>()
        runCatching {
            context.contentResolver.query(
                Uri.withAppendedPath(ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, Uri.encode(tekst)),
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.CONTACT_ID),
                null, null, null,
            )?.use { c ->
                while (c.moveToNext() && liste.count { !it.first } < 12) liste += (c.getLong(2) in arkiv) to Kontakt(c.getString(0) ?: "", c.getString(1) ?: "")
            }
        }
        return liste.sortedBy { it.first }.map { it.second }.take(12).distinctBy { it.nummer.filter { ch -> ch.isDigit() || ch == '+' } }
    }

    fun kopier(context: Context, tekst: String, hemmelig: Boolean = false) {
        val utklipp = android.content.ClipData.newPlainText("melding", tekst)
        if (hemmelig) utklipp.description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
        context.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(utklipp)
    }

    private fun utkastene(context: Context) = context.getSharedPreferences("utkast", Context.MODE_PRIVATE)

    fun utkast(context: Context, traad: Long) = utkastene(context).getString(traad.toString(), "").orEmpty()

    fun settUtkast(context: Context, traad: Long, tekst: String) {
        if (traad < 0 || utkast(context, traad) == tekst) return
        utkastene(context).edit().apply { if (tekst.isBlank()) remove(traad.toString()) else putString(traad.toString(), tekst) }.apply()
    }

    class Treff(val traad: Long, val tid: Long, val tekst: String)

    fun sok(context: Context, q: String): List<Treff> {
        val ut = mutableListOf<Treff>()
        val monster = arrayOf("%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%")
        runCatching {
            context.contentResolver.query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms.THREAD_ID, Telephony.Sms.DATE, Telephony.Sms.BODY), "${Telephony.Sms.BODY} LIKE ? ESCAPE '\\'", monster, "${Telephony.Sms.DATE} DESC")?.use { c ->
                while (c.moveToNext() && ut.size < 100) ut += Treff(c.getLong(0), c.getLong(1), c.getString(2).orEmpty())
            }
        }
        val deler = HashMap<Long, String>()
        runCatching {
            context.contentResolver.query(Uri.parse("content://mms/part"), arrayOf("mid", "text"), "ct='text/plain' AND text LIKE ? ESCAPE '\\'", monster, null)?.use { c -> while (c.moveToNext() && deler.size < 100) deler[c.getLong(0)] = c.getString(1).orEmpty() }
            if (deler.isNotEmpty()) context.contentResolver.query(Telephony.Mms.CONTENT_URI, arrayOf(Telephony.Mms._ID, Telephony.Mms.THREAD_ID, Telephony.Mms.DATE), "_id IN (${deler.keys.joinToString(",")})", null, null)?.use { c ->
                while (c.moveToNext()) ut += Treff(c.getLong(1), c.getLong(2) * 1000, deler[c.getLong(0)].orEmpty())
            }
        }
        return ut.sortedByDescending { it.tid }.take(100)
    }

    private fun arkiv(context: Context) = context.getSharedPreferences("arkiv", Context.MODE_PRIVATE)

    fun arkivert(context: Context, samtale: Samtale): Boolean = arkiv(context).getLong(samtale.id.toString(), -1L) >= samtale.tid

    fun arkiver(context: Context, samtale: Samtale, arkivert: Boolean) {
        arkiv(context).edit().apply {
            if (arkivert) putLong(samtale.id.toString(), samtale.tid) else remove(samtale.id.toString())
        }.apply()
    }

    fun slett(context: Context, traad: Long): Boolean = runCatching {
        context.contentResolver.delete(Uri.parse("content://mms-sms/conversations/$traad"), null, null) > 0
    }.getOrDefault(false)

    fun bilde(context: Context, uri: Uri, bredde: Int): Bitmap? = bilder.get("$uri@$bredde") ?: runCatching {
        val grenser = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, grenser) }
        var skala = 1
        while (grenser.outWidth / (skala * 2) >= bredde) skala *= 2
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = skala }) }
    }.getOrNull()?.also { bilder.put("$uri@$bredde", it) }

    fun lest(context: Context, traad: Long) {
        val verdier = ContentValues().apply { put(Telephony.Sms.READ, 1) }
        runCatching {
            context.contentResolver.update(Telephony.Sms.CONTENT_URI, verdier, "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.READ} = 0", arrayOf(traad.toString()))
            context.contentResolver.update(Telephony.Mms.CONTENT_URI, ContentValues().apply { put(Telephony.Mms.READ, 1) }, "${Telephony.Mms.THREAD_ID} = ? AND ${Telephony.Mms.READ} = 0", arrayOf(traad.toString()))
        }
    }

    fun mottatt(context: Context, adresse: String, tekst: String, tid: Long, sim: Int): Long {
        val traad = traad(context, adresse)
        context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, ContentValues().apply {
            put(Telephony.Sms.ADDRESS, adresse)
            put(Telephony.Sms.BODY, tekst)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.DATE_SENT, tid)
            put(Telephony.Sms.READ, 0)
            put(Telephony.Sms.SEEN, 0)
            put(Telephony.Sms.THREAD_ID, traad)
            put(Telephony.Sms.SUBSCRIPTION_ID, sim)
        })
        return traad
    }

    fun send(context: Context, adresse: String, tekst: String, sim: Int = Sim.standard()) {
        val rad = context.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, ContentValues().apply {
            put(Telephony.Sms.ADDRESS, adresse)
            put(Telephony.Sms.BODY, tekst)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
            put(Telephony.Sms.THREAD_ID, traad(context, adresse))
            put(Telephony.Sms.SUBSCRIPTION_ID, sim)
        })
        val sms = Sim.sms(context, sim)
        val deler = sms.divideMessage(tekst)
        val svar = ArrayList(deler.indices.map {
            PendingIntent.getBroadcast(
                context, ((rad?.lastPathSegment?.toIntOrNull() ?: 0) * 100) + it,
                Intent(context, SendtMottak::class.java).setData(rad),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        })
        val levert = if (Innstillinger.leveringsrapport(context)) ArrayList(deler.indices.map {
            PendingIntent.getBroadcast(
                context, ((rad?.lastPathSegment?.toIntOrNull() ?: 0) * 100) + 50 + it,
                Intent(context, LevertMottak::class.java).setData(rad),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }) else null
        sms.sendMultipartTextMessage(adresse, null, deler, svar, levert)
    }
}
