package me.arnee.notater

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.ViewGroup
import android.widget.LinearLayout
import java.text.DateFormat
import java.util.Date
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val delt = intent?.takeIf { it.action == Intent.ACTION_SEND }?.getStringExtra(Intent.EXTRA_TEXT)
        if (delt != null && savedInstanceState == null) apne(Lager.nyttNotat(this, delt).name)
    }

    private var synkStatus: String? = null
    private var visSynk = false
    private var visSlettede = false
    private var angreOppgaver: List<Oppgave>? = null
    private var liste: LinearLayout? = null
    private val sok by lazy {
        Deler.felt(this, "Søk i notatene").apply {
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) = fyllNotater()
            })
        }
    }

    override fun onResume() {
        super.onResume()
        vis()
        if (Synk.mappe(this) != null) Thread {
            val feil = Synk.kjor(this)
            runOnUiThread {
                synkStatus = feil
                vis()
            }
        }.start()
    }

    @Deprecated("Activity API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == 7 && resultCode == RESULT_OK) Synk.settMappe(this, data?.data)
    }

    override fun onPause() {
        super.onPause()
        Lager.sistSlettet = null
    }

    private fun oppgavemeny(i: Int, o: Oppgave) {
        AlertDialog.Builder(this).setTitle(o.tekst).setItems(arrayOf("Rediger", "Kopier", "Slett")) { _, n ->
            when (n) {
                0 -> {
                    val felt = Deler.felt(this, "Oppgave").apply { setText(o.tekst) }
                    AlertDialog.Builder(this).setView(felt).setPositiveButton("Lagre") { _, _ ->
                        val t = felt.text.toString().trim()
                        if (t.isNotEmpty()) Lager.endre(this, i, t)
                        vis()
                    }.setNegativeButton("Avbryt", null).show()
                }
                1 -> getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Oppgave", o.tekst))
                2 -> {
                    val for0 = Lager.oppgaver(this)
                    angreOppgaver = for0
                    Lager.lagre(this, for0.filterIndexed { j, _ -> j != i })
                    vis()
                }
            }
        }.show()
    }

    private fun fyllNotater() {
        val boks = liste ?: return
        val ui = WaddleUi
        val k = this
        boks.removeAllViews()
        val format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, java.util.Locale("nb", "NO"))
        val q = sok.text.toString()
        val alle = if (visSlettede) Lager.slettede(k) else Lager.notater(k)
        val viste = if (q.isBlank()) alle.map { it to "" } else alle.mapNotNull { f -> Lager.treff(f.readText(), q)?.let { f to it } }
        if (viste.isEmpty()) boks.addView(ui.text(k, if (q.isNotBlank()) "Ingen treff." else if (visSlettede) "Ingen slettede notater." else "Ingen notater ennå.", muted = true))
        viste.forEachIndexed { i, (fil, linje) ->
            if (i > 0) boks.addView(ui.divider(k))
            val tid = format.format(Date(fil.lastModified()))
            boks.addView(Deler.klikkbar(ui.listRow(k, Lager.tittel(fil), if (visSlettede) "Slettet $tid. Trykk for å hente tilbake." else if (linje.isEmpty()) tid else "$linje\n$tid")) {
                if (visSlettede) {
                    Lager.hentTilbake(k, fil.name)
                    vis()
                } else apne(fil.name)
            })
        }
    }

    private fun apne(navn: String) {
        startActivity(Intent(this, NotatActivity::class.java).putExtra("navn", navn))
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val innhold = ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Notater", if (visSynk) "check" else "settings-cog", if (visSynk) "Ferdig" else "Synk") {
                visSynk = !visSynk
                vis()
            })
            if (visSynk) {
                addView(ui.box(k).apply {
                    addView(ui.text(k, "Synk", WaddleTokens.TEXT_LG, bold = true))
                    val mappe = Synk.mappe(k)
                    addView(ui.text(k, synkStatus ?: if (mappe == null) "Velg en mappe, for eksempel en Syncthing-mappe, så kopieres notatene dit som tekstfiler og holdes like begge veier. Nyeste endring vinner." else "Synker med ${Synk.navn(k, mappe)}.", muted = true))
                    addView(ui.row(k).apply {
                        addView(ui.button(k, if (mappe == null) "Velg mappe" else "Bytt mappe") {
                            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), 7)
                        })
                        if (mappe != null) addView(ui.button(k, "Slutt å synke") {
                            Synk.settMappe(k, null)
                            vis()
                        })
                    })
                })
            }
            Lager.sistSlettet?.let { navn ->
                addView(ui.row(k, WaddleTokens.SPACE_3).apply {
                    addView(ui.text(k, "Notatet er slettet.", muted = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    addView(ui.button(k, "Angre") {
                        Lager.hentTilbake(k, navn)
                        vis()
                    })
                })
            }
            addView(ui.box(k).apply {
                addView(ui.text(k, "Oppgaver", WaddleTokens.TEXT_LG, bold = true))
                val oppgaver = Lager.oppgaver(k)
                oppgaver.forEachIndexed { i, o ->
                    addView(Deler.klikkbar(ui.row(k, WaddleTokens.SPACE_3).apply {
                        val pad = WaddleUi.dp(k, WaddleTokens.SPACE_3)
                        setPadding(0, pad, 0, pad)
                        addView(ui.text(k, o.tekst, muted = o.ferdig).apply {
                            if (o.ferdig) paintFlags = paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                        if (o.ferdig) addView(ui.icon(k, "check", color = ui.palette(k).muted))
                    }) {
                        Lager.veksle(k, i)
                        angreOppgaver = null
                        vis()
                    }.apply {
                        setOnLongClickListener {
                            oppgavemeny(i, o)
                            true
                        }
                    })
                }
                val leggTil = { felt: android.widget.EditText ->
                    val tekst = felt.text.toString().trim()
                    if (tekst.isNotEmpty()) {
                        Lager.leggTil(k, tekst)
                        angreOppgaver = null
                        vis()
                    }
                }
                addView(ui.row(k).apply {
                    val felt = Deler.felt(k, "Ny oppgave").apply {
                        imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                        setOnEditorActionListener { v, _, _ -> leggTil(v as android.widget.EditText); true }
                    }
                    addView(felt, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    addView(ui.button(k, "Legg til") { leggTil(felt) })
                })
                val angre = angreOppgaver
                if (angre != null) addView(ui.button(k, "Angre") {
                    Lager.lagre(k, angre)
                    angreOppgaver = null
                    vis()
                }) else if (oppgaver.any { it.ferdig }) {
                    addView(ui.button(k, "Fjern ferdige") {
                        angreOppgaver = oppgaver
                        Lager.fjernFerdige(k)
                        vis()
                    })
                }
            })
            addView(ui.box(k).apply {
                addView(ui.row(k).apply {
                    addView(ui.text(k, if (visSlettede) "Slettede" else "Notater", WaddleTokens.TEXT_LG, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    addView(ui.button(k, "Nytt notat") { apne(Lager.nyttNotat(k).name) })
                })
                (sok.parent as? ViewGroup)?.removeView(sok)
                addView(sok)
                liste = ui.column(k).also { addView(it) }
                fyllNotater()
            })
            val slettede = Lager.slettede(k).size
            if (visSlettede || slettede > 0) addView(ui.button(k, if (visSlettede) "Tilbake til notatene" else "Slettede notater ($slettede)") {
                visSlettede = !visSlettede
                vis()
            })
        }
        ui.screen(this, innhold)
        Deler.tastatur(this)
    }
}
