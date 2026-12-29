package me.arnee.telefon

import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.telecom.TelecomManager
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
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

    private val samtale: () -> Unit = {
        runOnUiThread {
            if (Samtaler.liste.any { Samtaler.tilstand(it) == android.telecom.Call.STATE_RINGING }) startActivity(Intent(this, SamtaleActivity::class.java))
            vis()
        }
    }

    override fun onResume() {
        super.onResume()
        Samtaler.lyttere.add(samtale)
        last()
    }

    override fun onPause() {
        super.onPause()
        Samtaler.lyttere.remove(samtale)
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
            val l = runCatching { Data.logg(this) }.getOrDefault(emptyList())
            l.filter { it.navn == null }.forEach { Data.navn(this, it.nummer) }
            runOnUiThread {
                logg = l
                if (fane == "logg") vis()
            }
            val k = runCatching { Data.kontakter(this) }.getOrDefault(emptyList())
            runOnUiThread {
                kontakter = k
                if (fane == "kontakter") fyllTreff()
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
                    addView(android.view.View(k), LinearLayout.LayoutParams(0, 0, 1f))
                    addView(ui.text(k, nummer.ifEmpty { " " }, WaddleTokens.TEXT_XL, bold = true).apply { gravity = Gravity.CENTER_HORIZONTAL })
                    addView(ui.text(k, Data.navn(k, nummer) ?: " ", muted = true).apply { gravity = Gravity.CENTER_HORIZONTAL })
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
                    if (logg.isEmpty()) addView(ui.text(k, if (Data.har(k, android.Manifest.permission.READ_CALL_LOG)) "Ingen samtaler ennå." else "Telefon får ikke lese anropsloggen.", muted = true))
                    else addView(ui.box(k).apply {
                        val format = SimpleDateFormat("d. MMM HH:mm", Locale.forLanguageTag("nb"))
                        logg.forEachIndexed { i, a ->
                            if (i > 0) addView(ui.divider(k))
                            val (ikon, type) = when (a.type) {
                                CallLog.Calls.OUTGOING_TYPE -> "phone-outgoing" to "Utgående"
                                CallLog.Calls.MISSED_TYPE -> "phone" to "Ubesvart"
                                CallLog.Calls.REJECTED_TYPE -> "phone" to "Avvist"
                                CallLog.Calls.BLOCKED_TYPE -> "phone" to "Blokkert"
                                else -> "phone-call" to "Innkommende"
                            }
                            val varighet = if (a.varighet > 0) " · " + (if (a.varighet >= 60) "${a.varighet / 60} min" else "${a.varighet} s") else ""
                            val rad = ui.listRow(k, a.navn ?: Data.navn(k, a.nummer) ?: a.nummer.ifEmpty { "Ukjent nummer" }, "$type · ${format.format(Date(a.tid))}$varighet", ikon)
                            if (a.type == CallLog.Calls.MISSED_TYPE) (rad.getChildAt(1) as? LinearLayout)?.getChildAt(0)?.let { (it as android.widget.TextView).setTextColor(ui.palette(k).accent) }
                            addView(Deler.klikkbar(rad) { valg(a.nummer) }.apply {
                                setOnLongClickListener {
                                    nummer = a.nummer
                                    fane = "tastatur"
                                    vis()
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
            if (fane != "tastatur") addView(ui.text(k, if (Data.innstilling(k, "trykk", "ring") == "ring") "Trykk for å ringe. Hold inne for å endre nummeret først." else "Trykk for å legge nummeret i tastaturet.", WaddleTokens.TEXT_SM, muted = true))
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
