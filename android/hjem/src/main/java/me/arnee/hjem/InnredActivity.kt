package me.arnee.hjem

import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.provider.Settings
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class InnredActivity : Activity() {
    private val lager by lazy { Lager(this) }
    private var steder: List<Sted> = emptyList()
    private var sokt = ""
    private var melding = ""

    override fun onResume() {
        super.onResume()
        vis()
    }

    private fun sok(t: String) {
        if (t.isEmpty()) return
        sokt = t
        melding = "Søker …"
        steder = emptyList()
        vis()
        Thread {
            val r = runCatching { Met.sok(t) }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                steder = r.getOrDefault(emptyList())
                melding = if (r.isFailure) "Fikk ikke søkt. Sjekk nettet." else if (steder.isEmpty()) "Fant ingen steder som heter det." else ""
                vis()
            }
        }.start()
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val rolle = getSystemService(RoleManager::class.java)
        val hjemme = rolle.isRoleHeld(RoleManager.ROLE_HOME)
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Innred"))
            addView(ui.box(k).apply {
                addView(ui.text(k, "Hjemskjerm", WaddleTokens.TEXT_LG, bold = true))
                addView(ui.text(k, if (hjemme) "Pingvinhjem er hjemskjermen din. Den gamle ligger der fortsatt." else "Hjem-bevegelsen går til den gamle hjemskjermen. Du kan bytte tilbake når som helst.", muted = true))
                addView(ui.button(k, if (hjemme) "Bytt hjemskjerm" else "Gjør til hjemskjerm", primary = !hjemme) {
                    if (!hjemme && rolle.isRoleAvailable(RoleManager.ROLE_HOME)) startActivityForResult(rolle.createRequestRoleIntent(RoleManager.ROLE_HOME), 1) else startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                })
            })
            addView(ui.box(k).apply {
                val iBruk = Tapet.iBruk(k)
                addView(ui.text(k, "Bakgrunn", WaddleTokens.TEXT_LG, bold = true))
                addView(ui.text(k, if (iBruk) "Pingvinen er bakgrunnen din, så overgangen fra apper går i ett." else "Når du sveiper sakte opp fra en app, viser Android bakgrunnsbildet ditt bak appene. Bruk pingvinen der også, så går det i ett.", muted = true))
                if (!iBruk) addView(ui.button(k, "Bruk pingvinen som bakgrunn", primary = hjemme) { if (!Tapet.velg(k)) android.widget.Toast.makeText(k, "Telefonen har ingen velger for levende bakgrunner.", android.widget.Toast.LENGTH_LONG).show() })
            })
            addView(ui.box(k).apply {
                addView(ui.text(k, "Vær og sol", WaddleTokens.TEXT_LG, bold = true))
                addView(ui.text(k, "Viser ${lager.sted.navn}. Været er fra MET Norge. Appen bruker ikke posisjonen din.", muted = true))
                val felt = Deler.felt(k, "Sted").apply {
                    setText(sokt)
                    imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
                    setOnEditorActionListener { _, _, _ ->
                        sok(text.toString().trim())
                        true
                    }
                }
                addView(felt)
                addView(ui.button(k, "Søk") { sok(felt.text.toString().trim()) })
                if (melding.isNotEmpty()) addView(ui.text(k, melding, muted = true))
                steder.forEach { s ->
                    addView(Deler.klikkbar(ui.listRow(k, s.navn, iconName = "map-pin")) {
                        lager.sted = s
                        lager.vaerHentet = 0
                        steder = emptyList()
                        sokt = ""
                        vis()
                    })
                }
            })
            addView(ui.box(k).apply {
                addView(ui.text(k, "Snora", WaddleTokens.TEXT_LG, bold = true))
                addView(ui.text(k, "Hold på et kort og dra for å flytte det. Hold og slipp for å endre det eller ta det ned.", muted = true))
                addView(ui.button(k, "Heng opp en widget") { startActivity(Intent(k, WidgetActivity::class.java)) })
                addView(Deler.verdi(k, "Neste avganger", if (lager.avganger) "På" else "Av") {
                    lager.avganger = !lager.avganger
                    lager.nede = emptyList()
                    vis()
                })
                addView(ui.text(k, "Viser de to første stoppene i Avganger.", WaddleTokens.TEXT_SM, muted = true))
                addView(Deler.verdi(k, "Lyd", if (lager.lydkort) "På" else "Av") {
                    lager.lydkort = !lager.lydkort
                    vis()
                })
                addView(Deler.verdi(k, "Været framover", if (lager.vaerkort) "På" else "Av") {
                    lager.vaerkort = !lager.vaerkort
                    vis()
                })
            })
            if (android.os.Build.VERSION.SDK_INT >= 33) addView(ui.box(k).apply {
                addView(ui.text(k, "Lyd fra alle apper", WaddleTokens.TEXT_LG, bold = true))
                addView(ui.text(k, "Legger Lyd ned, Lyd opp og Lydmeny i hurtigmenyen, som du drar ned fra toppen. Android spør om hver av dem.", muted = true))
                addView(ui.button(k, "Legg i hurtigmenyen") { Lyd.leggTilFliser(k) {} })
            })
            addView(ui.box(k).apply {
                addView(ui.text(k, "Finne apper", WaddleTokens.TEXT_LG, bold = true))
                listOf(
                    "Skriv over pingvinen" to "Skriv to eller tre store bokstaver på rad, så åpnes appen. Du får velge når det er tvil.",
                    "Sveip opp under pingvinen" to "Alle appene ligger i havet.",
                    "Sveip til venstre under pingvinen" to "Verkstedet, med appene du har laget selv.",
                    "Hold på pingvinen" to "Dra til en app i ringen og slipp.",
                    "Dra langs høyre kant" to "Finn bokstaven, skli inn på appen og slipp.",
                ).forEach { (a, b) -> addView(ui.listRow(k, a, b)) }
                addView(ui.button(k, "Velg apper i ringen") { startActivity(Intent(k, RingActivity::class.java)) })
                addView(ui.text(k, "Hold på en app for å flytte den. Dra den til pingvinen for å legge den i ringen, eller helt opp for å skjule den.", muted = true))
            })
        })
        Deler.tastatur(k)
    }
}
