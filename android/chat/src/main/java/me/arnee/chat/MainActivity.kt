package me.arnee.chat

import android.app.AlertDialog
import android.content.Intent
import android.widget.LinearLayout
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Side() {
    private var samtaler: List<Samtale>? = null

    override fun onResume() {
        super.onResume()
        vis()
        Thread {
            val l = Lager.liste(this)
            runOnUiThread {
                samtaler = l
                vis()
            }
        }.start()
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val fyll = { LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        side(rulle(ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Chat", "settings-cog", "Innstillinger") { startActivity(Intent(k, InnstillingerActivity::class.java)) })
            if (Lager.adresse(k).isEmpty() || Lager.modell(k).isEmpty()) addView(ui.box(k).apply {
                addView(ui.text(k, "Koble appen til Ollama på PC-en din først.", muted = true))
                addView(ui.button(k, "Koble til PC", primary = true) { startActivity(Intent(k, InnstillingerActivity::class.java)) })
            })
            addView(ui.row(k, WaddleTokens.SPACE_3).apply {
                addView(ui.button(k, "Ny samtale", primary = true) { ny() }, fyll())
                addView(ui.button(k, "Importer") {
                    startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 1)
                }, fyll())
            })
            val liste = samtaler
            when {
                liste == null -> addView(ui.text(k, "Henter", muted = true))
                liste.isEmpty() -> addView(ui.text(k, "Ingen samtaler ennå.", muted = true))
                else -> addView(ui.box(k).apply {
                    val format = SimpleDateFormat("d. MMM HH:mm", Locale.forLanguageTag("nb"))
                    liste.forEachIndexed { i, s ->
                        if (i > 0) addView(ui.divider(k))
                        val sist = s.deler().lastOrNull { !it.skjult }?.tekst?.replace('\n', ' ')?.take(80) ?: "Tom"
                        val tid = java.io.File(java.io.File(filesDir, "samtaler"), "${s.id}.json").lastModified()
                        addView(Deler.klikkbar(ui.listRow(k, s.tittel, "${format.format(Date(tid))} · $sist", "message-text")) {
                            startActivity(Intent(k, SamtaleActivity::class.java).putExtra("id", s.id))
                        }.apply {
                            setOnLongClickListener {
                                AlertDialog.Builder(k)
                                    .setMessage("Slette «${s.tittel}»?")
                                    .setPositiveButton("Slett") { _, _ ->
                                        Lager.slett(k, s)
                                        samtaler = samtaler?.filter { it.id != s.id }
                                        vis()
                                    }
                                    .setNegativeButton("Avbryt", null)
                                    .show()
                                true
                            }
                        })
                    }
                })
            }
            addView(ui.text(k, "Hold inne på en samtale for å slette den. Alt ligger bare på telefonen, og teksten går bare til PC-en din.", WaddleTokens.TEXT_SM, muted = true))
        }))
    }

    private fun ny() {
        val s = Samtale.ny(Lager.nyId(), "Ny samtale", Lager.format(this))
        Lager.lagre(this, s)
        startActivity(Intent(this, OppsettActivity::class.java).putExtra("id", s.id).putExtra("ny", true))
    }

    @Deprecated("Activity API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (requestCode != 1 || resultCode != RESULT_OK) return
        Thread {
            val r = runCatching { Lager.importer(this, contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }) }
            runOnUiThread {
                r.onSuccess { startActivity(Intent(this, SamtaleActivity::class.java).putExtra("id", it.id)) }
                    .onFailure { Toast.makeText(this, it.message ?: "Kunne ikke lese fila.", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }
}
