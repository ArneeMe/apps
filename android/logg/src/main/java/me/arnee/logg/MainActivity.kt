package me.arnee.logg

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Side() {
    private var sjekket = false
    private var navn: String? = null
    private var melding = ""
    private var skriv: EditText? = null
    private var sok: EditText? = null
    private var dager: LinearLayout? = null
    private var antall = 14

    override fun onResume() {
        super.onResume()
        Sender.endret = { vis() }
        sjekk()
    }

    override fun onPause() {
        Sender.endret = null
        super.onPause()
    }

    private fun sjekk() {
        val adresse = Lager.adresse(this)
        sjekket = false
        vis()
        if (adresse.isEmpty()) return
        Thread {
            val n = Server.status(adresse)
            runOnUiThread {
                navn = n
                sjekket = true
                vis()
            }
        }.start()
    }

    private fun trykk() {
        if (Opptak.aktiv != null) {
            stopService(Intent(this, Tjeneste::class.java))
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        melding = ""
        startForegroundService(Intent(this, Tjeneste::class.java))
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) return trykk()
        melding = "Logg trenger mikrofonen for å ta opp."
        vis()
    }

    private fun fyllDager() {
        val boks = dager ?: return
        val ui = WaddleUi
        val k = this
        boks.removeAllViews()
        val ord = sok?.text.toString().trim().lowercase().split(' ').filter { it.isNotEmpty() }
        val alle = Lager.dager(k).filter { f ->
            ord.isEmpty() || (listOf(f.name, f.readText()) + Lager.felter(k, f.name.removeSuffix(".txt")).values).joinToString(" ").lowercase().let { t -> ord.all { it in t } }
        }
        if (alle.isEmpty() && ord.isNotEmpty()) boks.addView(ui.text(k, "Ingen treff.", muted = true))
        alle.take(antall).forEach { f ->
            val navn = f.name
            boks.addView(ui.column(k, WaddleTokens.SPACE_3).apply {
                addView(Deler.verdi(k, navn.removeSuffix(".txt"), "Rediger") {
                    startActivity(Intent(k, DagActivity::class.java).putExtra("navn", navn))
                })
                Lager.felter(k, navn.removeSuffix(".txt")).forEach { (felt, verdi) -> addView(ui.text(k, "$felt: $verdi", muted = true)) }
                addView(ui.text(k, f.readText().trim()))
            })
        }
        if (alle.size > antall) boks.addView(ui.button(k, "Vis eldre (${alle.size - antall})") {
            antall += 30
            fyllDager()
        })
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val bred = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        val adresse = Lager.adresse(k)
        val harNokkel = Lager.harNokkel(k)
        val tar = Opptak.aktiv != null
        val ventende = Lager.ventende(k).filter { it != Opptak.aktiv?.naa }
        val status = if (tar) "Tar opp …" else melding.ifEmpty { Sender.melding }
        val felt = Deler.felt(k, "192.168.1.50").apply { setText(adresse) }
        val passord = Deler.felt(k, if (harNokkel) "Passord lagret, skriv for å bytte" else "Passord").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        side(rulle(ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Logg"))
            addView(ui.button(k, if (tar) "Stopp" else "Ta opp", primary = true) { trykk() }, bred)
            if (status.isNotEmpty()) addView(ui.text(k, status, muted = true))
            if (ventende.isNotEmpty() && !Sender.aktiv() && !tar) {
                addView(ui.text(k, "${ventende.size} opptak venter.", muted = true))
                addView(ui.button(k, "Prøv igjen") { Sender.send(applicationContext) }, bred)
            }
            val tekstfelt = (skriv ?: Deler.felt(k, "Skriv et innslag", flerlinje = true).also { skriv = it }).also { (it.parent as? ViewGroup)?.removeView(it) }
            addView(tekstfelt)
            addView(ui.button(k, "Legg til") {
                val tekst = tekstfelt.text.toString()
                if (tekst.isBlank()) return@button
                val dag = Lager.skriv(k, System.currentTimeMillis(), tekst)
                tekstfelt.setText("")
                vis()
                val app = applicationContext
                Thread { Sender.fyll(app, dag) }.start()
            }, bred)
            val sokefelt = (sok ?: Deler.felt(k, "Søk i loggen").also {
                sok = it
                it.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(s: Editable?) = fyllDager()
                })
            }).also { (it.parent as? ViewGroup)?.removeView(it) }
            addView(sokefelt)
            dager = ui.column(k, WaddleTokens.SPACE_6).also { addView(it) }
            fyllDager()
            addView(ui.text(k, "Oppsett", WaddleTokens.TEXT_LG, bold = true))
            addView(ui.text(k, when {
                adresse.isEmpty() -> "Ikke satt opp"
                !sjekket -> "Sjekker"
                navn != null -> "$navn svarer"
                else -> "PC-en svarer ikke"
            }, muted = true))
            addView(ui.text(k, "Adressen til PC-en i hjemmenettet, og passordet du valgte da du satte opp logg.py på PC-en. Passordet lagres ikke, bare en nøkkel laget av det.", muted = true))
            addView(felt)
            addView(passord)
            addView(ui.button(k, "Lagre") {
                val a = felt.text.toString().trim()
                val p = passord.text.toString()
                melding = "Lagrer …"
                vis()
                Thread {
                    Lager.settOppsett(k, a, if (p.isNotEmpty()) Server.nokkel(p) else null)
                    runOnUiThread {
                        melding = ""
                        sjekk()
                    }
                }.start()
            }, bred)
            addView(ui.button(k, "Bytt kode") {
                Lager.glemKode(k)
                startActivity(Intent(k, LaasActivity::class.java))
            }, bred)
        }))
    }
}
