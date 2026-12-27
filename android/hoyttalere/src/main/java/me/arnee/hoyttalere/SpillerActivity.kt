package me.arnee.hoyttalere

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class SpillerActivity : Side() {
    private val adresse by lazy { intent.getStringExtra("adresse").orEmpty() }
    private val hoved = Handler(Looper.getMainLooper())
    private var forvalg: List<Valg>? = null
    private var innganger: List<Valg>? = null
    private var bildesti: String? = null
    private var bilde: Bitmap? = null
    private var tid: TextView? = null
    private var linje: SeekBar? = null
    private val tikk = object : Runnable {
        override fun run() {
            Okt.spiller(adresse)?.let { s ->
                val sek = s.sekunder()
                tid?.text = klokke(sek, s.status?.lengde ?: 0)
                linje?.takeIf { !it.isPressed }?.progress = sek
            }
            hoved.postDelayed(this, 1_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hentValg()
    }

    override fun onStart() {
        super.onStart()
        hoved.post(tikk)
    }

    override fun onStop() {
        super.onStop()
        hoved.removeCallbacks(tikk)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent) = volumtast(Okt.spiller(adresse), keyCode) || super.onKeyDown(keyCode, event)

    private fun hentValg() {
        Okt.hent({ Merke.av(adresse).forvalg(adresse) }) {
            forvalg = it
            vis()
        }
        Okt.hent({ Merke.av(adresse).innganger(adresse) }) {
            innganger = it
            vis()
        }
    }

    private fun hentBilde(sti: String?) {
        if (sti == bildesti) return
        bildesti = sti
        if (sti == null || !sti.startsWith("/")) {
            bilde = null
            return
        }
        Okt.hent({
            val data = Bluos.hent(adresse, sti, ventetid = 10_000)
            val mal = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, mal)
            BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply {
                inSampleSize = maxOf(1, minOf(mal.outWidth, mal.outHeight) / 500)
            })
        }) {
            if (sti == bildesti) {
                bilde = it
                vis()
            }
        }
    }

    private fun klokke(sek: Int, lengde: Int): String {
        fun t(s: Int) = "%d:%02d".format(s / 60, s % 60)
        return if (lengde > 0) "${t(sek)} / ${t(lengde)}" else t(sek)
    }

    override fun modell(): Any? {
        val s = Okt.spiller(adresse) ?: return Okt.soker
        return listOf(
            Okt.melding, s.synk, s.volum, s.dempet, s.status?.copy(etag = "", sekunder = 0, volum = 0),
            forvalg, innganger, bilde, Okt.alle().map { listOf(it.adresse, it.navn, it.synk?.leder) },
        )
    }

    override fun innhold(): View {
        val ui = WaddleUi
        val k = this
        val s = Okt.spiller(adresse)
        val status = s?.status
        val synk = s?.synk
        tid = null
        linje = null
        return ui.column(k, WaddleTokens.SPACE_6).apply {
            addView(Deler.tittel(k, s?.navn ?: "Høyttaler"))
            if (s == null || status == null || synk == null) {
                addView(ui.text(k, if (Okt.soker) "Kobler til …" else "Høyttaleren svarer ikke.", muted = true))
                return@apply
            }
            if (Okt.melding.isNotEmpty()) addView(ui.text(k, Okt.melding))
            val leder = synk.leder
            if (leder != null) {
                addView(ui.text(k, "Følger ${Okt.spiller(leder)?.navn ?: "en gruppe"}. Musikken styres derfra.", muted = true))
                if (s.volum >= 0) addView(volum(s))
                addView(ui.button(k, "Ta ut av gruppa") {
                    Okt.gjor(s) { s.merke.fjern(leder, s.adresse) }
                })
                return@apply
            }
            hentBilde(status.bilde)
            addView(spiller(s, status))
            addView(grupper(s))
            liste(if (s.merke == Sonos) "Favoritter" else "Forvalg", forvalg, s)
            liste("Innganger", innganger, s)
            addView(ui.text(k, synk.modell, WaddleTokens.TEXT_SM, muted = true))
        }
    }

    private fun synlig(v: View, synlig: Boolean) = v.apply { visibility = if (synlig) View.VISIBLE else View.INVISIBLE }

    private fun spiller(s: Spiller, status: Status) = WaddleUi.box(this).apply {
        val ui = WaddleUi
        val k = this@SpillerActivity
        val side = ui.dp(k, 240)
        addView(FrameLayout(k).apply {
            val b = bilde
            addView(if (b != null) ImageView(k).apply { setImageBitmap(b) } else ui.icon(k, "music", 48, ui.palette(k).border), FrameLayout.LayoutParams(if (b != null) side else ui.dp(k, 48), if (b != null) side else ui.dp(k, 48), Gravity.CENTER))
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, side))
        val linjer = status.linjer.ifEmpty { listOf("Spiller ikke") }
        repeat(3) { i ->
            addView(ui.text(k, linjer.getOrElse(i) { " " }, if (i == 0) WaddleTokens.TEXT_LG else WaddleTokens.TEXT_BASE, bold = i == 0, muted = i > 0).apply {
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
            })
        }
        val harLengde = status.lengde > 0
        addView(synlig(glider(maxOf(1, status.lengde), s.sekunder(), "Spol", { tid?.text = klokke(it, status.lengde) }) { sek ->
            Okt.gjor(s) { s.merke.spol(s.adresse, sek) }
        }.also {
            it.isEnabled = status.kanSpole
            linje = it
        }, harLengde))
        addView(synlig(ui.text(k, klokke(s.sekunder(), status.lengde), WaddleTokens.TEXT_SM, muted = true).also { tid = it }, harLengde))
        addView(ui.row(k, WaddleTokens.SPACE_4).apply {
            gravity = Gravity.CENTER
            addView(synlig(knapp(k, "chevron-left", "Forrige") { Okt.gjor(s) { s.merke.hopp(s.adresse, status.forrige!!) } }, status.forrige != null))
            addView(knapp(k, if (status.spiller) "pause" else "play", if (status.spiller) "Pause" else "Spill", 48) {
                Okt.gjor(s) { if (status.spiller) s.merke.pause(s.adresse) else s.merke.spill(s.adresse) }
            })
            addView(synlig(knapp(k, "chevron-right", "Neste") { Okt.gjor(s) { s.merke.hopp(s.adresse, status.neste!!) } }, status.neste != null))
        })
        if (s.volum >= 0) addView(volum(s))
        addView(ui.divider(k))
        addView(Deler.verdi(k, "Bland", if (!status.kanBlande) "Ikke her" else if (status.stokk) "På" else "Av", if (!status.kanBlande) null else {
            { Okt.gjor(s) { s.merke.stokk(s.adresse, status, !status.stokk) } }
        }))
        addView(Deler.verdi(k, "Gjenta", if (!status.kanBlande) "Ikke her" else listOf("Køen", "Sporet").getOrElse(status.gjenta) { "Av" }, if (!status.kanBlande) null else {
            {
                val neste = mapOf(2 to 0, 0 to 1)[status.gjenta] ?: 2
                Okt.gjor(s) { s.merke.gjenta(s.adresse, status, neste) }
            }
        }))
        addView(Deler.verdi(k, "Slå av etter", if (status.soving > 0) "${status.soving} min" else "Av") {
            Okt.gjor(s) { s.merke.sov(s.adresse, status) }
        })
    }

    private fun grupper(s: Spiller): View {
        val ui = WaddleUi
        val k = this
        val andre = Okt.alle().filter { it.adresse != s.adresse && it.merke == s.merke }
        if (andre.isEmpty()) return View(k).apply { visibility = View.GONE }
        return ui.box(k).apply {
            addView(ui.text(k, "Spill også på", WaddleTokens.TEXT_LG, bold = true))
            andre.forEach { a ->
                val med = a.synk?.leder == s.adresse
                addView(Deler.klikkbar(ui.listRow(k, a.navn, if (med) "Med i gruppa" else null, if (med) "check" else "plus")) {
                    Okt.gruppe(s, a, !med)
                })
            }
        }
    }

    private fun LinearLayout.liste(tittel: String, valg: List<Valg>?, s: Spiller) {
        if (valg.isNullOrEmpty()) return
        val ui = WaddleUi
        val k = this@SpillerActivity
        addView(ui.box(k).apply {
            addView(ui.text(k, tittel, WaddleTokens.TEXT_LG, bold = true))
            valg.forEach { v ->
                addView(Deler.klikkbar(ui.listRow(k, v.navn, iconName = "play")) {
                    Okt.gjor(s) { s.merke.velg(s.adresse, v) }
                })
            }
        })
    }
}
