package me.arnee.kontakter

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.Intents.Insert
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.felles.Deler

class RedigerActivity : Grunn() {
    private var gammel: Person? = null
    private var p = Person()
    private var forst = Person()
    private var rader = HashMap<Sort, ArrayList<Rad>>()
    private var bursdag = ""
    private var bilde: ByteArray? = null
    private var nyttBilde: ByteArray? = null
    private var fjernBilde = false
    private var startet = false
    private var lagrer = false
    private var fokus: Pair<Sort, Int>? = null

    override fun erStartet() = startet

    override fun start() {
        startet = true
        val u = intent.data?.takeIf { intent.action == Intent.ACTION_EDIT }
        if (u == null) {
            sett(Person())
            return
        }
        ui.screen(this, View(this))
        bak({ lager.en(u)?.let { it to lager.bilde(it.id, true) } }) { r ->
            val (n, b) = r.getOrNull() ?: return@bak run {
                si("Kontakten finnes ikke lenger.")
                finish()
            }
            gammel = n
            bilde = b
            sett(n)
        }
    }

    private fun sett(n: Person) {
        p = n
        bursdag = if (n.bursdag.isBlank()) "" else Bursdag.vis(n.bursdag)
        for (s in Sort.entries) rader[s] = ArrayList(n.rader(s))
        forst = samlet()
        fraAndre()
        if (gammel == null) for (s in listOf(Sort.TELEFON, Sort.EPOST)) if (rader.getValue(s).isEmpty()) rader.getValue(s) += Rad("", s.nytt)
        vis()
    }

    private fun fraAndre() {
        val e = intent.extras ?: return
        fun t(n: String) = e.getCharSequence(n)?.toString()?.trim().orEmpty()
        val navn = t(Insert.NAME)
        if (navn.isNotEmpty() && listOf(p.fornavn, p.etternavn).all { it.isBlank() }) p = p.copy(fornavn = if (' ' in navn) navn.substringBeforeLast(' ') else navn, etternavn = navn.substringAfterLast(' ', ""))
        if (p.firma.isBlank()) p = p.copy(firma = t(Insert.COMPANY), stilling = p.stilling.ifBlank { t(Insert.JOB_TITLE) })
        if (p.notat.isBlank()) p = p.copy(notat = t(Insert.NOTES))
        for (n in listOf(Insert.PHONE, Insert.SECONDARY_PHONE, Insert.TERTIARY_PHONE)) t(n).takeIf { v -> v.isNotEmpty() && rader.getValue(Sort.TELEFON).none { Nummer.kjerne(it.verdi) == Nummer.kjerne(v) } }?.let { rader.getValue(Sort.TELEFON) += Rad(it, 2) }
        for (n in listOf(Insert.EMAIL, Insert.SECONDARY_EMAIL, Insert.TERTIARY_EMAIL)) t(n).takeIf { v -> v.isNotEmpty() && rader.getValue(Sort.EPOST).none { it.verdi.equals(v, true) } }?.let { rader.getValue(Sort.EPOST) += Rad(it, 1) }
        t(Insert.POSTAL).takeIf { v -> v.isNotEmpty() && rader.getValue(Sort.ADRESSE).none { it.verdi == v } }?.let { rader.getValue(Sort.ADRESSE) += Rad(it, 1) }
    }

    private fun samlet() = p.copy(rader = rader.mapValues { (_, l) -> l.filter { it.verdi.isNotBlank() } }, bursdag = if (bursdag.isBlank()) "" else Bursdag.iso(bursdag) ?: bursdag)

    private fun felt(hint: String, verdi: String, type: Int, flere: Boolean = false, endret: (String) -> Unit): EditText = Deler.felt(this, hint, flere).apply {
        inputType = type
        if (flere) isSingleLine = false
        contentDescription = hint
        setText(verdi)
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable) = endret(s.toString())
        })
    }

    private fun vis() {
        val k = this
        val navn = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PERSON_NAME or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        val fritekst = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        var medFokus: View? = null
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_4).apply {
            addView(ui.row(k, WaddleTokens.SPACE_2).apply {
                addView(knapp("close", "Avbryt") { avbryt() })
                addView(ui.text(k, if (gammel == null) "Ny kontakt" else "Rediger", WaddleTokens.TEXT_LG, bold = true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(ui.button(k, "Lagre", primary = true) { lagre() })
            })
            addView(ui.row(k, WaddleTokens.SPACE_3).apply {
                val b = nyttBilde ?: bilde.takeIf { !fjernBilde }
                addView(plate(80, samlet().let { if (it.tom) "" else it.navn }, b).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO })
                addView(ui.column(k, WaddleTokens.SPACE_2).apply {
                    addView(ui.button(k, if (b == null) "Velg bilde" else "Bytt bilde") {
                        runCatching { startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), 1) }.onFailure { si("Fant ingen app for bilder.") }
                    })
                    if (b != null) addView(ui.button(k, "Fjern bilde") {
                        nyttBilde = null
                        fjernBilde = bilde != null
                        vis()
                    })
                }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            })
            addView(ui.box(k).apply {
                addView(felt("Fornavn", listOf(p.fornavn, p.mellomnavn).filter { it.isNotBlank() }.joinToString(" "), navn) { p = p.copy(fornavn = it, mellomnavn = "") })
                addView(felt("Etternavn", p.etternavn, navn) { p = p.copy(etternavn = it) })
                addView(felt("Firma", p.firma, navn) { p = p.copy(firma = it) })
                if (p.firma.isNotBlank() || p.stilling.isNotBlank()) addView(felt("Stilling", p.stilling, fritekst) { p = p.copy(stilling = it) })
                if (p.kallenavn.isNotBlank()) addView(felt("Kallenavn", p.kallenavn, navn) { p = p.copy(kallenavn = it) })
            })
            for ((s, hint, type) in listOf(
                Triple(Sort.TELEFON, "Telefon", InputType.TYPE_CLASS_PHONE),
                Triple(Sort.EPOST, "E-post", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS),
                Triple(Sort.ADRESSE, "Gate, postnummer og sted", fritekst or InputType.TYPE_TEXT_FLAG_MULTI_LINE),
                Triple(Sort.NETTSIDE, "Nettside", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI),
            )) addView(ui.box(k).apply {
                val l = rader.getValue(s)
                l.forEachIndexed { i, r ->
                    if (r.laast) {
                        addView(ui.text(k, r.verdi))
                        addView(ui.text(k, "Kommer fra en annen app og kan ikke endres her.", WaddleTokens.TEXT_SM, muted = true))
                        return@forEachIndexed
                    }
                    addView(ui.row(k, WaddleTokens.SPACE_2).apply {
                        val f = felt(hint, r.verdi, type, s == Sort.ADRESSE) { l[i] = l[i].copy(verdi = it) }
                        if (fokus == s to i) medFokus = f
                        addView(f, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                        addView(ui.text(k, s.navn(r.type, r.etikett), WaddleTokens.TEXT_SM).apply {
                            gravity = Gravity.CENTER
                            minHeight = dp(WaddleTokens.SPACE_12)
                            minWidth = dp(64)
                            maxWidth = dp(96)
                            contentDescription = "Type: $text. Trykk for å bytte."
                            Deler.klikkbar(this) { velgType(s, i) }
                        })
                        addView(knapp("close", "Fjern $hint", ui.palette(k).muted) {
                            l.removeAt(i)
                            vis()
                        })
                    })
                }
                addView(Deler.klikkbar(ui.listRow(k, when (s) { Sort.TELEFON -> "Legg til nummer"; Sort.EPOST -> "Legg til e-post"; Sort.ADRESSE -> "Legg til adresse"; Sort.NETTSIDE -> "Legg til nettside" }, iconName = "plus")) {
                    l += Rad("", s.nytt)
                    fokus = s to l.size - 1
                    vis()
                })
            })
            addView(ui.box(k).apply {
                addView(felt("Bursdag, som 17.5.1990 eller 17.5.", bursdag, InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_DATE) { bursdag = it })
                addView(felt("Notat", p.notat, fritekst or InputType.TYPE_TEXT_FLAG_MULTI_LINE, true) { p = p.copy(notat = it) })
            })
            addView(ui.button(k, "Lagre", primary = true) { lagre() })
            if (gammel == null) addView(ui.text(k, "Lagres i: ${lager.konto.vis()}", WaddleTokens.TEXT_SM, muted = true))
        })
        medFokus?.let { f ->
            f.post {
                f.requestFocus()
                getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(f, 0)
            }
        }
        fokus = null
    }

    private fun velgType(s: Sort, i: Int) {
        val l = rader.getValue(s)
        val valg = s.typer
        AlertDialog.Builder(this).setItems((valg.map { it.second } + "Eget navn").toTypedArray()) { _, n ->
            if (n < valg.size) {
                l[i] = l[i].copy(type = valg[n].first, etikett = null)
                return@setItems vis()
            }
            val f = Deler.felt(this, "Navn")
            f.setText(l[i].etikett.orEmpty())
            AlertDialog.Builder(this).setTitle("Eget navn").setView(f).setPositiveButton("Bruk") { _, _ ->
                val t = f.text.toString().trim()
                if (t.isNotEmpty()) l[i] = l[i].copy(type = 0, etikett = t)
                vis()
            }.setNegativeButton("Avbryt", null).show()
        }.show()
    }

    override fun onActivityResult(kode: Int, svar: Int, data: Intent?) {
        super.onActivityResult(kode, svar, data)
        val u = data?.data?.takeIf { svar == RESULT_OK } ?: return
        bak({ Lager.kvadrat(this, u) }) { r ->
            r.onSuccess {
                nyttBilde = it
                vis()
            }.onFailure { si("Fikk ikke lest bildet.") }
        }
    }

    private fun lagre() {
        if (lagrer) return
        if (bursdag.isNotBlank() && Bursdag.iso(bursdag) == null && bursdag != gammel?.bursdag) return si("Skriv bursdagen som 17.5.1990 eller 17.5.")
        val ny = samlet()
        if (ny.tom) return si("Skriv et navn eller et nummer først.")
        val g = gammel
        val b = nyttBilde
        lagrer = true
        bak({ if (g == null) lager.ny(ny, b) else lager.endre(g, ny, b, fjernBilde) }) { r ->
            lagrer = false
            val u: Uri = r.getOrNull() ?: return@bak si("Fikk ikke lagret kontakten. Ingenting er endret.")
            setResult(RESULT_OK, Intent().setData(u))
            if (g == null && callingActivity == null) startActivity(Intent(this, KontaktActivity::class.java).setAction(Intent.ACTION_VIEW).setData(u))
            finish()
        }
    }

    private fun avbryt() {
        if (samlet() == forst && nyttBilde == null && !fjernBilde) return finish()
        AlertDialog.Builder(this).setTitle("Forkaste endringene?").setPositiveButton("Forkast") { _, _ -> finish() }.setNegativeButton("Fortsett å redigere", null).show()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (startet) avbryt() else finish()
    }
}
