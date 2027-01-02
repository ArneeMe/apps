package me.arnee.telefon

import android.app.Activity
import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.database.ContentObserver
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.telecom.TelecomManager
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Activity() {
    private var fane = "tastatur"
    private var utenKontakt = false
    private var nummer = ""
    private var sok = ""
    private var logg: List<Anrop> = emptyList()
    private var kontakter: List<Kontakt> = emptyList()
    private var sokefelt: EditText? = null
    private var treff: LinearLayout? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fane = Data.innstilling(this, "start", "tastatur")
        apne(intent)
        val mangler = Data.tillatelser().filter { !Data.har(this, it) }
        if (mangler.isNotEmpty()) requestPermissions(mangler.toTypedArray(), 1)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        apne(intent)
        vis()
    }

    private fun apne(i: Intent?) {
        val tall = i?.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart ?: return
        nummer = tall.filter { it.isDigit() || it in "+*#" }
        fane = "tastatur"
    }

    private val hentLogg = Runnable {
        Thread {
            val l = lesLogg()
            runOnUiThread { nyLogg(l) }
        }.start()
    }

    private val loggvakt = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selv: Boolean) {
            window.decorView.removeCallbacks(hentLogg)
            window.decorView.postDelayed(hentLogg, 300)
        }
    }

    private fun lesLogg() = runCatching { Data.logg(this) }.getOrDefault(emptyList()).onEach { Data.navn(this, it.nummer) }

    private fun nyLogg(l: List<Anrop>) {
        if (isDestroyed) return
        logg = l
        if (fane == "logg") vis()
    }

    private val samtale: () -> Unit = {
        runOnUiThread {
            if (Samtaler.liste.any { Samtaler.tilstand(it) == android.telecom.Call.STATE_RINGING }) startActivity(Intent(this, SamtaleActivity::class.java))
            vis()
        }
    }

    override fun onResume() {
        super.onResume()
        Samtaler.lyttere.add(samtale)
        runCatching { contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, loggvakt) }
        last()
    }

    override fun onPause() {
        super.onPause()
        Samtaler.lyttere.remove(samtale)
        contentResolver.unregisterContentObserver(loggvakt)
        window.decorView.removeCallbacks(hentLogg)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) = last()

    @Deprecated("Activity API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == 2 && !Data.standard(this)) Toast.makeText(this, "Ble ikke standard. Velg Telefon under Standardapper.", Toast.LENGTH_LONG).show()
        vis()
    }

    private fun last() {
        vis()
        Thread {
            Data.glemNavn()
            val l = lesLogg()
            runOnUiThread {
                nyLogg(l)
                if (fane == "tastatur" && nummer.isNotEmpty()) vis()
            }
            val k = runCatching { Data.kontakter(this) }.getOrDefault(emptyList())
            runOnUiThread {
                kontakter = k
                if (fane == "kontakter") fyllTreff() else if (fane == "tastatur" && nummer.isNotEmpty()) vis()
            }
        }.start()
    }

    private fun gjorStandard() {
        if (Build.VERSION.SDK_INT >= 29) {
            startActivityForResult(getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_DIALER), 2)
        } else {
            startActivityForResult(Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName), 2)
        }
    }

    private fun valg(tall: String) {
        if (Data.innstilling(this, "trykk", "ring") == "ring") {
            ring(tall)
        } else {
            nummer = Data.rent(tall)
            fane = "tastatur"
            vis()
        }
    }

    private fun faneknapp(tekst: String, valgt: Boolean, trykk: () -> Unit) = WaddleUi.button(this, tekst, primary = valgt) { trykk() }.apply {
        val pad = WaddleUi.dp(this@MainActivity, WaddleTokens.SPACE_2)
        setPadding(pad, 0, pad, 0)
        maxLines = 1
    }

    private fun ikon(navn: String, beskrivelse: String, trykk: () -> Unit) = WaddleUi.icon(this, navn).apply {
        val side = WaddleUi.dp(context, WaddleTokens.SPACE_12)
        val pad = WaddleUi.dp(context, WaddleTokens.SPACE_3)
        layoutParams = LinearLayout.LayoutParams(side, side)
        setPadding(pad, pad, pad, pad)
        contentDescription = beskrivelse
        Deler.klikkbar(this, trykk)
    }

    private fun loggmeny(a: Anrop) {
        val valg = ArrayList<Pair<String, () -> Unit>>()
        if (a.nummer.isNotEmpty()) {
            valg += "Endre nummeret først" to {
                nummer = a.nummer
                fane = "tastatur"
                vis()
            }
            valg += "Send melding" to { runCatching { startActivity(Intent(Intent.ACTION_SENDTO, android.net.Uri.fromParts("smsto", a.nummer, null))) }.onFailure { si("Fant ingen app for meldinger.") } }
            valg += "Kopier nummeret" to { kopier(a.nummer) }
            if (Data.navn(this, a.nummer) == null) valg += "Lagre som kontakt" to { lagre(a.nummer, true) }
        }
        valg += (if (utenKontakt) "Slett alle fra loggen" else "Slett fra loggen") to { if (!Data.slettLogg(this, a, utenKontakt)) si("Fikk ikke slettet.") else hentLogg.run() }
        android.app.AlertDialog.Builder(this).setTitle(Data.navn(this, a.nummer) ?: a.nummer.ifEmpty { "Ukjent nummer" }).setItems(valg.map { it.first }.toTypedArray()) { _, i -> valg[i].second() }.show()
    }

    private fun si(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    private fun lagre(tall: String, finnes: Boolean) {
        if (!Data.lagreKontakt(this, tall, finnes)) si("Fant ingen app for kontakter.")
    }

    private fun limInn() {
        val tekst = getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        val funnet = Nummertekst.finn(tekst) ?: return si("Fant ikke noe nummer å lime inn.")
        nummer = funnet
        vis()
    }

    private fun kopier(tall: String = nummer) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Telefonnummer", tall))
        if (Build.VERSION.SDK_INT < 33) si("Kopiert")
    }

    private fun ring(tall: String) {
        if (!Data.ring(this, tall)) Toast.makeText(this, "Fikk ikke ringe. Gi Telefon lov til å ringe.", Toast.LENGTH_LONG).show()
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val fyll = { LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Telefon", "settings-cog", "Innstillinger") { startActivity(Intent(k, InnstillingerActivity::class.java)) })
            if (!Data.standard(k)) addView(ui.box(k).apply {
                addView(ui.text(k, "Telefon er ikke standard telefonapp ennå. Den kan ringe ut, men samtaler inn går til den gamle appen. Trykk under og velg Telefon.", muted = true))
                addView(ui.button(k, "Gjør til standard", primary = true) { gjorStandard() })
            })
            Samtaler.gjeldende()?.let {
                addView(ui.button(k, "Tilbake til samtalen", primary = true) { startActivity(Intent(k, SamtaleActivity::class.java)) })
            }
            addView(ui.row(k).apply {
                listOf("tastatur" to "Tastatur", "logg" to "Logg", "kontakter" to "Kontakter").forEach { (n, tekst) ->
                    addView(faneknapp(tekst, fane == n) {
                        fane = n
                        vis()
                    }, fyll())
                }
            })
            when (fane) {
                "tastatur" -> {
                    val favoritter = Data.favoritter(k)
                    if (favoritter.isNotEmpty()) addView(GridLayout(k).apply {
                        columnCount = 2
                        val mellom = ui.dp(k, WaddleTokens.SPACE_1)
                        favoritter.forEach { (navn, tall) ->
                            addView(ui.button(k, navn) { ring(tall) }.apply {
                                maxLines = 1
                                ellipsize = android.text.TextUtils.TruncateAt.END
                            }, GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply {
                                width = 0
                                setMargins(mellom, mellom, mellom, mellom)
                            })
                        }
                    }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                    val navn = Data.navn(k, nummer)
                    addView(Ledig(k).apply {
                        if (navn == null) Forslag.finn(nummer, kontakter).forEach { c -> addView(Deler.klikkbar(ui.listRow(k, c.navn, "${c.etikett} · ${c.nummer}", "user")) { valg(c.nummer) }) }
                    }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
                    addView(ui.row(k).apply {
                        addView(ikon("clipboard", "Lim inn nummer") { limInn() })
                        addView(ui.text(k, nummer.ifEmpty { " " }, WaddleTokens.TEXT_XL, bold = true).apply {
                            gravity = Gravity.CENTER
                            setOnLongClickListener {
                                if (nummer.isEmpty()) limInn() else kopier()
                                true
                            }
                        }, fyll())
                        addView(ikon("copy", "Kopier nummer") { kopier() }.apply { visibility = if (nummer.isEmpty()) View.INVISIBLE else View.VISIBLE })
                    })
                    val kanLagres = navn == null && nummer.length >= 3 && nummer.none { it in "*#" }
                    addView(FrameLayout(k).apply {
                        minimumHeight = ui.dp(k, WaddleTokens.SPACE_12)
                        if (kanLagres) addView(ui.row(k, WaddleTokens.SPACE_3).apply {
                            addView(ui.button(k, "Ny kontakt") { lagre(nummer, false) }, fyll())
                            addView(ui.button(k, "Til en kontakt") { lagre(nummer, true) }.apply { contentDescription = "Legg til i en kontakt" }, fyll())
                        }) else addView(ui.text(k, navn ?: " ", muted = true).apply { gravity = Gravity.CENTER_HORIZONTAL })
                    })
                    addView(Tastatur.lag(k, { tegn ->
                        nummer += tegn
                        vis()
                    }) { tegn ->
                        if (tegn == '0') {
                            nummer += '+'
                            vis()
                        }
                        tegn == '0'
                    }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                    addView(ui.row(k, WaddleTokens.SPACE_3).apply {
                        addView(ui.button(k, "Slett") {
                            nummer = nummer.dropLast(1)
                            vis()
                        }.apply {
                            setOnLongClickListener {
                                nummer = ""
                                vis()
                                true
                            }
                        }, fyll())
                        addView(ui.button(k, "Ring", primary = true) {
                            if (nummer.isEmpty()) nummer = logg.firstOrNull { it.type == CallLog.Calls.OUTGOING_TYPE }?.nummer.orEmpty() else ring(nummer)
                            vis()
                        }, fyll())
                    })
                }
                "logg" -> {
                    addView(ui.row(k).apply {
                        listOf(false to "Alle", true to "Uten kontakt").forEach { (v, t) ->
                            addView(faneknapp(t, utenKontakt == v) {
                                utenKontakt = v
                                vis()
                            }, fyll())
                        }
                    })
                    val antall = logg.groupingBy { Data.rent(it.nummer) }.eachCount()
                    val vises = if (utenKontakt) logg.filter { it.nummer.isNotEmpty() && Data.navn(k, it.nummer) == null }.distinctBy { Data.rent(it.nummer) } else logg
                    if (vises.isEmpty() && logg.isNotEmpty()) addView(ui.text(k, "Alle du har snakket med, er lagret som kontakter.", muted = true))
                    else if (logg.isEmpty()) addView(ui.text(k, if (Data.har(k, android.Manifest.permission.READ_CALL_LOG)) "Ingen samtaler ennå." else "Telefon får ikke lese anropsloggen.", muted = true))
                    else addView(ui.box(k).apply {
                        val format = SimpleDateFormat("d. MMM HH:mm", Locale.forLanguageTag("nb"))
                        vises.forEachIndexed { i, a ->
                            if (i > 0) addView(ui.divider(k))
                            val (ikon, type) = when (a.type) {
                                CallLog.Calls.OUTGOING_TYPE -> "phone-outgoing" to "Utgående"
                                CallLog.Calls.MISSED_TYPE -> "phone" to "Ubesvart"
                                CallLog.Calls.REJECTED_TYPE -> "phone" to "Avvist"
                                CallLog.Calls.BLOCKED_TYPE -> "phone" to "Blokkert"
                                else -> "phone-call" to "Innkommende"
                            }
                            val varighet = if (a.varighet > 0) " · " + (if (a.varighet >= 60) "${a.varighet / 60} min" else "${a.varighet} s") else ""
                            val rad = ui.listRow(k, a.navn ?: Data.navn(k, a.nummer) ?: a.nummer.ifEmpty { "Ukjent nummer" }, "$type · ${format.format(Date(a.tid))}$varighet" + (antall[Data.rent(a.nummer)]?.takeIf { utenKontakt && it > 1 }?.let { " · $it ganger" } ?: ""), ikon)
                            if (a.nummer.isNotEmpty() && Data.navn(k, a.nummer) == null) rad.addView(ikon("plus", "Lagre ${a.nummer} som kontakt") { lagre(a.nummer, true) })
                            if (a.type == CallLog.Calls.MISSED_TYPE) (rad.getChildAt(1) as? LinearLayout)?.getChildAt(0)?.let { (it as android.widget.TextView).setTextColor(ui.palette(k).accent) }
                            addView(Deler.klikkbar(rad) { valg(a.nummer) }.apply {
                                setOnLongClickListener {
                                    loggmeny(a)
                                    true
                                }
                            })
                        }
                    })
                }
                else -> {
                    val felt = sokefelt ?: Deler.felt(k, "Søk").apply {
                        addTextChangedListener(object : TextWatcher {
                            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                            override fun afterTextChanged(s: Editable?) {
                                sok = s.toString()
                                fyllTreff()
                            }
                        })
                    }.also { sokefelt = it }
                    (felt.parent as? LinearLayout)?.removeView(felt)
                    addView(felt)
                    treff = ui.box(k)
                    addView(treff)
                    fyllTreff()
                }
            }
            if (fane != "tastatur") addView(ui.text(k, if (Data.innstilling(k, "trykk", "ring") == "ring") "Trykk for å ringe. Hold inne for ${if (fane == "logg") "flere valg" else "å endre nummeret først"}." else "Trykk for å legge nummeret i tastaturet.", WaddleTokens.TEXT_SM, muted = true))
            if (fane == "kontakter") addView(ui.text(k, "Trykk på stjerna for å legge kontakten øverst på tastaturet.", WaddleTokens.TEXT_SM, muted = true))
        }, fane)
        (findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0) as? android.widget.ScrollView)?.isFillViewport = true
        Deler.tastatur(this)
    }

    private fun fyllTreff() {
        val boks = treff ?: return
        val ui = WaddleUi
        val k = this
        boks.removeAllViews()
        val q = sok.trim().lowercase()
        val sifre = q.filter { it.isDigit() }
        val liste = kontakter.sortedBy { it.arkivert }.filter { (q.isNotEmpty() || !it.arkivert) && (q.isEmpty() || it.navn.lowercase().contains(q) || (sifre.isNotEmpty() && it.nummer.filter { c -> c.isDigit() }.contains(sifre))) }.take(150)
        if (liste.isEmpty()) {
            boks.addView(ui.text(k, if (!Data.har(k, android.Manifest.permission.READ_CONTACTS)) "Telefon får ikke lese kontaktene." else if (q.isNotEmpty()) "Ingen treff." else "Ingen kontakter.", muted = true))
            return
        }
        liste.forEachIndexed { i, c ->
            if (i > 0) boks.addView(ui.divider(k))
            val rad = ui.listRow(k, c.navn, "${if (c.arkivert) "Arkivert · " else ""}${c.etikett} · ${c.nummer}", "user")
            val fav = Data.favoritt(k, c.nummer)
            val side = ui.dp(k, WaddleTokens.SPACE_12)
            val pad = ui.dp(k, WaddleTokens.SPACE_3)
            rad.addView(ui.icon(k, "star", color = if (fav) ui.palette(k).accent else ui.palette(k).muted).apply {
                layoutParams = LinearLayout.LayoutParams(side, side)
                setPadding(pad, pad, pad, pad)
                contentDescription = if (fav) "Fjern fra favoritter" else "Legg til i favoritter"
                isClickable = true
                setOnClickListener {
                    Data.byttFavoritt(k, c.navn, c.nummer)
                    fyllTreff()
                }
            })
            boks.addView(Deler.klikkbar(rad) { valg(c.nummer) }.apply {
                setOnLongClickListener {
                    nummer = c.nummer.filter { ch -> ch.isDigit() || ch == '+' }
                    fane = "tastatur"
                    vis()
                    true
                }
            })
        }
    }
}

private class Ledig(k: android.content.Context) : LinearLayout(k) {
    init {
        orientation = VERTICAL
        gravity = Gravity.BOTTOM
    }

    override fun onMeasure(b: Int, h: Int) {
        if (MeasureSpec.getMode(h) != MeasureSpec.EXACTLY) return setMeasuredDimension(MeasureSpec.getSize(b), 0)
        var brukt = 0
        for (i in 0 until childCount) getChildAt(i).run {
            visibility = VISIBLE
            measure(b, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            brukt += measuredHeight
            if (brukt > MeasureSpec.getSize(h)) visibility = GONE
        }
        super.onMeasure(b, h)
    }
}
