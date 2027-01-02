package me.arnee.nett

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.View
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Side() {
    private var svartid: Int? = null
    private var maler = false
    private var spurt = false

    override fun tikk() {
        val ruter = Tilstand.eget(this)?.ruter
        if (ruter != null && !maler) {
            maler = true
            Thread {
                val ms = Enheter.svartid(ruter)
                runOnUiThread {
                    svartid = ms
                    maler = false
                    vis()
                }
            }.start()
        }
        vis()
    }

    override fun oppdater() {
        Tilstand.sok(this)
        drar = false
        tikk()
    }

    override fun onRequestPermissionsResult(kode: Int, tillatelser: Array<out String>, svar: IntArray) {
        super.onRequestPermissionsResult(kode, tillatelser, svar)
        spurt = true
        if (Tilstand.tilgang(this)) Tilstand.sok(this)
        vis()
    }

    private fun kopier(t: String?) {
        if (t.isNullOrEmpty()) return
        getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("Adresse", t))
        if (android.os.Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(this, "Kopiert", android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun giTilgang() {
        if (spurt && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        } else {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 1)
        }
    }

    private fun apne(side: Class<out Activity>) = startActivity(Intent(this, side))

    override fun innhold(): View {
        val ui = WaddleUi
        val k = this
        val n = Tilstand.eget(k)
        val tilgang = Tilstand.tilgang(k)
        return ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Nett"))
            if (!tilgang) addView(ui.box(k).apply {
                addView(tekst("Android krever presis posisjon for å vise navnet på nettet og nettene rundt deg. Nett lagrer ikke posisjonen og sender den ingen steder."))
                addView(ui.button(k, "Gi tilgang", primary = true) { giTilgang() })
            }) else if (!Tilstand.posisjonPa(k)) addView(ui.box(k).apply {
                addView(tekst("Posisjon er slått av på telefonen. Da skjuler Android nettene."))
                addView(ui.button(k, "Slå på posisjon", primary = true) { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) })
            })
            addView(ui.box(k).apply {
                if (n == null) {
                    addView(overskrift("Ikke på wifi"))
                    addView(tekst(if (Tilstand.wifiPa(k)) "Koble til et nett for å se det her." else "Wifi er slått av."))
                    addView(ui.button(k, "Åpne wifi") { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) })
                    return@apply
                }
                addView(overskrift(n.navn.ifEmpty { "Nettet ditt" }))
                addView(maler(Kanaler.ruter(n.dbm)))
                addView(Deler.verdi(k, "Signal", "${n.dbm} dBm, ${Kanaler.styrke(n.dbm)}"))
                if (n.frekvens > 0) addView(Deler.verdi(k, "Bånd", "${Kanaler.band(n.frekvens).navn}, kanal ${Kanaler.kanal(n.frekvens)}"))
                addView(Deler.verdi(k, "Fart til ruter", if (n.fart > 0) "${n.fart} Mbit/s" else "Ukjent"))
                addView(Deler.verdi(k, "Svartid til ruter", svartid?.let { "$it ms" } ?: "Måler"))
                addView(Deler.verdi(k, "Internett", if (n.internett) "Ja" else "Nei"))
            })
            addView(ui.box(k).apply {
                addView(Deler.klikkbar(ui.listRow(k, "Nett rundt deg", "Kanaler, signal og hvor det er roligst", iconName = "signal")) { apne(RundtActivity::class.java) })
                if (n != null) {
                    addView(ui.divider(k))
                    addView(Deler.klikkbar(ui.listRow(k, "Enheter", "Hva som er koblet til samme nett", iconName = "monitor")) { apne(EnheterActivity::class.java) })
                }
            })
            if (n != null) addView(ui.box(k).apply {
                addView(Deler.verdi(k, "Telefonen", n.ip) { kopier(n.ip) })
                addView(Deler.verdi(k, "Ruter", n.ruter ?: "Ukjent") { kopier(n.ruter) })
                addView(Deler.verdi(k, "DNS", n.dns.firstOrNull { ':' !in it } ?: n.dns.firstOrNull() ?: "Ukjent") { kopier(n.dns.firstOrNull { ':' !in it } ?: n.dns.firstOrNull()) })
            })
        }
    }
}
