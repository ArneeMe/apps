package me.arnee.utklipp

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import java.text.DateFormat
import java.util.Date
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Activity() {
    private var utkast = ""
    private var visOppsett = false
    private var status: String? = null
    private var meldinger: List<Melding>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val delt = intent?.takeIf { it.action == Intent.ACTION_SEND }?.getStringExtra(Intent.EXTRA_TEXT)
        if (delt != null && savedInstanceState == null) utkast = delt
    }

    override fun onResume() {
        super.onResume()
        hent()
    }

    private fun bakgrunn(jobb: () -> Unit) {
        Thread {
            if (meldinger == null) runCatching { Postkasse.meldinger(this) }.onSuccess { lagret ->
                runOnUiThread {
                    meldinger = lagret
                    vis()
                }
            }
            val resultat = runCatching(jobb)
            val nye = runCatching { Postkasse.meldinger(this) }.getOrNull()
            runOnUiThread {
                status = if (resultat.isFailure) "Fikk ikke kontakt med postkassen. Sjekk nettet og prøv igjen." else null
                if (nye != null) meldinger = nye
                vis()
            }
        }.start()
    }

    private fun hent() {
        vis()
        bakgrunn { Postkasse.hent(this) }
    }

    private fun send(tekst: String) {
        if (tekst.isBlank()) return
        utkast = ""
        bakgrunn { Postkasse.send(this, tekst) }
    }

    private fun utklipp(): String =
        getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString() ?: ""

    private fun hjelp() {
        AlertDialog.Builder(this)
            .setTitle("Slik virker det")
            .setMessage(
                "Utklipp sender tekst mellom telefonen og PC-en. Teksten krypteres før den sendes.\n\n" +
                    "PC-en trenger skriptet pc/utklipp.py fra ArneeMe/apps på GitHub:\n" +
                    "1. Kjør pip install cryptography.\n" +
                    "2. Trykk Oppsett her og Kopier kobling.\n" +
                    "3. Kjør python3 utklipp.py koble '<kobling>' på PC-en.\n" +
                    "4. Send med utklipp.py send <tekst>, eller utklipp.py utklipp for det du har kopiert. utklipp.py kopier henter det siste fra telefonen.\n\n" +
                    "Trykk på en melding for å kopiere den. Meldingene ligger på serveren i 12 timer, så trykk Hent hvis noe mangler. Vil du bruke flere telefoner, lim samme kobling inn under Oppsett på dem."
            )
            .setPositiveButton("OK", null)
            .show()
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, java.util.Locale("nb", "NO"))
        val innhold = ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Utklipp", "info-box", "Hjelp") { hjelp() })
            status?.let { addView(ui.text(k, it, muted = true)) }
            addView(ui.box(k).apply {
                val liste = meldinger?.takeLast(50)?.reversed()
                if (liste?.isEmpty() == true) addView(ui.text(k, "Ingen meldinger ennå. Skriv noe under, eller send fra PC-en.", muted = true))
                liste?.forEachIndexed { i, m ->
                    if (i > 0) addView(ui.divider(k))
                    addView(Deler.klikkbar(ui.listRow(k, m.tekst, "${m.fra}, ${format.format(Date(m.tid))}")) {
                        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("melding", m.tekst))
                        Toast.makeText(k, "Kopiert", Toast.LENGTH_SHORT).show()
                    })
                }
            })
            addView(ui.box(k).apply {
                val felt = Deler.felt(k, "Skriv", flerlinje = true).apply {
                    setText(utkast)
                    addTextChangedListener(object : android.text.TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                        override fun afterTextChanged(s: android.text.Editable?) {
                            utkast = s.toString()
                        }
                    })
                }
                addView(felt)
                addView(ui.row(k).apply {
                    addView(ui.button(k, "Send", primary = true) { send(utkast) })
                    addView(ui.button(k, "Send utklipp") { send(utklipp()) })
                })
            })
            addView(ui.row(k).apply {
                addView(ui.button(k, "Hent") { hent() })
                addView(ui.button(k, if (visOppsett) "Skjul oppsett" else "Oppsett") {
                    visOppsett = !visOppsett
                    vis()
                })
            })
            if (visOppsett) {
                addView(ui.box(k).apply {
                    addView(ui.text(k, "Kobling", WaddleTokens.TEXT_LG, bold = true))
                    addView(ui.text(k, "Lim den inn i PC-skriptet. Alt etter # er nøkkelen og forlater aldri enhetene.", muted = true))
                    addView(ui.text(k, Postkasse.kobling(k), WaddleTokens.TEXT_SM).apply { setTextIsSelectable(true) })
                    addView(ui.button(k, "Kopier kobling") {
                        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("kobling", Postkasse.kobling(k)))
                        Toast.makeText(k, "Kopiert", Toast.LENGTH_SHORT).show()
                    })
                    val ny = Deler.felt(k, "Lim inn annen kobling")
                    addView(ny)
                    addView(ui.button(k, "Bruk kobling") {
                        val tekst = ny.text.toString()
                        if (tekst.startsWith("https://") && tekst.contains("#")) {
                            AlertDialog.Builder(k)
                                .setMessage("Bytte kobling? Enheter som bruker den gamle, må få den nye.")
                                .setPositiveButton("Bytt") { _, _ ->
                                    Postkasse.settKobling(k, tekst)
                                    hent()
                                }
                                .setNegativeButton("Avbryt", null)
                                .show()
                        } else {
                            Toast.makeText(k, "Koblingen må starte med https:// og ha en # med nøkkel.", Toast.LENGTH_LONG).show()
                        }
                    })
                })
            }
        }
        ui.screen(this, innhold)
        Deler.tastatur(this)
    }
}
