package me.arnee.sms

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.widget.LinearLayout
import android.widget.Toast
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Activity() {
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(Innstillinger.skaler(base))
    }

    private val hent = Runnable { last() }
    private val handler = Handler(Looper.getMainLooper())

    private val endringer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            handler.removeCallbacks(hent)
            handler.postDelayed(hent, 150)
        }
    }

    private fun last() {
        if (checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) return
        val app = applicationContext
        Lager.last({
            Lager.samtaler(app).also { liste -> liste.forEach { s -> s.adresser.forEach { Lager.navn(app, it) } } }
        }) { ny ->
            if (ny == Lager.sisteSamtaler) return@last
            Lager.sisteSamtaler = ny
            vis()
            Lager.last({ Lager.lagreListe(app, ny) }) {}
            ny.take(3).filter { Lager.sisteMeldinger[it.id] == null }.forEach { s ->
                Lager.last({ Lager.meldinger(app, s.id, s.adresser.size > 1) }) { m -> Lager.sisteMeldinger.putIfAbsent(s.id, m) }
            }
        }
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        if (Lager.sisteSamtaler == null) Lager.sisteSamtaler = Lager.lesListe(this)
    }

    override fun onResume() {
        super.onResume()
        val mangler = listOfNotNull(
            Manifest.permission.READ_SMS,
            Manifest.permission.SEND_SMS,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_PHONE_STATE,
            if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null,
        ).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (mangler.isNotEmpty()) requestPermissions(mangler.toTypedArray(), 1)
        contentResolver.registerContentObserver(Uri.parse("content://mms-sms/"), true, endringer)
        vis()
        last()
    }

    override fun onPause() {
        super.onPause()
        contentResolver.unregisterContentObserver(endringer)
    }

    @Deprecated("Activity API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == 2 && !Lager.standard(this)) {
            Toast.makeText(this, "Ble ikke standard. Velg Meldinger under Standardapper, SMS.", Toast.LENGTH_LONG).show()
        }
        vis()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        last()
    }

    private fun gjorStandard() {
        if (Build.VERSION.SDK_INT >= 29) {
            val roller = getSystemService(RoleManager::class.java)
            startActivityForResult(roller.createRequestRoleIntent(RoleManager.ROLE_SMS), 2)
        } else {
            startActivity(Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, packageName))
        }
    }

    private var visArkiv = false
    private var antall = 60
    private var liste: LinearLayout? = null
    private var treff: List<Lager.Treff> = emptyList()
    private val sokNa: Runnable = Runnable {
        val q = sok.text.toString().trim()
        val app = applicationContext
        Thread {
            val t = if (q.length < 2) emptyList() else Lager.sok(app, q)
            runOnUiThread {
                if (isDestroyed || q != sok.text.toString().trim()) return@runOnUiThread
                treff = t
                fyllListe()
            }
        }.start()
    }
    private val sok: android.widget.EditText by lazy {
        Deler.felt(this, "Søk i meldinger").apply {
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) {
                    treff = emptyList()
                    fyllListe()
                    handler.removeCallbacks(sokNa)
                    handler.postDelayed(sokNa, 250)
                }
            })
        }
    }

    private fun rad(navn: String, utdrag: String, tid: String, ny: Boolean, gruppe: Boolean) = WaddleUi.row(this, WaddleTokens.SPACE_3).apply {
        val pad = WaddleUi.dp(this@MainActivity, WaddleTokens.SPACE_3)
        setPadding(0, pad, 0, pad)
        gravity = android.view.Gravity.TOP
        addView(WaddleUi.icon(this@MainActivity, if (gruppe) "users" else "user"))
        addView(WaddleUi.column(this@MainActivity, WaddleTokens.SPACE_1).apply {
            addView(WaddleUi.text(this@MainActivity, navn, bold = ny).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            addView(WaddleUi.text(this@MainActivity, utdrag, WaddleTokens.TEXT_SM, muted = !ny).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(WaddleUi.text(this@MainActivity, tid, WaddleTokens.TEXT_SM, bold = ny, muted = !ny))
    }

    private fun slett(s: Samtale, navn: String) {
        if (!Lager.standard(this)) {
            Toast.makeText(this, "Bare standard SMS-app kan slette. Gjør Meldinger til standard først.", Toast.LENGTH_LONG).show()
            vis()
            return
        }
        AlertDialog.Builder(this)
            .setMessage("Slette samtalen med $navn?")
            .setPositiveButton("Slett") { _, _ ->
                if (!Lager.slett(this, s.id)) Toast.makeText(this, "Fikk ikke slettet samtalen.", Toast.LENGTH_LONG).show()
                vis()
            }
            .setNegativeButton("Avbryt") { _, _ -> vis() }
            .setOnCancelListener { vis() }
            .show()
    }

    private fun fyllListe() {
        val boks = liste ?: return
        val ui = WaddleUi
        val k = this
        boks.removeAllViews()
        val q = sok.text.toString().trim()
        if (q.isNotEmpty()) return fyllTreff(boks, q)
        boks.apply {
            val alle = Lager.sisteSamtaler ?: emptyList()
            val (arkiv, aktive) = alle.partition { Lager.arkivert(k, it) }
            val samtaler = if (visArkiv) arkiv else aktive
            if (samtaler.isEmpty()) addView(ui.text(k, if (Lager.sisteSamtaler == null) "Henter" else if (visArkiv) "Arkivet er tomt." else "Ingen samtaler.", muted = true))
            val byttet = Innstillinger.byttSveip(k)
            if (samtaler.isNotEmpty()) addView(ui.box(k).apply {
                samtaler.take(antall).forEachIndexed { i, s ->
                    if (i > 0) addView(ui.divider(k))
                    val navn = s.adresser.joinToString(", ") { Lager.navn(k, it) }.ifEmpty { "Ukjent" }
                    val utdrag = (Reaksjoner.tolk(s.utdrag)?.let { "Reagerte: ${it.ord}" } ?: s.utdrag).lineSequence().firstOrNull().orEmpty().let { u -> Lager.utkast(k, s.id).let { if (it.isBlank()) u else "Utkast: $it" } }
                    val arkiver = {
                        Lager.arkiver(k, s, !visArkiv)
                        vis()
                    }
                    val slettHandling = { slett(s, navn) }
                    val arkivTekst = if (visArkiv) "Hent tilbake" else "Arkiver"
                    addView(Sveip(
                        k, rad(navn, utdrag, Tid.kort(s.tid), !s.lest, s.adresser.size > 1),
                        if (byttet) "Slett" else arkivTekst,
                        if (byttet) arkivTekst else "Slett",
                        if (byttet) slettHandling else arkiver,
                        if (byttet) arkiver else slettHandling,
                    ) { startActivity(Intent(k, SamtaleActivity::class.java).putExtra("traad", s.id)) })
                }
            })
            if (samtaler.size > antall) {
                addView(ui.button(k, "Vis flere (${samtaler.size - antall})") {
                    antall += 100
                    vis()
                })
            }
            if (!visArkiv && arkiv.isNotEmpty()) {
                addView(ui.button(k, "Arkiv (${arkiv.size})") { visArkiv = true; vis() })
            }
        }
    }

    private fun fyllTreff(boks: LinearLayout, q: String) {
        val ui = WaddleUi
        val k = this
        val alle = Lager.sisteSamtaler ?: emptyList()
        fun navn(s: Samtale) = s.adresser.joinToString(", ") { Lager.navn(k, it) }.ifEmpty { "Ukjent" }
        val sifre = q.filter { it.isDigit() }
        val folk = alle.filter { s -> navn(s).contains(q, true) || sifre.length > 2 && s.adresser.any { a -> sifre in a.filter { it.isDigit() } } }.take(5)
        val etterId = alle.associateBy { it.id }
        fun rader(l: List<Pair<LinearLayout, () -> Unit>>) = boks.addView(ui.box(k).apply {
            l.forEachIndexed { i, (rad, trykk) ->
                if (i > 0) addView(ui.divider(k))
                addView(Deler.klikkbar(rad, trykk))
            }
        })
        if (folk.isNotEmpty()) rader(folk.map { s -> rad(navn(s), s.utdrag, Tid.kort(s.tid), false, s.adresser.size > 1) as LinearLayout to { startActivity(Intent(k, SamtaleActivity::class.java).putExtra("traad", s.id)) } })
        if (treff.isNotEmpty()) rader(treff.take(40).map { t -> rad(etterId[t.traad]?.let { navn(it) } ?: "Ukjent", Utdrag.rundt(t.tekst, q), Tid.kort(t.tid), false, false) as LinearLayout to { startActivity(Intent(k, SamtaleActivity::class.java).putExtra("traad", t.traad).putExtra("finn", t.tid)) } })
        if (folk.isEmpty() && treff.isEmpty()) boks.addView(ui.text(k, if (q.length < 2) "Skriv minst to tegn." else "Ingen treff.", muted = true))
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val innhold = ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, if (visArkiv) "Arkiv" else "Meldinger", "settings-cog", "Innstillinger") {
                startActivity(Intent(k, InnstillingerActivity::class.java))
            })
            if (!Lager.standard(k) && !visArkiv) {
                addView(ui.box(k).apply {
                    addView(ui.listRow(k, "Standardapp", "Meldinger må være standard SMS-app for å ta imot og sende. Trykk Gjør til standard og velg Meldinger.", iconName = "message"))
                    addView(ui.button(k, "Gjør til standard", primary = true) { gjorStandard() })
                    addView(ui.button(k, "Åpne standardapper") {
                        startActivity(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                    })
                })
            }
            addView(ui.row(k).apply {
                if (visArkiv) {
                    addView(ui.button(k, "Tilbake") { visArkiv = false; vis() })
                } else {
                    addView(ui.button(k, "Ny melding", primary = Lager.standard(k)) {
                        startActivity(Intent(k, SamtaleActivity::class.java))
                    })
                }
            })
            if (checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
                addView(ui.text(k, "Trenger tilgang til SMS for å vise meldingene.", muted = true))
            } else {
                (sok.parent as? android.view.ViewGroup)?.removeView(sok)
                addView(sok)
                liste = ui.column(k, WaddleTokens.SPACE_6).also { addView(it) }
                fyllListe()
            }
        }
        ui.screen(this, innhold, visArkiv)
    }

    override fun onBackPressed() {
        if (sok.text.isNotEmpty()) sok.setText("") else if (visArkiv) {
            visArkiv = false
            vis()
        } else {
            @Suppress("DEPRECATION") super.onBackPressed()
        }
    }
}
