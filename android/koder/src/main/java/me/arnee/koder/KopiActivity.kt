package me.arnee.koder

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.text.InputType
import android.text.format.DateFormat
import android.view.WindowManager
import android.widget.EditText
import java.util.Date
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class KopiActivity : Laast() {
    private var melding = ""
    private var opptatt = false
    private var passord = ""

    override fun onResume() {
        super.onResume()
        vis()
        lasOpp()
    }

    override fun last() = vis()

    private fun vis() {
        val ui = WaddleUi
        val k = this
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Sikkerhetskopi"))
            if (!apen) {
                addView(ui.text(k, "Låst.", muted = true))
                addView(ui.button(k, "Lås opp", primary = true) { lasOpp() })
                return@apply
            }
            if (melding.isNotEmpty()) addView(ui.text(k, melding, bold = true))
            if (opptatt) return@apply
            addView(ui.box(k).apply {
                addView(ui.text(k, "Ta kopi", WaddleTokens.TEXT_LG, bold = true))
                if (Lager.harKopi(k)) {
                    val tid = Lager.kopiert(k)
                    addView(ui.text(k, when {
                        tid == 0L -> "Kopien er ikke skrevet ennå."
                        else -> "Sist skrevet ${DateFormat.getDateFormat(k).format(Date(tid))} ${DateFormat.getTimeFormat(k).format(Date(tid))}." + if (Lager.utdatert(k)) " Den mangler de siste endringene." else ""
                    }))
                    addView(ui.text(k, "Kopien skrives på nytt hver gang du endrer noe.", muted = true))
                    addView(ui.button(k, "Skriv nå") { kopier() })
                    addView(ui.button(k, "Bytt fil eller passord") { nyKopi() })
                    addView(ui.button(k, "Stopp kopiering") {
                        Lager.glemKopi(k)
                        melding = "Kopieringen er stoppet. Fila ligger der den lå."
                        vis()
                    })
                } else {
                    addView(ui.text(k, "Kopien er en kryptert fil. Legg den et sted som ikke bare er på telefonen, for eksempel i en Syncthing-mappe. Uten passordet kan ingen åpne den, heller ikke du.", muted = true))
                    addView(ui.button(k, "Lag kopi", primary = true) { nyKopi() })
                }
            })
            addView(ui.box(k).apply {
                addView(ui.text(k, "Hent koder", WaddleTokens.TEXT_LG, bold = true))
                addView(ui.text(k, "Åpner en kopi herfra, eller en ukryptert eksport fra Proton Authenticator eller andre apper med otpauth-lenker. Kodene legges til dem du har. Slett en ukryptert eksport etterpå.", muted = true))
                addView(ui.button(k, "Åpne fil") {
                    startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), HENT)
                })
                addView(ui.text(k, "Fra Google Authenticator: velg Overfør kontoer der, og skann QR-koden.", muted = true))
            })
        })
        Deler.tastatur(this)
    }

    private fun passordfelt(hint: String) = Deler.felt(this, hint).apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }

    private fun sporPassord(tittel: String, knapp: String, felt: List<EditText>, svar: () -> Unit) {
        if (isDestroyed || isFinishing) return
        AlertDialog.Builder(this)
            .setTitle(tittel)
            .setView(WaddleUi.column(this).apply {
                val pad = WaddleUi.dp(this@KopiActivity, WaddleTokens.SPACE_4)
                setPadding(pad, pad, pad, 0)
                felt.forEach { addView(it) }
            })
            .setPositiveButton(knapp) { _, _ -> svar() }
            .setNegativeButton("Avbryt", null)
            .create()
            .apply {
                window?.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
                show()
            }
    }

    private fun nyKopi() {
        val en = passordfelt("Passord, minst 12 tegn")
        val to = passordfelt("Gjenta passordet")
        sporPassord("Velg passord til kopien", "Velg fil", listOf(en, to)) {
            val p = en.text.toString()
            melding = when {
                p.length < 12 -> "Passordet må ha minst 12 tegn."
                p != to.text.toString() -> "Passordene er ikke like."
                else -> ""
            }
            vis()
            if (melding.isEmpty()) {
                passord = p
                startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, "koder-kopi.json"), LAG)
            }
        }
    }

    private fun kopier() {
        jobb("Skriver kopien …")
        Lager.kopier(this) { ok -> ferdig(if (ok) "Kopien er skrevet og sjekket." else "Fikk ikke skrevet kopien. Velg fila på nytt.") }
    }

    private fun jobb(tekst: String) {
        opptatt = true
        melding = tekst
        vis()
    }

    private fun ferdig(tekst: String) {
        opptatt = false
        melding = tekst
        if (!isDestroyed) vis()
    }

    override fun onActivityResult(kode: Int, resultat: Int, data: Intent?) {
        super.onActivityResult(kode, resultat, data)
        val uri = data?.data
        if (kode == LAG) {
            val p = passord
            passord = ""
            if (resultat == RESULT_OK && uri != null) {
                if (p.isNotEmpty()) lagKopi(uri, p) else melding = "Telefonen lukket appen underveis. Lag kopien på nytt."
            }
        }
        if (kode == HENT && resultat == RESULT_OK && uri != null) hent(uri)
    }

    private fun lagKopi(uri: Uri, p: String) {
        jobb("Skriver kopien …")
        Lager.arbeid {
            val ok = runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                Lager.settKopi(this, uri, Kopi.nyNokkel(p))
            }.isSuccess
            runOnUiThread { if (ok) kopier() else ferdig("Appen får ikke skrive til den fila igjen senere. Velg et annet sted.") }
        }
    }

    private fun hent(uri: Uri) {
        jobb("Leser fila …")
        Lager.arbeid {
            val tekst = runCatching {
                contentResolver.openInputStream(uri)!!.use { inn ->
                    val ut = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8_192)
                    while (true) {
                        val n = inn.read(buf)
                        if (n < 0) break
                        ut.write(buf, 0, n)
                        check(ut.size() < 5_000_000)
                    }
                    ut.toByteArray().toString(Charsets.UTF_8)
                }
            }.getOrNull()
            val kryptert = tekst != null && Kopi.er(tekst)
            val inn = if (tekst == null || kryptert) null else runCatching { Lenke.fil(tekst) }.getOrNull()
            runOnUiThread {
                when {
                    kryptert -> {
                        ferdig("")
                        val felt = passordfelt("Passord")
                        sporPassord("Passordet til kopien", "Hent", listOf(felt)) { apne(tekst!!, felt.text.toString()) }
                    }
                    inn == null || inn.koder.isEmpty() -> ferdig("Fant ingen koder i fila. Er den kryptert av en annen app, må du eksportere uten passord.")
                    else -> leggTil(inn)
                }
            }
        }
    }

    private fun apne(tekst: String, p: String) {
        jobb("Åpner kopien …")
        Lager.arbeid {
            val koder = Kopi.apne(tekst, p)
            runOnUiThread { if (koder == null) ferdig("Feil passord, eller fila er skadet.") else leggTil(Import(koder, 0)) }
        }
    }

    private fun leggTil(inn: Import) {
        val lest = runCatching { Lager.koder(this) }
        val gamle = lest.getOrDefault(emptyList())
        val alle = Kode.slaSammen(gamle, inn.koder)
        val nye = alle.size - gamle.size
        if (runCatching { if (nye > 0 || lest.isFailure) Lager.lagre(this, alle) }.isFailure) {
            ferdig("Fikk ikke lagret. Ingenting er endret.")
            return
        }
        val hoppet = if (inn.hoppetOver > 0) " ${inn.hoppetOver} kan ikke brukes her og ble ikke med." else ""
        ferdig((if (nye == 0) "Alle kodene lå her fra før." else if (nye == 1) "La til 1 kode." else "La til $nye koder.") + hoppet)
        if (nye > 0 && Lager.harKopi(this)) Lager.kopier(this) { if (!isDestroyed) vis() }
    }

    private companion object {
        const val LAG = 1
        const val HENT = 2
    }
}
