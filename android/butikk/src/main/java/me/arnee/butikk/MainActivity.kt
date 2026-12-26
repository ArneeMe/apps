package me.arnee.butikk

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Activity() {
    private var apper: List<App>? = null
    private var feil: String? = null
    private val henter = mutableSetOf<String>()
    private val apne = mutableSetOf<String>()
    private var visSkjulte = false
    private var sok = ""
    private val sokefelt by lazy {
        Deler.felt(this, "Søk etter apper").apply {
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(e: android.text.Editable?) {
                    val ny = e?.toString().orEmpty().trim()
                    if (ny == sok) return
                    sok = ny
                    vis()
                    requestFocus()
                }
            })
        }
    }
    private val skjulte get() = getSharedPreferences("butikk", MODE_PRIVATE).getStringSet("skjulte", emptySet())!!

    private fun skjul(pakke: String, skjult: Boolean) {
        val ny = if (skjult) skjulte + pakke else skjulte - pakke
        getSharedPreferences("butikk", MODE_PRIVATE).edit().putStringSet("skjulte", ny).apply()
        vis()
    }

    private fun hjelp() {
        AlertDialog.Builder(this)
            .setTitle("Om Butikk")
            .setMessage(
                "Her ligger Arnes egne apper. De bygges fra det åpne repoet ArneeMe/apps på GitHub.\n\n" +
                    "Første gang du installerer, spør Android om Butikk får installere apper. Si ja, så går resten av seg selv.\n\n" +
                    "Trykk på en app for å se hva den gjør. Apper du ikke vil ha, kan du skjule.\n\n" +
                    "Noen apper viser adb-kommandoer. De gir ekstra tilganger og er valgfrie. De kjøres fra en PC med telefonen koblet til med USB og USB-feilsøking på."
            )
            .setPositiveButton("OK", null)
            .show()
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) runCatching { Katalog.ryddOkter(applicationContext) }
    }

    override fun onResume() {
        super.onResume()
        last()
    }

    private fun last() {
        vis()
        Thread {
            if (apper == null) Katalog.lagret(this)?.let { lagret ->
                runOnUiThread {
                    if (apper == null) apper = lagret
                    vis()
                }
            }
            val resultat = runCatching { Katalog.hent() }
            resultat.onSuccess { Katalog.lagre(this, it) }
            runOnUiThread {
                resultat.onSuccess {
                    apper = it
                    feil = null
                }.onFailure { feil = "${it.javaClass.simpleName}: ${it.message}" }
                vis()
            }
        }.start()
    }

    private fun oppdaterAlle(liste: List<App>) {
        val utdaterte = liste.filter { (Katalog.installert(this, it.pakke) ?: Long.MAX_VALUE) < it.versjon }
            .sortedBy { it.pakke == packageName }
        henter.addAll(utdaterte.map { it.pakke })
        vis()
        Thread {
            utdaterte.forEach { app ->
                val feil = runCatching { Katalog.installerOgVent(this, app) }.getOrElse { it.message ?: it.javaClass.simpleName }
                runOnUiThread {
                    henter.remove(app.pakke)
                    feil?.let { android.widget.Toast.makeText(this, "Fikk ikke oppdatert ${app.navn}: $it", android.widget.Toast.LENGTH_LONG).show() }
                    vis()
                }
            }
        }.start()
    }

    private fun installer(app: App) {
        henter.add(app.pakke)
        vis()
        Thread {
            val resultat = runCatching { Katalog.installer(this, app) }
            runOnUiThread {
                henter.remove(app.pakke)
                resultat.exceptionOrNull()?.let { android.widget.Toast.makeText(this, "Fikk ikke installert ${app.navn}: ${it.javaClass.simpleName}: ${it.message}", android.widget.Toast.LENGTH_LONG).show() }
                vis()
            }
        }.start()
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val rullet = (findViewById<android.view.ViewGroup>(android.R.id.content)?.getChildAt(0) as? android.widget.ScrollView)?.scrollY ?: 0
        val innhold = ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Butikk", "info-box", "Hjelp") { hjelp() })
            if (!packageManager.canRequestPackageInstalls()) {
                addView(ui.box(k).apply {
                    addView(ui.listRow(k, "Installering", "Butikk trenger lov til å installere apper.", iconName = "download"))
                    addView(ui.button(k, "Gi tilgang", primary = true) {
                        startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                    })
                })
            }
            val liste = apper
            when {
                feil != null && liste == null -> addView(ui.text(k, "Fikk ikke hentet listen. Sjekk nettet og trykk Oppdater.\n$feil", muted = true))
                liste == null -> addView(ui.text(k, "Henter", muted = true))
                else -> {
                    val antall = liste.count { (Katalog.installert(k, it.pakke) ?: Long.MAX_VALUE) < it.versjon && it.pakke !in henter }
                    if (antall > 0) addView(ui.button(k, "Oppdater alle ($antall)", primary = true) { oppdaterAlle(liste) })
                    val skjult = skjulte
                    val synlige = liste.filter { it.pakke !in skjult || Katalog.installert(k, it.pakke) != null }
                    val gjemt = liste - synlige.toSet()
                    (sokefelt.parent as? android.view.ViewGroup)?.removeView(sokefelt)
                    addView(sokefelt)
                    val treff = { a: App -> sok.isEmpty() || a.navn.contains(sok, ignoreCase = true) || a.om.contains(sok, ignoreCase = true) }
                    addView(ui.box(k).apply {
                    val viste = (if (visSkjulte || sok.isNotEmpty()) liste else synlige).filter(treff)
                    if (viste.isEmpty() && sok.isNotEmpty()) addView(ui.text(k, "Ingen apper passer «$sok».", muted = true))
                    if (viste.isNotEmpty()) viste.sortedBy { app ->
                        val har = Katalog.installert(k, app.pakke)
                        when {
                            har != null && har < app.versjon -> 0
                            har != null -> 1
                            else -> 2
                        }
                    }.forEachIndexed { i, app ->
                        if (i > 0) addView(ui.divider(k))
                        val har = Katalog.installert(k, app.pakke)
                        val status = when {
                            app.pakke in henter -> "Laster ned"
                            har == null -> "Ikke installert"
                            har < app.versjon -> "Ny versjon: $har til ${app.versjon}"
                            else -> "Oppdatert, versjon $har"
                        }
                        addView(Deler.klikkbar(ui.listRow(k, app.navn, if (app.pakke in apne) "${app.om}\n$status" else status)) {
                            if (!apne.remove(app.pakke)) apne.add(app.pakke)
                            vis()
                        })
                        if (app.pakke !in henter && (har == null || har < app.versjon)) {
                            addView(ui.button(k, if (har == null) "Installer" else "Oppdater") { installer(app) })
                        }
                        if (app.pakke in apne && har != null) packageManager.getLaunchIntentForPackage(app.pakke)?.let { start ->
                            if (app.pakke != packageName) addView(ui.button(k, "Åpne") { startActivity(start) })
                        }
                        if (app.pakke in apne && har == null) {
                            addView(ui.button(k, if (app.pakke in skjult) "Vis i lista" else "Skjul") { skjul(app.pakke, app.pakke !in skjult) })
                        }
                        if (app.pakke in apne && har != null && app.adb.isNotEmpty()) {
                            addView(ui.text(k, "Valgfritt. Gir ekstra tilganger, kjøres fra en PC med adb:\n" + app.adb.joinToString("\n"), WaddleTokens.TEXT_SM, muted = true).apply { setTextIsSelectable(true) })
                        }
                    }
                })
                    if (gjemt.isNotEmpty()) addView(Deler.klikkbar(ui.text(k, if (visSkjulte) "Ikke vis skjulte apper" else "Vis skjulte apper (${gjemt.size})", muted = true)) {
                        visSkjulte = !visSkjulte
                        vis()
                    })
                }
            }
            addView(ui.button(k, "Oppdater") { last() })
        }
        ui.screen(this, innhold)
        if (rullet > 0) (findViewById<android.view.ViewGroup>(android.R.id.content)?.getChildAt(0) as? android.widget.ScrollView)?.let { r -> r.post { r.scrollTo(0, rullet) } }
    }
}
