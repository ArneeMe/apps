package me.arnee.chat

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class SamtaleActivity : Side() {
    private lateinit var s: Samtale
    private lateinit var liste: LinearLayout
    private lateinit var rull: ScrollView
    private lateinit var felt: EditText
    private lateinit var send: Button
    private lateinit var status: TextView
    private lateinit var verktoy: LinearLayout
    private var skriver = false
    private var stopp = false
    private var noterer = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        s = Lager.les(this, intent.getStringExtra("id").orEmpty()) ?: return finish()
        val ui = WaddleUi
        val k = this
        liste = ui.column(k, WaddleTokens.SPACE_4)
        rull = ScrollView(k).apply { addView(liste) }
        rull.addOnLayoutChangeListener { _, _, _, _, bunn, _, _, _, gammel -> if (bunn < gammel) nederst() }
        felt = Deler.felt(k, "Skriv hva du gjør eller sier", true).apply {
            maxLines = 5
            contentDescription = "Melding"
        }
        send = ui.button(k, "Send", primary = true) { if (skriver) stopp = true else send() }
        status = ui.text(k, "", WaddleTokens.TEXT_SM, muted = true)
        verktoy = ui.row(k)
        side(ui.column(k, WaddleTokens.SPACE_3).apply {
            addView(Deler.tittel(k, s.tittel, "pencil", "Oppsett") { startActivity(Intent(k, OppsettActivity::class.java).putExtra("id", s.id)) })
            addView(verktoy)
            addView(rull, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(status)
            addView(ui.row(k).apply {
                addView(felt, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(send)
            })
        })
    }

    override fun onResume() {
        super.onResume()
        if (!skriver && !noterer) Lager.les(this, s.id)?.let { s = it }
        ((rull.parent as LinearLayout).getChildAt(0) as LinearLayout).let { rad ->
            (rad.getChildAt(1) as? TextView)?.text = s.tittel
        }
        verktoy()
        vis()
    }

    private fun verktoy() {
        val ui = WaddleUi
        val k = this
        val fyll = { LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        verktoy.removeAllViews()
        if (Lager.notater(k)) verktoy.addView(ui.button(k, "Notater") { startActivity(Intent(k, NotaterActivity::class.java).putExtra("id", s.id)) }, fyll())
        verktoy.addView(ui.button(k, "Angre") {
            if (skriver) return@button
            synchronized(s) { if (s.angre()) Lager.lagre(k, s) }
            vis()
        }, fyll())
        verktoy.addView(ui.button(k, "Prøv igjen") {
            if (skriver) return@button
            val handling = synchronized(s) { s.utenSisteSvar() }
            if (handling == null) return@button
            Lager.lagre(k, s)
            vis()
            skriv()
        }, fyll())
        verktoy.addView(ui.button(k, "Eksporter") {
            val navn = s.tittel.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifEmpty { "samtale" }
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, "$navn.json"), 2)
        }, fyll())
    }

    private fun boble(tekst: String, din: Boolean): TextView {
        val ui = WaddleUi
        val p = ui.palette(this)
        return ui.text(this, tekst, bold = din).apply {
            setTextIsSelectable(true)
            if (din) setTextColor(p.accent)
        }
    }

    private fun vis() {
        liste.removeAllViews()
        val deler = s.deler().filter { !it.skjult }
        if (deler.isEmpty()) liste.addView(WaddleUi.text(this, "Skriv det første du gjør eller sier, så begynner modellen.", muted = true))
        deler.forEach { liste.addView(boble(if (it.din) "› " + it.tekst else it.tekst, it.din)) }
        if (!skriver && !noterer) status.text = when {
            Lager.adresse(this).isEmpty() || Lager.modell(this).isEmpty() -> "Koble til PC-en under Innstillinger først."
            else -> ""
        }
        nederst()
    }

    private fun nederst() = rull.post { rull.fullScroll(ScrollView.FOCUS_DOWN) }

    private fun send() {
        val tekst = felt.text.toString().trim()
        if (tekst.isEmpty()) return
        felt.setText("")
        synchronized(s) {
            s.leggTil(tekst)
            Lager.lagre(this, s)
        }
        vis()
        skriv()
    }

    private fun skriv() {
        val adresse = Lager.adresse(this)
        val modell = Lager.modell(this)
        if (adresse.isEmpty() || modell.isEmpty()) {
            status.text = "Koble til PC-en under Innstillinger først."
            return
        }
        val notater = Lager.notater(this)
        val meldinger = synchronized(s) { Motor.meldinger(s, notater) }
        skriver = true
        stopp = false
        send.text = "Stopp"
        status.text = "Skriver …"
        val levende = boble("", false)
        liste.addView(levende)
        nederst()
        Thread {
            val r = runCatching {
                Ollama.skriv(adresse, modell, meldinger, { stopp }) { bit ->
                    runOnUiThread {
                        levende.append(bit)
                        nederst()
                    }
                }
            }
            r.onSuccess { svar ->
                synchronized(s) {
                    s.svar(svar)
                    Lager.lagre(this, s)
                }
            }
            runOnUiThread {
                skriver = false
                send.text = "Send"
                if (isDestroyed) return@runOnUiThread
                vis()
                r.onSuccess { noter() }
                r.onFailure { status.text = "Fikk ikke svar fra PC-en: ${it.message ?: it.javaClass.simpleName}. Trykk Prøv igjen." }
            }
        }.start()
    }

    private fun noter() {
        if (noterer || !Lager.notater(this)) return
        val notert = Lager.notert(this, s)
        if (!Motor.trengerNotater(s, notert)) return
        val turer = s.turer
        val meldinger = synchronized(s) { Motor.notatMeldinger(s, notert) }
        noterer = true
        status.text = "Oppdaterer notater …"
        val adresse = Lager.adresse(this)
        val modell = Lager.modell(this)
        Thread {
            val r = runCatching { Ollama.skriv(adresse, modell, meldinger) {} }
            val ok = r.getOrNull()?.let { svar -> synchronized(s) { Motor.lesNotater(s, svar).also { if (it) Lager.lagre(this, s) } } } == true
            if (ok) Lager.settNotert(this, s, turer)
            runOnUiThread {
                noterer = false
                if (!skriver) status.text = if (ok) "" else "Fikk ikke oppdatert notatene. Prøver igjen etter neste svar."
            }
        }.start()
    }

    @Deprecated("Activity API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (requestCode != 2 || resultCode != RESULT_OK) return
        val tekst = synchronized(s) { s.eksport(Lager.notater(this)) }
        val r = runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(tekst.toByteArray()) } }
        Toast.makeText(this, if (r.isSuccess) "Eksportert." else "Kunne ikke lagre fila.", Toast.LENGTH_LONG).show()
    }
}
