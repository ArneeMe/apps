package me.arnee.pass

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Activity() {
    private var pass: List<Lagret>? = null

    override fun onResume() {
        super.onResume()
        vis()
        Thread {
            val liste = Lommebok.alle(this)
            runOnUiThread {
                pass = liste
                vis()
            }
        }.start()
    }

    private fun hjelp() {
        AlertDialog.Builder(this)
            .setTitle("Slik virker det")
            .setMessage(
                "Pass leser brikken i passet ditt og lagrer det kryptert på denne telefonen. Når en nettside spør om noe, for eksempel om du er over 16, lager telefonen et bevis for akkurat det. Siden får bare det den ber om, og du ser hva det er før du trykker Del.\n\n" +
                    "Les inn passet:\n" +
                    "1. Slå på NFC i innstillingene på telefonen.\n" +
                    "2. Trykk Les pass og skriv inn passnummer, fødselsdato og utløpsdato fra siden med bildet.\n" +
                    "3. Trykk Start og legg telefonen oppå passet. Brikken sitter i permen eller i siden med bildet. Flytt telefonen sakte til den finner den, og hold helt stille til den er ferdig.\n\n" +
                    "Når en nettside spør, trykker du Åpne i Pass på siden, eller skanner QR-koden med Skann QR-kode. Se hva siden ber om, og trykk Del eller Avslå.\n\n" +
                    "Testpass er for å prøve uten ekte pass. De godtas bare når siden er i testmodus.",
            )
            .setPositiveButton("OK", null)
            .show()
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val pass = pass
        val innhold = ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Pass", "info-box", "Hjelp") { hjelp() })
            val lenke = getSystemService(android.content.ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(k)?.toString()?.trim()?.takeIf { it.contains("zkpassport") && it.contains("?") }
            addView(ui.button(k, "Skann QR-kode", primary = lenke == null && pass?.isNotEmpty() == true) { startActivity(Intent(k, SkannActivity::class.java)) }, android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.MATCH_PARENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT))
            if (lenke != null) {
                addView(ui.button(k, "Åpne forespørsel fra utklipp", primary = true) {
                    startActivity(Intent(k, ForesporselActivity::class.java).putExtra("lenke", lenke))
                })
            }
            if (pass?.isEmpty() == true) {
                addView(ui.text(k, "Ingen pass ennå. Trykk Les pass for å lese inn ditt, eller lag et testpass for å prøve.", muted = true))
            } else if (pass != null) {
                addView(ui.box(k).apply {
                    pass.forEachIndexed { i, l ->
                        if (i > 0) addView(ui.divider(k))
                        val p = l.dokument.person
                        val merke = if (l.dokument.test) "Testpass" else p.nasjonalitet
                        addView(Deler.klikkbar(ui.listRow(k, p.navn, "$merke · utløper ${Dato.vis(p.utloper, false)}", iconName = "membercard")) {
                            startActivity(Intent(k, DetaljActivity::class.java).putExtra("id", l.id))
                        })
                    }
                })
            }
            addView(ui.row(k).apply {
                addView(ui.button(k, "Les pass", primary = lenke == null && pass?.isEmpty() == true) { startActivity(Intent(k, LesActivity::class.java)) })
                addView(ui.button(k, "Lag testpass") { startActivity(Intent(k, TestpassActivity::class.java)) })
            })
        }
        ui.screen(this, innhold)
    }
}
