package me.arnee.propper

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.StatusBarManager
import android.bluetooth.BluetoothAdapter
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Activity() {
    private val tilganger = arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    private val endret: () -> Unit = { if (!isFinishing) vis() }

    private fun harTilgang() = tilganger.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    override fun onResume() {
        super.onResume()
        Propper.lytt(this, endret)
        if (harTilgang()) {
            Propper.koble(this)
            Propper.oppdater()
        }
        vis()
    }

    override fun onPause() {
        super.onPause()
        Propper.glem(endret)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (harTilgang()) Propper.koble(this)
        vis()
    }

    private fun hjelp() {
        AlertDialog.Builder(this)
            .setTitle("Slik virker det")
            .setMessage(
                "Appen styrer Bowers & Wilkins-ørepropper som Pi8 over Bluetooth, uten B&W-appen.\n\n" +
                    "Ha øreproppene ute av etuiet og koblet til telefonen. Første gang søker appen etter dem, og etterpå husker den hvilke det var.\n\n" +
                    "Hurtigknappene ligger i hurtiginnstillingene: én for hver modus. Trykk Legg til hurtigknapper, eller dra ned fra toppen to ganger, trykk på blyanten og dra dem inn.\n\n" +
                    "Hva berøringene på øreproppene gjør, kan ikke endres herfra ennå."
            )
            .setPositiveButton("OK", null)
            .show()
    }

    private fun leggTilFliser() {
        if (Build.VERSION.SDK_INT < 33) return
        val sb = getSystemService(StatusBarManager::class.java)
        val fliser = listOf(
            Triple(StoyFlis::class.java, "Støydemping", R.drawable.ic_headphone),
            Triple(LyttFlis::class.java, "Gjennomlytting", R.drawable.ic_audio_waveform),
            Triple(AvFlis::class.java, "Normal", R.drawable.ic_volume_x),
        )
        fun neste(i: Int) {
            val (klasse, navn, ikon) = fliser.getOrNull(i) ?: return
            sb.requestAddTileService(ComponentName(this, klasse), navn, Icon.createWithResource(this, ikon), mainExecutor) { neste(i + 1) }
        }
        neste(0)
    }

    private fun prosent(v: Int?) = if (v == null || v !in 0..100) "–" else "$v %"

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val innhold = ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Ørepropper", "info-box", "Hjelp") { hjelp() })
            if (!harTilgang()) {
                addView(ui.box(k).apply {
                    addView(ui.listRow(k, "Tilgang", "Appen trenger lov til å finne og koble til enheter i nærheten for å snakke med øreproppene.", iconName = "headphone"))
                    addView(ui.button(k, "Gi tilgang", primary = true) { requestPermissions(tilganger, 1) })
                })
                return@apply
            }
            addView(ui.text(k, Propper.status.ifEmpty { "Kobler til …" }, muted = true))
            val valgt = Propper.modus ?: Propper.sist(k)
            addView(ui.box(k).apply {
                addView(ui.text(k, "Modus", WaddleTokens.TEXT_LG, bold = true))
                Modus.entries.forEach { m ->
                    addView(ui.button(k, m.navn, primary = m == valgt) { Propper.velg(k, m) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                }
            })
            if (Propper.batteri.isNotEmpty()) addView(ui.box(k).apply {
                addView(ui.text(k, "Batteri", WaddleTokens.TEXT_LG, bold = true))
                addView(ui.listRow(k, "Venstre", prosent(Propper.batteri.getOrNull(0))))
                addView(ui.listRow(k, "Høyre", prosent(Propper.batteri.getOrNull(1))))
                addView(ui.listRow(k, "Etui", prosent(Propper.batteri.getOrNull(2))))
            })
            if (!Propper.koblet) addView(ui.button(k, "Prøv igjen") {
                Propper.kobleFra()
                Propper.koble(k)
            })
            if (Build.VERSION.SDK_INT >= 33) addView(ui.button(k, "Legg til hurtigknapper") { leggTilFliser() })
            if (Propper.koblet) addView(ui.button(k, "Bluetooth-innstillinger") { startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) })
        }
        ui.screen(this, innhold)
    }
}
