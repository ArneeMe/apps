package me.arnee.telefon

import android.app.Activity
import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.telecom.TelecomManager
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class InnstillingerActivity : Activity() {
    private val faner = listOf("tastatur" to "Tastatur", "logg" to "Logg", "kontakter" to "Kontakter")

    override fun onResume() {
        super.onResume()
        vis()
    }

    private fun apne(i: Intent) {
        runCatching { startActivity(i) }
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val start = Data.innstilling(k, "start", "tastatur")
        val trykk = Data.innstilling(k, "trykk", "ring")
        val vibrer = Data.innstilling(k, "vibrer", "ja") == "ja"
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Innstillinger"))
            addView(ui.box(k).apply {
                addView(Deler.verdi(k, "Åpne på", faner.first { it.first == start }.second) {
                    Data.sett(k, "start", faner[(faner.indexOfFirst { it.first == start } + 1) % faner.size].first)
                    vis()
                })
                addView(ui.divider(k))
                addView(Deler.verdi(k, "Trykk i logg og kontakter", if (trykk == "ring") "Ring" else "Legg i tastaturet") {
                    Data.sett(k, "trykk", if (trykk == "ring") "tastatur" else "ring")
                    vis()
                })
                addView(ui.divider(k))
                addView(Deler.verdi(k, "Vibrer på tastene", if (vibrer) "På" else "Av") {
                    Data.sett(k, "vibrer", if (vibrer) "nei" else "ja")
                    vis()
                })
                addView(ui.divider(k))
                addView(Deler.verdi(k, "Favoritter", "${Data.favoritter(k).size}"))
            })
            addView(ui.text(k, "Favoritter legger du til med stjerna under Kontakter. De ligger øverst på tastaturet.", muted = true))
            addView(ui.text(k, "Telefonen", WaddleTokens.TEXT_LG, bold = true))
            addView(ui.box(k).apply {
                addView(Deler.verdi(k, "Standard telefonapp", if (Data.standard(k)) "Ja" else "Nei, gjør til standard") {
                    if (Data.standard(k)) return@verdi
                    if (Build.VERSION.SDK_INT >= 29) apne(getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_DIALER))
                    else apne(Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName))
                })
                addView(ui.divider(k))
                addView(Deler.verdi(k, "Ringetone", "Åpne") { apne(Intent(Settings.ACTION_SOUND_SETTINGS)) })
                addView(ui.divider(k))
                addView(Deler.verdi(k, "Blokkerte numre", "Åpne") { apne(getSystemService(TelecomManager::class.java).createManageBlockedNumbersIntent()) })
                addView(ui.divider(k))
                addView(Deler.verdi(k, "Tillatelser og varsler", "Åpne") {
                    apne(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")))
                })
            })
            addView(ui.text(k, "Ringetonen er den du har valgt i telefonens lydinnstillinger. Blokkerte numre gjelder for alle apper.", muted = true))
            addView(ui.text(k, "Snarveier", WaddleTokens.TEXT_LG, bold = true))
            addView(ui.text(k, "Hold inne 0 for +. Hold inne Slett for å tømme nummeret. Trykk Ring med tomt nummer for å hente det siste du ringte.", muted = true))
        })
    }
}
