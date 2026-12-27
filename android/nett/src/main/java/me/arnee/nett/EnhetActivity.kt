package me.arnee.nett

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class EnhetActivity : Side() {
    private val ip by lazy { intent.getStringExtra("ip").orEmpty() }
    private var porter: List<Int>? = null
    private var svartid: Int? = null
    private var maalt = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        oppdater()
    }

    override fun oppdater() {
        Thread {
            val ms = Enheter.svartid(ip)
            runOnUiThread {
                svartid = ms
                maalt = true
                vis()
            }
            val p = Enheter.porter(ip)
            runOnUiThread {
                porter = p
                drar = false
                vis()
            }
        }.start()
    }

    override fun innhold(): View {
        val ui = WaddleUi
        val k = this
        val n = Tilstand.eget(k)
        val e = Enheter.finn(ip) ?: Enhet(ip)
        val slag = e.slag(n).second
        return ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Enhet"))
            addView(ui.box(k).apply {
                addView(overskrift(e.navn ?: slag.ifEmpty { "Ukjent enhet" }))
                addView(Deler.verdi(k, "Adresse", e.ip))
                if (slag.isNotEmpty()) addView(Deler.verdi(k, "Type", slag))
                if (e.modell.isNotEmpty()) addView(ui.text(k, e.modell, muted = true))
                if (e.dns.isNotEmpty()) addView(ui.text(k, e.dns, muted = true))
                addView(Deler.verdi(k, "Svartid", svartid?.let { "$it ms" } ?: if (maalt) "Svarer ikke på ping" else "Måler"))
            })
            addView(ui.box(k).apply {
                addView(overskrift("Åpne porter"))
                val p = porter
                when {
                    p == null -> addView(tekst("Sjekker"))
                    p.isEmpty() -> addView(tekst("Ingen av de ${Porter.NAVN.size} vanligste er åpne."))
                    else -> p.forEach { port -> addView(Deler.verdi(k, Porter.NAVN[port].orEmpty(), "$port")) }
                }
                val side = p?.firstOrNull { it == 80 } ?: p?.firstOrNull { it == 443 } ?: p?.firstOrNull { it == 8080 }
                if (side != null) addView(ui.button(k, "Åpne nettsiden") {
                    val adresse = if (side == 443) "https://$ip/" else if (side == 80) "http://$ip/" else "http://$ip:$side/"
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(adresse))) }
                })
            })
        }
    }
}
