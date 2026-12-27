package me.arnee.koder

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Laast() {
    private val hoved = Handler(Looper.getMainLooper())
    private var koder: List<Kode>? = null
    private var feil = false
    private var sok = ""
    private var venter: String? = null
    private var rader: List<Triple<Kode, TextView, TextView>> = emptyList()
    private val tikk = object : Runnable {
        override fun run() {
            oppdater()
            hoved.postDelayed(this, 1_000 - System.currentTimeMillis() % 1_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) venter = intent.dataString
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.dataString?.let { venter = it }
    }

    override fun onResume() {
        super.onResume()
        if (apen) last() else {
            koder = null
            vis()
            lasOpp()
        }
    }

    override fun onPause() {
        super.onPause()
        hoved.removeCallbacks(tikk)
    }

    override fun last() {
        val r = runCatching { Lager.koder(this) }
        feil = r.isFailure
        koder = r.getOrNull()
        vis()
        hoved.removeCallbacks(tikk)
        hoved.post(tikk)
        val lenke = venter
        venter = null
        if (lenke != null && !feil) ta(Lenke.les(lenke))
    }

    override fun onActivityResult(kode: Int, resultat: Int, data: Intent?) {
        super.onActivityResult(kode, resultat, data)
        if (kode == SKANN && resultat == RESULT_OK) venter = data?.getStringExtra("lenke")
    }

    private fun oppdater() {
        val na = System.currentTimeMillis() / 1_000
        rader.forEach { (k, kode, tid) ->
            val t = k.kode(na)
            val delt = if (t.length == 6) "${t.take(3)} ${t.drop(3)}" else "${t.take(4)} ${t.drop(4)}"
            if (kode.text.toString() != delt) kode.text = delt
            tid.text = "${k.igjen(na)} s"
        }
    }

    private fun vis() {
        val ui = WaddleUi
        val k = this
        val alle = koder
        rader = emptyList()
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(if (alle == null) Deler.tittel(k, "Koder") else Deler.tittel(k, "Koder", "settings-cog", "Sikkerhetskopi") { startActivity(Intent(k, KopiActivity::class.java)) })
            if (alle == null) {
                if (feil) {
                    addView(ui.text(k, "Kodene kan ikke leses. Hent dem fra sikkerhetskopien."))
                    addView(ui.button(k, "Hent kopi", primary = true) { startActivity(Intent(k, KopiActivity::class.java)) })
                } else {
                    addView(ui.text(k, "Låst.", muted = true))
                    addView(ui.button(k, "Lås opp", primary = true) { lasOpp() })
                }
                return@apply
            }
            if (alle.isNotEmpty() && Lager.utdatert(k)) addView(ui.box(k).apply {
                addView(ui.text(k, if (Lager.harKopi(k)) "Sikkerhetskopien er ikke oppdatert." else "Du har ingen sikkerhetskopi. Mister du telefonen, mister du kodene.", bold = true))
                addView(ui.button(k, if (Lager.harKopi(k)) "Se kopien" else "Lag kopi", primary = true) { startActivity(Intent(k, KopiActivity::class.java)) })
            })
            val liste = ui.column(k, WaddleTokens.SPACE_3)
            if (alle.size > 6) addView(Deler.felt(k, "Søk").apply {
                setText(sok)
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(s: Editable) {
                        sok = s.toString()
                        fyll(liste, alle)
                    }
                })
            }) else sok = ""
            if (alle.isEmpty()) addView(ui.text(k, "Ingen koder ennå. Slå på innlogging i to trinn hos en tjeneste, og skann QR-koden den viser.", muted = true))
            addView(liste)
            fyll(liste, alle)
            addView(ui.row(k).apply {
                addView(ui.button(k, "Skann", primary = alle.isEmpty()) { startActivityForResult(Intent(k, SkannActivity::class.java), SKANN) }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(ui.button(k, "Skriv inn") { skrivInn() }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            })
        })
        Deler.tastatur(this)
    }

    private fun fyll(liste: LinearLayout, alle: List<Kode>) {
        val ui = WaddleUi
        val k = this
        liste.removeAllViews()
        rader = alle.filter { it.tjeneste.contains(sok.trim(), true) || it.konto.contains(sok.trim(), true) }
            .sortedWith(compareBy({ it.tjeneste.lowercase() }, { it.konto.lowercase() }))
            .map { kode ->
                val tall = ui.text(k, "", WaddleTokens.TEXT_XL, bold = true)
                val tid = ui.text(k, "", WaddleTokens.TEXT_SM, muted = true)
                liste.addView(ui.box(k).apply {
                    addView(ui.row(k).apply {
                        addView(ui.listRow(k, kode.tjeneste, kode.konto.ifEmpty { null }), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                        val side = ui.dp(k, WaddleTokens.SPACE_12)
                        val pad = ui.dp(k, WaddleTokens.SPACE_3)
                        addView(ui.icon(k, "more-vertical").apply {
                            layoutParams = LinearLayout.LayoutParams(side, side)
                            setPadding(pad, pad, pad, pad)
                            contentDescription = "Endre ${kode.tjeneste}"
                            Deler.klikkbar(this) { meny(kode) }
                        })
                    })
                    addView(ui.row(k).apply {
                        addView(tall, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                        addView(tid)
                    })
                    Deler.klikkbar(this) { kopier(kode) }
                })
                Triple(kode, tall, tid)
            }
        if (rader.isEmpty() && alle.isNotEmpty()) liste.addView(ui.text(k, "Ingen treff.", muted = true))
        oppdater()
    }

    private fun kopier(kode: Kode) {
        val klipp = ClipData.newPlainText("Kode", kode.kode(System.currentTimeMillis() / 1_000))
        klipp.description.extras = PersistableBundle().apply {
            putBoolean(if (Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE", true)
        }
        getSystemService(ClipboardManager::class.java).setPrimaryClip(klipp)
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, "Kopiert", Toast.LENGTH_SHORT).show()
    }

    private fun lagre(ny: List<Kode>) {
        if (runCatching { Lager.lagre(this, ny) }.isFailure) {
            beskjed("Fikk ikke lagret. Ingenting er endret.")
            return
        }
        koder = ny
        vis()
        if (Lager.harKopi(this)) Lager.kopier(this) { if (!isDestroyed && koder != null) vis() }
    }

    private fun beskjed(tekst: String) {
        dialog(AlertDialog.Builder(this).setMessage(tekst).setPositiveButton("OK", null))
    }

    private fun dialog(b: AlertDialog.Builder) = b.create().apply {
        window?.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
        show()
    }

    private fun ta(inn: Import) {
        val gamle = koder ?: return
        val nye = Kode.slaSammen(gamle, inn.koder).drop(gamle.size)
        if (nye.isEmpty()) {
            beskjed(if (inn.koder.isEmpty()) "Koden kan ikke brukes. Koder støtter bare koder som skifter med klokka." else "Koden ligger her alt.")
            return
        }
        val hoppet = if (inn.hoppetOver > 0) "\n\n${inn.hoppetOver} kan ikke brukes her og blir ikke med." else ""
        dialog(
            AlertDialog.Builder(this)
                .setTitle(if (nye.size == 1) "Legg til kode?" else "Legg til ${nye.size} koder?")
                .setMessage(nye.joinToString("\n") { listOf(it.tjeneste, it.konto).filter { t -> t.isNotEmpty() }.joinToString(", ") } + hoppet)
                .setPositiveButton("Legg til") { _, _ -> koder?.let { lagre(Kode.slaSammen(it, nye)) } }
                .setNegativeButton("Avbryt", null)
        )
    }

    private fun skjema(vararg felt: EditText): View = WaddleUi.column(this).apply {
        val pad = WaddleUi.dp(this@MainActivity, WaddleTokens.SPACE_4)
        setPadding(pad, pad, pad, 0)
        felt.forEach { addView(it) }
    }

    private fun skrivInn() {
        val tjeneste = Deler.felt(this, "Tjeneste")
        val konto = Deler.felt(this, "Konto").apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS }
        val nokkel = Deler.felt(this, "Nøkkel fra tjenesten").apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS }
        dialog(
            AlertDialog.Builder(this)
                .setTitle("Skriv inn kode")
                .setView(skjema(tjeneste, konto, nokkel))
                .setPositiveButton("Legg til") { _, _ ->
                    val n = nokkel.text.toString().trim()
                    val data = Base32.les(n)
                    when {
                        Lenke.gjelder(n) -> ta(Lenke.les(n))
                        data == null -> beskjed("Nøkkelen er ikke gyldig. Den har bare bokstavene A til Z og tallene 2 til 7.")
                        else -> ta(Import(listOf(Kode(tjeneste.text.toString().trim().ifEmpty { "Uten navn" }, konto.text.toString().trim(), data)), 0))
                    }
                }
                .setNegativeButton("Avbryt", null)
        )
    }

    private fun meny(kode: Kode) {
        dialog(
            AlertDialog.Builder(this)
                .setTitle(kode.tjeneste)
                .setItems(arrayOf("Gi nytt navn", "Slett")) { _, i -> if (i == 0) nyttNavn(kode) else slett(kode) }
        )
    }

    private fun nyttNavn(kode: Kode) {
        val tjeneste = Deler.felt(this, "Tjeneste").apply { setText(kode.tjeneste) }
        val konto = Deler.felt(this, "Konto").apply { setText(kode.konto) }
        dialog(
            AlertDialog.Builder(this)
                .setTitle("Gi nytt navn")
                .setView(skjema(tjeneste, konto))
                .setPositiveButton("Lagre") { _, _ ->
                    val ny = kode.medNavn(tjeneste.text.toString().trim().ifEmpty { kode.tjeneste }, konto.text.toString().trim())
                    koder?.let { alle -> lagre(alle.map { if (it === kode) ny else it }) }
                }
                .setNegativeButton("Avbryt", null)
        )
    }

    private fun slett(kode: Kode) {
        dialog(
            AlertDialog.Builder(this)
                .setTitle("Slett ${kode.tjeneste}?")
                .setMessage("Slå av innlogging i to trinn hos ${kode.tjeneste} først. Ellers kan du bli låst ute.")
                .setPositiveButton("Slett") { _, _ -> koder?.let { alle -> lagre(alle.filter { it !== kode }) } }
                .setNegativeButton("Avbryt", null)
        )
    }

    private companion object {
        const val SKANN = 1
    }
}
