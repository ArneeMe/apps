package me.arnee.sovn

import android.app.Activity
import android.app.AlertDialog
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.widget.LinearLayout
import java.text.DateFormat
import java.util.Date
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Activity() {

    override fun onResume() {
        super.onResume()
        vis()
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val gaar = Timer.gaar(k)
        val innhold = ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Søvntimer", "info-box", "Hjelp") { hjelp() })
            if (gaar) {
                val klokka = DateFormat.getTimeInstance(DateFormat.SHORT, java.util.Locale("nb", "NO")).format(Date(Timer.slutt(k)))
                addView(ui.text(k, "${Timer.minutterIgjen(k)} min igjen", WaddleTokens.TEXT_XL, bold = true))
                addView(ui.text(k, "Media stopper og skjermen låses kl. $klokka.", muted = true))
                addView(ui.button(k, "Stopp", primary = true) {
                    Timer.stopp(k)
                    vis()
                })
            } else {
                addView(ui.box(k).apply {
                    addView(ui.text(k, "Start", WaddleTokens.TEXT_LG, bold = true))
                    Timer.VALG.forEachIndexed { i, minutter ->
                        if (i > 0) addView(ui.divider(k))
                        addView(Deler.klikkbar(ui.listRow(k, "$minutter min", if (minutter == Timer.siste(k)) "Hurtigknappen bruker denne" else null)) {
                            Timer.start(k, minutter)
                            vis()
                        })
                    }
                })
            }
            if (!Timer.kanLase(k)) {
                addView(ui.box(k).apply {
                    addView(ui.listRow(k, "Skjermen låses ikke", "Nå stopper bare lyden. Gi Søvntimer lov til å låse skjermen, så slår den seg av når tiden er ute.", iconName = "lock"))
                    addView(ui.button(k, "Gi tilgang") {
                        startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, Timer.admin(k))
                            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Søvntimer låser skjermen når tiden er ute. Det er det eneste appen får lov til."))
                    })
                })
            }
        }
        ui.screen(this, innhold)
    }

    private fun hjelp() {
        AlertDialog.Builder(this)
            .setTitle("Slik virker det")
            .setMessage(
                "Velg hvor lenge du vil høre på. Når tiden er ute, stopper musikk, lydbok eller podkast, og skjermen låses.\n\n" +
                    "Hurtigknapp: dra ned fra toppen av skjermen to ganger, trykk på blyanten og dra Søvntimer inn blant knappene. Den starter med siste tid du valgte her.\n\n" +
                    "For å låse skjermen må Søvntimer være enhetsadministrator. Den får bare lov til å låse skjermen. " +
                    "Vil du avinstallere appen, slå av tilgangen først. Søk etter «administrator» i Innstillinger."
            )
            .setPositiveButton("OK", null)
            .show()
    }
}
