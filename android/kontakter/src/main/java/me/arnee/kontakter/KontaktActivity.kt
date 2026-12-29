package me.arnee.kontakter

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import java.io.File
import java.time.LocalDate
import me.arnee.design.WaddleTokens
import me.arnee.felles.Deler

class KontaktActivity : Grunn() {
    private var person: Person? = null
    private var bilde: ByteArray? = null
    private var raw: List<Lager.Raw> = emptyList()
    private var startet = false
    private var uri: Uri? = null

    override fun erStartet() = startet

    override fun start() {
        startet = true
        uri = intent.data
    }

    override fun onResume() {
        super.onResume()
        if (startet) hent()
    }

    private fun hent() {
        val u = uri ?: return finish()
        bak({ lager.en(u)?.let { Triple(it, lager.bilde(it.id, true), lager.raw(it.id)) } }) { r ->
            val (p, b, l) = r.getOrNull() ?: return@bak run {
                si("Kontakten finnes ikke lenger.")
                finish()
            }
            person = p
            bilde = b
            raw = l
            uri = lager.uri(p.id, p.nokkel)
            vis()
        }
    }

    private fun kopier(t: String): Boolean {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Kontakt", t))
        if (android.os.Build.VERSION.SDK_INT < 33) si("Kopiert")
        return true
    }

    private fun rad(tekst: String, detalj: String, ikon: String, ekstra: View? = null, trykk: (() -> Unit)? = null) = ui.listRow(this, tekst, detalj, ikon).apply {
        ekstra?.let { addView(it) }
        Deler.klikkbar(this) { if (trykk != null) trykk() else kopier(tekst) }
        setOnLongClickListener { kopier(tekst) }
    }

    private fun vis() {
        val p = person ?: return
        val k = this
        val pal = ui.palette(k)
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_4).apply {
            addView(ui.row(k, 0).apply {
                addView(knapp("arrow-left", "Tilbake") { finish() })
                addView(View(k), LinearLayout.LayoutParams(0, 1, 1f))
                addView(knapp("star", if (p.favoritt) "Fjern fra favoritter" else "Legg til i favoritter", if (p.favoritt) pal.accent else pal.muted) {
                    bak({ lager.favoritt(p, !p.favoritt) }) { hent() }
                })
                addView(knapp("share", "Del") { del(p) })
                addView(knapp("pencil", "Rediger") { startActivity(Intent(k, RedigerActivity::class.java).setAction(Intent.ACTION_EDIT).setData(uri)) })
            })
            addView(ui.column(k, WaddleTokens.SPACE_2).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                addView(plate(120, p.navn, bilde))
                addView(ui.text(k, p.navn, WaddleTokens.TEXT_XL, bold = true).apply { gravity = Gravity.CENTER })
                val under = listOf(p.kallenavn, listOf(p.stilling, p.avdeling, p.firma).filter { it.isNotBlank() }.joinToString(", ")).filter { it.isNotBlank() && it != p.navn }
                if (under.isNotEmpty()) addView(ui.text(k, under.joinToString("\n"), muted = true).apply { gravity = Gravity.CENTER })
            })
            val rader = ArrayList<View>()
            p.telefoner.forEach { r ->
                rader += rad(Nummer.pent(r.verdi), Sort.TELEFON.navn(r.type, r.etikett), "phone", knapp("message", "Send melding til ${r.verdi}") {
                    apne(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", r.verdi, null)), "Fant ingen app for meldinger.")
                }) { apne(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", r.verdi, null)), "Fant ingen telefonapp.") }
            }
            p.eposter.forEach { r -> rader += rad(r.verdi, Sort.EPOST.navn(r.type, r.etikett), "mail") { apne(Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", r.verdi, null)), "Fant ingen app for e-post.") } }
            p.rader(Sort.ADRESSE).forEach { r -> rader += rad(r.verdi, Sort.ADRESSE.navn(r.type, r.etikett), "map-pin") { apne(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(r.verdi.replace("\n", ", ")))), "Fant ingen kartapp.") } }
            p.rader(Sort.NETTSIDE).forEach { r -> rader += rad(r.verdi, "Nettside", "globe") { apne(Intent(Intent.ACTION_VIEW, Uri.parse(if ("://" in r.verdi) r.verdi else "https://${r.verdi}")), "Fant ingen nettleser.") } }
            if (p.bursdag.isNotBlank()) rader += rad(Bursdag.vis(p.bursdag), Bursdag.omtale(p.bursdag, LocalDate.now()).ifEmpty { "Bursdag" }, "calendar")
            if (p.notat.isNotBlank()) rader += rad(p.notat, "Notat", "notes")
            if (rader.isNotEmpty()) addView(ui.box(k).apply {
                rader.forEachIndexed { i, r ->
                    if (i > 0) addView(ui.divider(k))
                    addView(r)
                }
            }) else addView(ui.text(k, "Ingen numre eller adresser ennå.", muted = true))
            addView(ui.text(k, "Hold på en rad for å kopiere. Ligger i: " + raw.map { it.konto.vis() }.distinct().joinToString(", ") + ".", WaddleTokens.TEXT_SM, muted = true))
            val mine = raw.filter { !it.laast }
            if (mine.size > 1) addView(ui.button(k, "Skill de ${mine.size} fra hverandre") {
                sporsmal("Skille kontakten i ${mine.size}?", "Ingenting slettes. Du kan slå dem sammen igjen under Rydd duplikater.", "Skill") {
                    bak({ lager.koble(mine.map { it.id }, false) }) {
                        si("Delt i ${mine.size} kontakter.")
                        finish()
                    }
                }
            })
            if (p.arkivert) addView(ui.text(k, "Arkivert. Vises bare når du søker, og navnet vises fortsatt når de ringer.", WaddleTokens.TEXT_SM, muted = true))
            addView(ui.button(k, if (p.arkivert) "Hent tilbake fra arkivet" else "Arkiver") {
                bak({ lager.arkiver(listOf(p.id), !p.arkivert) }) { r ->
                    if (r.isFailure) si("Fikk ikke endret arkivet.") else hent()
                }
            })
            addView(ui.button(k, "Slett kontakten") {
                sporsmal("Slette ${p.navn}?", if (raw.any { it.konto.type != null }) "Den slettes også i kontoen den er synket med. Det kan ikke angres." else "Det kan ikke angres.", "Slett") {
                    bak({ lager.slett(p) }) { r ->
                        if (r.getOrDefault(0) > 0) finish() else si("Fikk ikke slettet kontakten.")
                    }
                }
            })
        })
    }

    private fun sporsmal(tittel: String, tekst: String, ja: String, gjor: () -> Unit) {
        AlertDialog.Builder(this).setTitle(tittel).setMessage(tekst).setPositiveButton(ja) { _, _ -> gjor() }.setNegativeButton("Avbryt", null).show()
    }

    private fun del(p: Person) {
        bak({
            DelFil.mappe(this).listFiles()?.forEach { it.delete() }
            File(DelFil.mappe(this), p.navn.filter { it.isLetterOrDigit() || it == ' ' }.trim().ifEmpty { "kontakt" }.take(60) + ".vcf").apply { writeText(Vcard.skriv(p.copy(bilde = bilde, notat = "", grupper = emptyList(), annet = emptyList(), favoritt = false))) }
        }) { r -> r.onSuccess { DelFil.del(this, it) }.onFailure { si("Fikk ikke delt kontakten.") } }
    }
}
