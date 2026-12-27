package me.arnee.pdf

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Activity() {
    override fun onResume() {
        super.onResume()
        vis()
    }

    private fun apne(uri: Uri) = startActivity(Intent(this, LesActivity::class.java).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val alle = Nylige.alle(k)
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "PDF"))
            addView(ui.button(k, "Åpne fil", primary = true) {
                runCatching {
                    @Suppress("DEPRECATION")
                    startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf"), 1)
                }.onFailure { Toast.makeText(k, "Fant ingen filvelger.", Toast.LENGTH_SHORT).show() }
            })
            if (alle.isEmpty()) addView(ui.text(k, "Filene du åpner herfra, dukker opp i en liste her. Appen husker hvor du var.", muted = true))
            else addView(ui.box(k).apply {
                alle.forEach { n ->
                    addView(Deler.klikkbar(ui.listRow(k, n.navn, "Side ${n.side + 1} av ${n.antall}", iconName = "file-text")) { apne(Uri.parse(n.uri)) }.apply {
                        setOnLongClickListener {
                            AlertDialog.Builder(k).setMessage("Fjern ${n.navn} fra lista? Fila slettes ikke.").setPositiveButton("Fjern") { _, _ ->
                                Nylige.glem(k, n)
                                vis()
                            }.setNegativeButton("Avbryt", null).show()
                            true
                        }
                    })
                }
            })
        })
    }

    override fun onActivityResult(kode: Int, resultat: Int, data: Intent?) {
        super.onActivityResult(kode, resultat, data)
        val uri = data?.data ?: return
        if (resultat != RESULT_OK) return
        Nylige.kanHuskes(this, uri)
        apne(uri)
    }
}
