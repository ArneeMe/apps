package me.arnee.logg

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.text.InputType
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import java.io.File
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Side() {
    private var opptak: Opptak? = null
    private var sender = false
    private var sjekket = false
    private var navn: String? = null
    private var melding = ""
    private var skriv: EditText? = null

    override fun onResume() {
        super.onResume()
        sjekk()
    }

    override fun onStop() {
        if (opptak != null) stopp()
        super.onStop()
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
        if (opptak != null) return stopp()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        opptak = Opptak(File(Lager.venter(this), "${System.currentTimeMillis()}.wav")).also { it.start() }
        melding = "Tar opp …"
        vis()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) return trykk()
        melding = "Logg trenger mikrofonen for å ta opp."
        vis()
    }

    private fun stopp() {
        val o = opptak ?: return
        opptak = null
        melding = "Lagrer …"
        vis()
        Thread {
            o.stopp()
            runOnUiThread { send() }
        }.start()
    }

    private fun send() {
        if (sender) return
        val adresse = Lager.adresse(this)
        val nokkel = Lager.nokkel(this)
        if (adresse.isEmpty() || nokkel.isEmpty()) {
            melding = "Sett opp PC-en først. Opptaket venter."
            return vis()
        }
        val filer = Lager.ventende(this).filter { it != opptak?.fil }
        if (filer.isEmpty()) return
        sender = true
        melding = "Skriver ned …"
        vis()
        val k = applicationContext
        Thread {
            var feil: String? = null
            for (f in filer) {
                val r = runCatching { Server.tekst(adresse, nokkel, f.readBytes()) }
                val tekst = r.getOrNull()
                if (tekst == null) {
                    feil = r.exceptionOrNull()?.message
                    break
                }
                if (tekst.isNotBlank()) Lager.skriv(k, f.name.removeSuffix(".wav").toLong(), tekst)
                f.delete()
            }
            runOnUiThread {
                sender = false
                melding = feil?.let { "Fikk ikke skrevet ned: $it" } ?: ""
                vis()
            }
        }.start()
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val bred = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        val adresse = Lager.adresse(k)
        val harNokkel = Lager.harNokkel(k)
        val ventende = Lager.ventende(k).filter { it != opptak?.fil }
        val felt = Deler.felt(k, "192.168.1.50").apply { setText(adresse) }
        val passord = Deler.felt(k, if (harNokkel) "Passord lagret, skriv for å bytte" else "Passord").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        side(rulle(ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Logg"))
            addView(ui.button(k, if (opptak != null) "Stopp" else "Ta opp", primary = true) { trykk() }, bred)
            if (melding.isNotEmpty()) addView(ui.text(k, melding, muted = true))
            if (ventende.isNotEmpty() && !sender && opptak == null) {
                addView(ui.text(k, "${ventende.size} opptak venter.", muted = true))
                addView(ui.button(k, "Prøv igjen") { send() }, bred)
            }
            val tekstfelt = (skriv ?: Deler.felt(k, "Skriv et innslag", flerlinje = true).also { skriv = it }).also { (it.parent as? ViewGroup)?.removeView(it) }
            addView(tekstfelt)
            addView(ui.button(k, "Legg til") {
                val tekst = tekstfelt.text.toString()
                if (tekst.isBlank()) return@button
                Lager.skriv(k, System.currentTimeMillis(), tekst)
                tekstfelt.setText("")
                vis()
            }, bred)
            Lager.dager(k).take(14).forEach { f ->
                val navn = f.name
                addView(Deler.verdi(k, navn.removeSuffix(".txt"), "Rediger") {
                    startActivity(Intent(k, DagActivity::class.java).putExtra("navn", navn))
                })
                addView(ui.text(k, f.readText().trim()))
            }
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
