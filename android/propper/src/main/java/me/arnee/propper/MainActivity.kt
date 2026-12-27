package me.arnee.propper

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Activity() {
    private val tilganger = arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    private val endret: () -> Unit = { if (!isFinishing) vis() }

    private fun harTilgang() = tilganger.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private val hoved = android.os.Handler(android.os.Looper.getMainLooper())

    private val prov = object : Runnable {
        override fun run() {
            if (harTilgang() && !Propper.koblet) {
                Propper.finnKoblede(this@MainActivity)
                Propper.koble(this@MainActivity)
            }
            hoved.postDelayed(this, 15_000)
        }
    }

    private val bluetooth = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: android.content.Context, i: Intent) {
            hoved.removeCallbacks(prov)
            hoved.postDelayed(prov, 1_500)
        }
    }

    override fun onResume() {
        super.onResume()
        Propper.lytt(this, endret)
        if (harTilgang()) Propper.oppdater()
        val filter = android.content.IntentFilter().apply {
            addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        registerReceiver(bluetooth, filter)
        hoved.post(prov)
        vis()
    }

    override fun onPause() {
        super.onPause()
        hoved.removeCallbacks(prov)
        runCatching { unregisterReceiver(bluetooth) }
        Propper.glem(endret)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (harTilgang()) Propper.finnKoblede(this)
        vis()
    }

    private fun hjelp() {
        AlertDialog.Builder(this)
            .setTitle("Slik virker det")
            .setMessage(
                "Appen styrer ørepropper over Bluetooth, uten produsentens app. Støttet nå: ${Drivere.alle.joinToString(", ") { it.merke }}.\n\n" +
                    "Koble øreproppene til telefonen som vanlig, så finner appen dem selv. Kjenner den dem ikke igjen på navnet, trykker du på merket. Lukk produsentens app, for den kan holde på forbindelsen.\n\n" +
                    "Hurtigknappene ligger i hurtiginnstillingene: én for hver modus. Trykk Legg til hurtigknapper, eller dra ned fra toppen to ganger, trykk på blyanten og dra dem inn.\n\n" +
                    "Under Knapper ser du hva hvert trykk gjør på hver side, der øreproppene forteller det. Trykk på en rad for å endre den."
            )
            .setPositiveButton("OK", null)
            .show()
    }

    private fun leggTilFliser() {
        if (Build.VERSION.SDK_INT < 33) return
        val sb = getSystemService(StatusBarManager::class.java)
        val fliser = listOf(
            Triple(StoyFlis::class.java, Modus.STOY.navn, R.drawable.ic_headphone),
            Triple(LyttFlis::class.java, Modus.LYTT.navn, R.drawable.ic_audio_waveform),
            Triple(AvFlis::class.java, Modus.AV.navn, R.drawable.ic_volume_x),
        )
        fun neste(i: Int) {
            val (klasse, navn, ikon) = fliser.getOrNull(i) ?: return
            sb.requestAddTileService(ComponentName(this, klasse), navn, Icon.createWithResource(this, ikon), mainExecutor) { neste(i + 1) }
        }
        neste(0)
    }

    private fun undersok(navn: String, tjenester: List<String>) {
        val tekst = "$navn\n" + tjenester.joinToString("\n").ifEmpty { "Ingen tjenester lagret. Koble til enheten og prøv igjen." }
        AlertDialog.Builder(this)
            .setTitle(navn)
            .setMessage(tekst)
            .setPositiveButton("Kopier") { _, _ ->
                getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("tjenester", tekst))
            }
            .setNegativeButton("Lukk", null)
            .show()
    }

    private fun visLogg() {
        val tekst = synchronized(Propper.logg) { Propper.logg.joinToString("\n") }.ifEmpty { "Tom." }
        AlertDialog.Builder(this)
            .setTitle("Logg")
            .setMessage(tekst)
            .setPositiveButton("Kopier") { _, _ ->
                getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("logg", tekst))
            }
            .setNegativeButton("Lukk", null)
            .show()
    }

    private fun prosent(v: Int?) = if (v == null || v !in 0..100) "–" else "$v %"

    private fun endreKnapp(k: Knapp) {
        AlertDialog.Builder(this)
            .setTitle("${k.side.navn}, ${k.trykk.navn.lowercase()}")
            .setItems(k.valg.map { it.navn }.toTypedArray()) { _, i -> Propper.settKnapp(k, k.valg[i].verdi) }
            .setNegativeButton("Avbryt", null)
            .show()
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val bred = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        val innhold = ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, "Ørepropper", "info-box", "Hjelp") { hjelp() })
            if (!harTilgang()) {
                addView(ui.box(k).apply {
                    addView(ui.listRow(k, "Tilgang", "Appen trenger lov til å finne og koble til enheter i nærheten for å snakke med øreproppene.", iconName = "headphone"))
                    addView(ui.button(k, "Gi tilgang", primary = true) { requestPermissions(tilganger, 1) })
                })
                return@apply
            }
            Propper.koblede.filter { it.driver == null }.forEach { kb ->
                addView(ui.box(k).apply {
                    addView(ui.listRow(k, kb.navn, "Appen kjenner ikke igjen disse ennå. Er det et av merkene under, trykk på det.", iconName = "headphone"))
                    Drivere.alle.forEach { d -> addView(ui.button(k, d.merke) { Propper.settMerke(k, kb, d) }, bred) }
                    addView(ui.button(k, "Vis tjenester") { undersok(kb.navn, kb.tjenester) }, bred)
                })
            }
            val valgt = Propper.valgt(k)
            if (valgt == null) {
                if (Propper.koblede.isEmpty()) addView(ui.box(k).apply {
                    addView(ui.text(k, "Ingen ørepropper er koblet til. Koble dem til telefonen, så dukker de opp her.", muted = true))
                    addView(ui.button(k, "Bluetooth-innstillinger") { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) })
                })
                addView(ui.button(k, "Vis logg") { visLogg() })
                return@apply
            }
            val t = Propper.tilstand
            val d = Propper.driver ?: valgt.driver
            val andre = Propper.koblede.filter { it.driver != null && it.adresse != valgt.adresse }
            addView(Deler.klikkbar(ui.listRow(k, t.navn.ifEmpty { valgt.navn }, listOfNotNull(d.merke, Propper.status.ifEmpty { null }, t.melding).joinToString("\n"), iconName = "headphone")) {
                if (andre.isNotEmpty()) AlertDialog.Builder(k)
                    .setTitle("Bytt ørepropper")
                    .setItems(andre.map { it.navn }.toTypedArray()) { _, i -> andre[i].let { kb -> Propper.velgEnhet(k, Paret(kb.adresse, kb.navn, kb.driver!!)) } }
                    .show()
            })
            val modus = t.modus ?: Propper.sist(k)
            addView(ui.box(k).apply {
                addView(ui.text(k, "Modus", WaddleTokens.TEXT_LG, bold = true))
                d.moduser.forEach { m -> addView(ui.button(k, m.navn, primary = m == modus) { Propper.velg(k, m) }, bred) }
            })
            val batteri = listOfNotNull(
                t.venstre?.let { "Venstre" to it },
                t.hoyre?.let { "Høyre" to it },
                t.samlet?.let { (if (t.etui != null) "Øreproppen" else "Batteri") to it },
                t.etui?.let { "Etui" to it },
            )
            if (batteri.isNotEmpty()) addView(ui.box(k).apply {
                addView(ui.text(k, "Batteri", WaddleTokens.TEXT_LG, bold = true))
                batteri.forEach { (navn, v) -> addView(ui.listRow(k, navn, prosent(v))) }
            })
            val knapper = d.knapper(t)
            if (knapper.isNotEmpty()) addView(ui.box(k).apply {
                addView(ui.text(k, "Knapper", WaddleTokens.TEXT_LG, bold = true))
                Side.entries.forEach { side ->
                    val rader = knapper.filter { it.side == side }
                    if (rader.isEmpty()) return@forEach
                    addView(ui.text(k, side.navn, WaddleTokens.TEXT_SM, muted = true))
                    rader.forEach { kn ->
                        val navn = kn.valg.firstOrNull { it.verdi == kn.verdi }?.navn ?: if (kn.verdi == null) "Henter" else "Ukjent (${kn.verdi})"
                        addView(Deler.klikkbar(ui.listRow(k, kn.trykk.navn, navn)) { if (Propper.koblet) endreKnapp(kn) })
                    }
                }
            })
            if (!Propper.koblet) addView(ui.button(k, "Prøv igjen") {
                Propper.kobleFra()
                Propper.koble(k)
            })
            if (Build.VERSION.SDK_INT >= 33) addView(ui.button(k, "Legg til hurtigknapper") { leggTilFliser() })
            addView(ui.button(k, "Vis logg") { visLogg() })
            if (Propper.koblet && d.transport is Transport.Ble) addView(ui.button(k, if (Propper.kartlegger) "Stopp kartlegging" else "Kartlegg innstillinger", primary = Propper.kartlegger) {
                if (!Propper.kartlegger) AlertDialog.Builder(k)
                    .setTitle("Kartlegg innstillinger")
                    .setMessage("Appen leser alt øreproppene viser hvert annet sekund, i tre minutter, og skriver endringer i loggen. Den skriver ingenting til dem.\n\nÅpne produsentens app nå og endre én innstilling om gangen, med noen sekunders mellomrom. Skriv ned rekkefølgen. Kom så tilbake hit, trykk Vis logg og Kopier.")
                    .setPositiveButton("Start") { _, _ -> Propper.kartlegg(true) }
                    .setNegativeButton("Avbryt", null)
                    .show()
                else Propper.kartlegg(false)
            })
        }
        ui.screen(this, innhold)
    }
}
