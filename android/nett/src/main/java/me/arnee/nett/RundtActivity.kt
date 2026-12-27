package me.arnee.nett

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class RundtActivity : Side() {
    private var band: Band? = null
    private var alle: List<Wifi> = emptyList()
    private val hoved = Handler(Looper.getMainLooper())
    private val mottaker = object : BroadcastReceiver() {
        override fun onReceive(k: Context, i: Intent) = ferdig()
    }

    override fun side() = band

    override fun onStart() {
        super.onStart()
        registerReceiver(mottaker, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION))
        alle = Tilstand.rundt(this)
        Tilstand.sok(this)
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(mottaker)
        hoved.removeCallbacksAndMessages(null)
        drar = false
    }

    private fun ferdig() {
        alle = Tilstand.rundt(this)
        drar = false
        vis()
    }

    override fun oppdater() {
        if (Tilstand.sok(this)) hoved.postDelayed({ ferdig() }, 8_000) else {
            hoved.post { ferdig() }
        }
    }

    override fun innhold(): View {
        val ui = WaddleUi
        val k = this
        val n = Tilstand.eget(k)
        val finnes = Band.entries.filter { b -> alle.any { it.band == b } }
        val valgt = band?.takeIf { it in finnes } ?: n?.takeIf { it.frekvens > 0 }?.let { Kanaler.band(it.frekvens) }?.takeIf { it in finnes } ?: finnes.firstOrNull()
        return ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Nett rundt deg"))
            if (valgt == null) {
                addView(tekst(when {
                    !Tilstand.tilgang(k) -> "Gi appen tilgang til posisjon på forsiden først."
                    !Tilstand.posisjonPa(k) -> "Slå på posisjon på telefonen. Ellers skjuler Android nettene."
                    else -> "Fant ingen nett ennå. Dra ned for å søke igjen."
                }))
                return@apply
            }
            addView(ui.row(k).apply {
                finnes.forEach { b ->
                    addView(ui.button(k, b.navn, primary = b == valgt) {
                        band = b
                        vis()
                    }.apply {
                        isSelected = b == valgt
                        minWidth = 0
                        minimumWidth = 0
                        setPadding(0, 0, 0, 0)
                    }, fyll())
                }
            })
            addView(ui.box(k).apply {
                addView(tekst("Signal i dBm per kanal", dempet = true))
                addView(Graf(k, valgt, alle, n?.bssid), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ui.dp(k, 240)))
                addView(ui.text(k, Kanaler.rad(valgt, alle, n?.navn, n?.bssid)))
            })
            val her = alle.filter { it.band == valgt }
            addView(ui.box(k).apply {
                addView(overskrift(if (her.size == 1) "1 nett" else "${her.size} nett"))
                her.forEach { w ->
                    val eget = w.bssid.equals(n?.bssid, true)
                    addView(ui.row(k, WaddleTokens.SPACE_3).apply {
                        addView(ui.column(k, WaddleTokens.SPACE_1).apply {
                            addView(ui.text(k, w.navn.ifEmpty { "Skjult nett" }, bold = eget))
                            addView(ui.text(k, "${if (eget) "Ditt, k" else "K"}anal ${w.kanal}, ${w.bredde} MHz, ${w.sikkerhet}", WaddleTokens.TEXT_SM, muted = true))
                        }, fyll())
                        addView(ui.text(k, "${w.dbm}", bold = eget))
                    })
                }
            })
            addView(ui.text(k, "Android lar en app søke fire ganger på to minutter. Oftere enn det får du samme svar igjen.", WaddleTokens.TEXT_SM, muted = true))
        }
    }
}
