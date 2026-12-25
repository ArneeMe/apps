package me.arnee.chat

import android.os.Bundle
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class InnstillingerActivity : Side() {
    private var modeller: List<String>? = null
    private var status = ""
    private var adresse = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        adresse = Lager.adresse(this)
        if (adresse.isNotEmpty()) hent() else vis()
    }

    private fun hent() {
        status = "Kobler til …"
        vis()
        Thread {
            val r = runCatching { Ollama.modeller(adresse) }
            runOnUiThread {
                r.onSuccess {
                    modeller = it
                    status = if (it.isEmpty()) "Koblet til, men PC-en har ingen modeller. Last ned en med ollama pull." else "Koblet til. Velg modell."
                    if (Lager.modell(this).isEmpty() && it.size == 1) Lager.sett(this, "modell", it[0])
                }.onFailure {
                    modeller = null
                    status = Ollama.feil(it)
                }
                vis()
            }
        }.start()
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val felt = Deler.felt(k, "192.168.1.50:11434").apply { setText(adresse) }
        side(rulle(ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Innstillinger"))
            addView(ui.text(k, "PC-en", WaddleTokens.TEXT_LG, bold = true))
            addView(ui.text(k, "1. Installer Ollama på PC-en, og last ned en modell med «ollama pull» og navnet på modellen.\n2. Start Ollama med OLLAMA_HOST=0.0.0.0, så svarer den andre enheter i nettet.\n3. Skriv PC-ens adresse under. Porten er 11434 hvis du ikke skriver en annen.\n4. Trykk Test tilkobling, og velg modell.", muted = true))
            addView(felt)
            addView(ui.button(k, "Test tilkobling", primary = true) {
                adresse = felt.text.toString().trim()
                Lager.sett(k, "adresse", adresse)
                hent()
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            if (status.isNotEmpty()) addView(ui.text(k, status, muted = true))
            val valgt = Lager.modell(k)
            addView(ui.box(k).apply {
                addView(Deler.verdi(k, "Modell", valgt.ifEmpty { "Ingen valgt" }))
                modeller?.forEach { m ->
                    addView(ui.divider(k))
                    addView(Deler.klikkbar(ui.listRow(k, m, null, if (m == valgt) "check" else "robot-face")) {
                        Lager.sett(k, "modell", m)
                        vis()
                    })
                }
            })
            addView(ui.text(k, "Samtaler", WaddleTokens.TEXT_LG, bold = true))
            addView(ui.text(k, "Fast instruks for samtaler med notater", bold = true))
            val instruks = Deler.felt(k, "For eksempel: svar kort og bruk mye dialog", true).apply { setText(Lager.instruks(k)) }
            addView(instruks)
            addView(ui.button(k, "Lagre instruks") {
                Lager.sett(k, "instruks", instruks.text.toString().trim())
                status = "Instruksen er lagret."
                vis()
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(ui.box(k).apply {
                addView(Deler.verdi(k, "Tekststørrelse", Lager.tekstNavn(k).replaceFirstChar { it.uppercase() }) {
                    Lager.sett(k, "tekst", when (Lager.tekstNavn(k)) { "liten" -> "normal"; "normal" -> "stor"; else -> "liten" })
                    vis()
                })
            })
            addView(ui.text(k, "Hver samtale er en vanlig chat. Slår du på Notater i en samtale, fører appen notater og status mens du skriver, så modellen husker det som skjedde lenge siden, og den faste instruksen over brukes. Notater bruker også modellen nomic-embed-text, som du laster ned med «ollama pull nomic-embed-text». Notatene følger med i fila når du eksporterer.", muted = true))
            addView(ui.button(k, "Bytt kode") {
                getSharedPreferences("chat", MODE_PRIVATE).edit().remove("kode").apply()
                startActivity(android.content.Intent(k, LaasActivity::class.java))
            })
        }))
    }
}
