package me.arnee.pc

import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Activity() {
    private var navn: String? = null
    private var sjekket = false
    private var melding = ""

    private fun prefs() = getSharedPreferences("pc", MODE_PRIVATE)

    override fun onResume() {
        super.onResume()
        sjekk()
    }

    private fun sjekk() {
        val adresse = prefs().getString("adresse", "").orEmpty()
        sjekket = false
        vis()
        if (adresse.isEmpty()) return
        Thread {
            val n = Av.status(adresse)
            runOnUiThread {
                navn = n
                sjekket = true
                vis()
            }
        }.start()
    }

    private fun slaAv() {
        val adresse = prefs().getString("adresse", "").orEmpty()
        val nokkel = prefs().getString("nokkel", "").orEmpty()
        AlertDialog.Builder(this)
            .setMessage("Slå av ${navn ?: "PC-en"}?")
            .setPositiveButton("Slå av") { _, _ ->
                melding = "Sender …"
                vis()
                Thread {
                    val r = runCatching { Av.slaAv(adresse, nokkel) }
                    runOnUiThread {
                        melding = r.exceptionOrNull()?.let { "Fikk ikke slått av. ${feil(it)}" } ?: "${navn ?: "PC-en"} slås av."
                        vis()
                    }
                }.start()
            }
            .setNegativeButton("Avbryt", null)
            .show()
    }

    private fun skjerm(pa: Boolean) {
        val adresse = prefs().getString("adresse", "").orEmpty()
        val nokkel = prefs().getString("nokkel", "").orEmpty()
        melding = "Sender …"
        vis()
        Thread {
            val r = runCatching { Av.skjerm(adresse, nokkel, pa) }
            runOnUiThread {
                melding = r.exceptionOrNull()?.let { "Fikk ikke styrt skjermene. ${feil(it)}" } ?: if (pa) "Skjermene slås på." else "Skjermene slås av."
                vis()
            }
        }.start()
    }

    private fun feil(e: Throwable) = if (e is java.io.IOException) "Fant ikke PC-en. Sjekk adressen, at PC-en er på samme nett, og at pc-av kjører på PC-en." else e.message.orEmpty()

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val adresse = prefs().getString("adresse", "").orEmpty()
        val harNokkel = prefs().contains("nokkel")
        val felt = Deler.felt(k, "192.168.1.50").apply { setText(adresse) }
        val passord = Deler.felt(k, if (harNokkel) "Passord lagret, skriv for å bytte" else "Passord").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val bred = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "PC", "reload", "Sjekk igjen") { sjekk() })
            addView(ui.box(k).apply {
                addView(Deler.verdi(k, navn ?: "PC-en", when {
                    adresse.isEmpty() -> "Ikke satt opp"
                    !sjekket -> "Sjekker"
                    navn != null -> "Påslått"
                    else -> "Svarer ikke"
                }))
            })
            if (adresse.isNotEmpty() && harNokkel) {
                addView(ui.button(k, "Slå av", primary = true) { slaAv() }, bred)
                addView(ui.row(k).apply {
                    val fyll = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    addView(ui.button(k, "Skjermer av") { skjerm(false) }, fyll)
                    addView(ui.button(k, "Skjermer på") { skjerm(true) }, fyll)
                })
            }
            if (melding.isNotEmpty()) addView(ui.text(k, melding, muted = true))
            val nytt = adresse.isEmpty() || !harNokkel || (sjekket && navn == null)
            addView(ui.text(k, if (nytt) "Kom i gang" else "Oppsett", WaddleTokens.TEXT_LG, bold = true))
            if (nytt) {
                addView(ui.text(k, "PC-en trenger av.py og av.service fra pc-mappen i github.com/arneeme/apps. Kjør på PC-en:", muted = true))
                addView(ui.text(k, "sudo cp av.py /usr/local/bin/\nsudo cp av.service /etc/systemd/system/pc-av.service\nsudo python3 /usr/local/bin/av.py oppsett\nsudo systemctl enable --now pc-av").apply { setTextIsSelectable(true) })
            }
            addView(ui.text(k, if (nytt) "Oppsettet spør etter et passord. Skriv det samme passordet her, sammen med PC-ens adresse i hjemmenettet. Appen bruker port 7777 hvis du ikke skriver en annen. Passordet lagres ikke, bare en nøkkel laget av det." else "Adressen til PC-en i hjemmenettet, og passordet fra av.py oppsett. Passordet lagres ikke, bare en nøkkel laget av det.", muted = true))
            addView(felt)
            addView(passord)
            addView(ui.button(k, "Lagre") {
                val a = felt.text.toString().trim()
                val p = passord.text.toString()
                melding = "Lagrer …"
                vis()
                Thread {
                    val e = prefs().edit().putString("adresse", a)
                    if (p.isNotEmpty()) e.putString("nokkel", Av.nokkel(p))
                    e.apply()
                    runOnUiThread {
                        melding = ""
                        sjekk()
                    }
                }.start()
            }, bred)
        })
        Deler.tastatur(this)
    }
}
