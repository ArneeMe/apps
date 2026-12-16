package me.arnee.chat

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class SamtaleActivity : Side() {
    private val handler = Handler(Looper.getMainLooper())
    private var s: Samtale? = null
    private lateinit var side: ScrollView
    private lateinit var innhold: LinearLayout
    private lateinit var tittel: TextView
    private lateinit var historie: Historiefelt
    private lateinit var felt: EditText
    private lateinit var send: Button
    private lateinit var neste: EditText
    private lateinit var lengde: Button
    private lateinit var notatKnapp: Button
    private lateinit var info: Button
    private lateinit var trackerBoks: LinearLayout
    private lateinit var tracker: EditText
    private lateinit var fritekst: EditText
    private lateinit var status: TextView
    private var skriver = false
    private var stopp = false
    private var jobb = false
    @Volatile private var aktiv: java.net.HttpURLConnection? = null
    @Volatile private var bak: java.net.HttpURLConnection? = null
    private var avbrutt = false
    private var nyttForsok = false
    private var sisteStart = -1
    private var programmert = false
    private var hode = ""
    @Volatile private var minner: MutableMap<String, FloatArray>? = null
    private var minnes = false
    private var utenMinner = false
    private lateinit var tidligere: Button
    private val lagre = Runnable { lagreNa() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = WaddleUi
        val k = this
        innhold = ui.column(k, WaddleTokens.SPACE_3)
        innhold.addView(ui.text(k, "Henter samtalen", muted = true))
        side = rulle(innhold)
        side(side)
        val id = intent.getStringExtra("id").orEmpty()
        Thread {
            val lest = Lager.les(this, id)
            val m = Lager.lesMinner(this, id)
            runOnUiThread {
                if (lest == null) return@runOnUiThread finish()
                s = lest
                minner = m
                bygg(lest)
                minnes()
                if (Lager.oppsummert(this, lest) >= 0) oppsummer() else if (Lager.bygg(this, lest)) noter(true) else varm()
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        val n = s ?: return
        if (skriver || jobb) return
        Thread {
            val lest = Lager.les(this, n.id) ?: return@Thread
            runOnUiThread {
                if (skriver || jobb) return@runOnUiThread
                s = lest
                tittel.text = lest.tittel
                if (Lager.oppsummert(this, lest) >= 0) oppsummer() else if (Lager.bygg(this, lest)) noter(true)
            }
        }.start()
    }

    override fun onPause() {
        super.onPause()
        if (s != null) lagreNa()
    }

    private val endret = object : TextWatcher {
        override fun beforeTextChanged(t: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(t: CharSequence?, start: Int, before: Int, count: Int) {}
        override fun afterTextChanged(e: Editable?) {
            if (programmert) return
            handler.removeCallbacks(lagre)
            handler.postDelayed(lagre, 1500)
        }
    }

    private fun synk() {
        val n = s ?: return
        val vist = historie.text.toString()
        n.tekst = when {
            hode.isEmpty() -> vist
            vist.isBlank() -> hode
            else -> hode + "\n\n" + vist
        }
        n.sett("storyArcInstruction", neste.text.toString())
        if (n.tracker || n.felt("currentTrackedInfo").isNotEmpty() || tracker.text.isNotEmpty()) n.sett("currentTrackedInfo", tracker.text.toString())
        val mine = fritekst.text.toString()
        val fane = n.faner().firstOrNull { it.tekst("title") == MINE }
        if (fane != null) n.settInnhold(fane, MINE, mine) else if (mine.isNotBlank()) n.settInnhold(n.nyFane(MINE), MINE, mine)
    }

    private fun lagreNa() {
        val n = s ?: return
        handler.removeCallbacks(lagre)
        synk()
        Lager.lagreSenere(this, n)
    }

    private fun bred() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

    private fun fyll() = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

    private fun ikon(navn: String, beskrivelse: String, trykk: () -> Unit) = WaddleUi.icon(this, navn).apply {
        val side = WaddleUi.dp(this@SamtaleActivity, WaddleTokens.SPACE_12)
        val pad = WaddleUi.dp(this@SamtaleActivity, WaddleTokens.SPACE_3)
        layoutParams = LinearLayout.LayoutParams(side, side)
        setPadding(pad, pad, pad, pad)
        contentDescription = beskrivelse
        isClickable = true
        setOnClickListener { trykk() }
    }

    private fun bygg(n: Samtale) {
        val ui = WaddleUi
        val k = this
        innhold.removeAllViews()
        tittel = ui.text(k, n.tittel, WaddleTokens.TEXT_LG, bold = true).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setOnClickListener { apneOppsett() }
        }
        innhold.addView(ui.row(k, WaddleTokens.SPACE_1).apply {
            addView(tittel, fyll())
            addView(ikon("pencil", "Oppsett") { apneOppsett() })
            addView(ikon("notes", "Notater") {
                lagreNa()
                startActivity(Intent(k, NotaterActivity::class.java).putExtra("id", n.id))
            })
            addView(ikon("upload", "Eksporter") { eksporter() })
        })
        historie = Historiefelt(k).apply {
            val p = ui.palette(k)
            val pad = ui.dp(k, WaddleTokens.SPACE_3)
            hint = "Historien kommer her"
            typeface = ui.font(k)
            setTextColor(p.text)
            setHintTextColor(p.muted)
            setPadding(pad, pad, pad, pad)
            background = ui.outline(k, p.surface, p.border)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            gravity = Gravity.TOP
            isFocusable = false
            isFocusableInTouchMode = false
            isVerticalScrollBarEnabled = true
            setHorizontallyScrolling(false)
            addTextChangedListener(endret)
            val trykk = android.view.GestureDetector(k, object : android.view.GestureDetector.SimpleOnGestureListener() {
                override fun onSingleTapUp(e: MotionEvent): Boolean {
                    redigerVed(e.x, e.y)
                    return false
                }
            })
            setOnTouchListener { v, e ->
                v.parent.requestDisallowInterceptTouchEvent(e.action != MotionEvent.ACTION_UP && e.action != MotionEvent.ACTION_CANCEL)
                trykk.onTouchEvent(e)
                false
            }
            setOnFocusChangeListener { _, fokus ->
                if (!fokus) {
                    isFocusable = false
                    isFocusableInTouchMode = false
                    lagreNa()
                }
            }
        }
        tidligere = ui.button(k, "Vis tidligere") { visTidligere() }
        innhold.addView(tidligere, bred())
        innhold.addView(historie, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, resources.displayMetrics.heightPixels * 11 / 20))
        settHistorie(n.tekst)
        status = ui.text(k, "", WaddleTokens.TEXT_SM, muted = true)
        innhold.addView(status)
        innhold.addView(ui.row(k).apply {
            addView(ui.button(k, "Prøv igjen") { provIgjen() }, fyll())
            addView(ui.button(k, "Slett siste") { slettSiste() }, fyll())
        })
        felt = Deler.felt(k, "Skriv …", true).apply {
            maxLines = 5
            contentDescription = "Melding"
        }
        innhold.addView(felt)
        send = ui.button(k, "Send", primary = true) { if (skriver) stopp() else send() }.apply {
            minHeight = ui.dp(k, WaddleTokens.SPACE_12 + WaddleTokens.SPACE_4)
            textSize = WaddleTokens.TEXT_LG
        }
        innhold.addView(send, bred())
        under[felt] = send
        felt.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(t: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(t: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(e: Editable?) {
                if (felt.hasFocus()) felt.post { visFokus(side) }
            }
        })
        neste = Deler.felt(k, "Neste viktige hendelse. Tøm feltet etterpå.").apply {
            setText(n.felt("storyArcInstruction"))
            addTextChangedListener(endret)
        }
        innhold.addView(neste)
        notatKnapp = ui.button(k, "") {
            Lager.settNotater(k, n, !Lager.notater(k, n))
            visModus()
        }
        innhold.addView(notatKnapp, bred())
        lengde = ui.button(k, "") { byttLengde() }
        info = ui.button(k, "") {
            n.settTracker(!n.tracker)
            visTracker()
            lagreNa()
        }
        innhold.addView(ui.row(k).apply {
            addView(lengde, fyll())
            addView(info, fyll())
        })
        tracker = Deler.felt(k, "Det modellen alltid skal huske: navn, ting du har, mål …", true).apply {
            setText(n.felt("currentTrackedInfo"))
            minLines = 4
            addTextChangedListener(endret)
        }
        trackerBoks = ui.column(k, WaddleTokens.SPACE_2).apply {
            addView(tracker)
            addView(ui.button(k, "Lag mal") { lagMal() }, bred())
        }
        innhold.addView(trackerBoks)
        fritekst = Deler.felt(k, "Mine notater: det du vil at modellen alltid skal vite. Appen endrer aldri dette.", true).apply {
            setText(n.faner().firstOrNull { it.tekst("title") == MINE }?.tekst("content").orEmpty())
            minLines = 3
            addTextChangedListener(endret)
        }
        innhold.addView(fritekst)
        if (Lager.adresse(k).isEmpty() || Lager.modell(k).isEmpty()) status.text = "Koble til PC-en under Innstillinger først."
        val storrelse = Lager.tekst(k)
        listOf(historie, felt, neste, tracker, fritekst).forEach { it.textSize = storrelse }
        visModus()
        visTracker()
        nederst()
    }

    private val VIS = 16_000

    private fun settHistorie(tekst: String) {
        val kutt = if (tekst.length <= VIS) -1 else tekst.indexOf("\n\n", tekst.length - VIS)
        hode = if (kutt < 0) "" else tekst.substring(0, kutt)
        val vist = if (kutt < 0) tekst else tekst.substring(kutt + 2)
        programmert = true
        historie.setText(formater(vist), TextView.BufferType.EDITABLE)
        programmert = false
        tidligere.visibility = if (hode.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun visTidligere() {
        if (hode.isEmpty() || skriver) return
        val kutt = if (hode.length <= VIS) -1 else hode.indexOf("\n\n", hode.length - VIS)
        val bit = if (kutt < 0) hode else hode.substring(kutt + 2)
        hode = if (kutt < 0) "" else hode.substring(0, kutt)
        val ny = formater(bit + if (historie.text.isEmpty()) "" else "\n\n")
        programmert = true
        historie.text.insert(0, ny)
        programmert = false
        sisteStart = if (sisteStart >= 0) sisteStart + ny.length else -1
        tidligere.visibility = if (hode.isEmpty()) View.GONE else View.VISIBLE
        historie.post { historie.scrollTo(0, 0) }
    }

    private fun redigerVed(x: Float, y: Float) {
        if (historie.isFocusable) return
        historie.isFocusable = true
        historie.isFocusableInTouchMode = true
        historie.requestFocus()
        val plass = historie.getOffsetForPosition(x, y)
        if (plass >= 0) historie.setSelection(plass)
        getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(historie, 0)
    }

    private fun apneOppsett() {
        val n = s ?: return
        lagreNa()
        startActivity(Intent(this, OppsettActivity::class.java).putExtra("id", n.id))
    }

    private fun visLengde() {
        val n = s ?: return
        lengde.text = "Lengde: " + when (Lager.lengde(this, n)) {
            "kort" -> "kort"
            "middels" -> "middels"
            "lang" -> "lang"
            else -> "fri"
        }
    }

    private fun byttLengde() {
        val n = s ?: return
        val neste = when (Lager.lengde(this, n)) {
            "kort" -> "middels"
            "middels" -> "lang"
            "lang" -> ""
            else -> "kort"
        }
        Lager.settLengde(this, n, neste)
        visLengde()
    }

    private fun visModus() {
        val n = s ?: return
        val pa = Lager.notater(this, n)
        notatKnapp.text = if (pa) "Notater: på" else "Notater: av (vanlig chat)"
        neste.visibility = if (pa) View.VISIBLE else View.GONE
        visLengde()
    }

    private fun visTracker() {
        val n = s ?: return
        info.text = if (n.tracker) "Info: på" else "Info: av"
        trackerBoks.visibility = if (n.tracker) View.VISIBLE else View.GONE
    }

    private fun formater(tekst: CharSequence): SpannableStringBuilder {
        val b = SpannableStringBuilder(tekst)
        merk(b, 0)
        return b
    }

    private fun merk(b: Spannable, fra: Int) {
        val p = WaddleUi.palette(this)
        val replikk = android.graphics.Color.rgb(
            (Color.red(p.text) + Color.red(p.accent)) / 2,
            (Color.green(p.text) + Color.green(p.accent)) / 2,
            (Color.blue(p.text) + Color.blue(p.accent)) / 2,
        )
        val tekst = b.toString()
        var i = maxOf(0, tekst.lastIndexOf("\n\n", fra).let { if (it < 0) 0 else it })
        while (i < tekst.length) {
            val start = if (tekst.startsWith("\n\n", i)) i + 2 else i
            val slutt = tekst.indexOf("\n\n", start).let { if (it < 0) tekst.length else it }
            if (start < slutt) {
                val del = tekst.substring(start, slutt)
                when {
                    del.startsWith("> ") -> {
                        b.setSpan(ForegroundColorSpan(p.accent), start, slutt, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        b.setSpan(StyleSpan(Typeface.BOLD), start, slutt, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    del.trim() == Samtale.PLASS -> {
                        b.setSpan(ForegroundColorSpan(Color.TRANSPARENT), start, slutt, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        b.setSpan(AbsoluteSizeSpan(1), start, slutt, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    else -> Regex("[\"“«][^\"”»\n]{1,800}[\"”»]").findAll(del).forEach { m ->
                        b.setSpan(StyleSpan(Typeface.ITALIC), start + m.range.first, start + m.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        b.setSpan(ForegroundColorSpan(replikk), start + m.range.first, start + m.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
            }
            i = slutt
            if (slutt == tekst.length) break
        }
    }

    private fun nederst() = historie.post {
        val l = historie.layout ?: return@post
        historie.scrollTo(0, maxOf(0, l.height + historie.paddingTop + historie.paddingBottom - historie.height))
    }

    private fun legg(tekst: String) {
        programmert = true
        historie.text.append(tekst)
        programmert = false
    }

    private fun stopp() {
        stopp = true
        status.text = "Stopper …"
        val c = aktiv
        Thread { runCatching { c?.disconnect() } }.start()
    }

    private fun avbrytBakgrunn() {
        if (!jobb && bak == null) return
        avbrutt = true
        jobb = false
        val c = bak
        bak = null
        Thread { runCatching { c?.disconnect() } }.start()
    }

    private fun send() {
        val n = s ?: return
        val tekst = felt.text.toString().trim().replace("\n\n", "\n")
        felt.setText("")
        if (tekst.isNotEmpty()) {
            val fra = historie.text.length
            legg((if (historie.text.isBlank()) "" else "\n\n") + "> " + tekst)
            merk(historie.text, fra)
            nederst()
        }
        synk()
        skriv(n)
    }

    private fun provIgjen() {
        val n = s ?: return
        if (skriver) return
        synk()
        val t = historie.text
        if (sisteStart in 0..t.length) {
            programmert = true
            t.delete(sisteStart, t.length)
            programmert = false
        } else {
            if (n.utenSisteSvar() == null) return
            settHistorie(n.tekst)
        }
        sisteStart = -1
        synk()
        nyttForsok = true
        skriv(n)
        nyttForsok = false
    }

    private fun slettSiste() {
        if (skriver) return
        if (historie.text.isBlank() && hode.isNotEmpty()) visTidligere()
        val t = historie.text
        val tekst = t.toString().trimEnd()
        val i = tekst.lastIndexOf("\n\n")
        programmert = true
        t.delete(if (i < 0) 0 else i, t.length)
        programmert = false
        sisteStart = -1
        lagreNa()
        nederst()
    }

    private fun skriv(n: Samtale) {
        val adresse = Lager.adresse(this)
        val modell = Lager.modell(this)
        if (adresse.isEmpty() || modell.isEmpty()) {
            status.text = "Koble til PC-en under Innstillinger først."
            return
        }
        avbrytBakgrunn()
        val varme = if (nyttForsok) 0.9 else 0.65
        val notater = Lager.notater(this, n)
        val lengdeValg = Lager.lengde(this, n)
        val instruks = Lager.instruks(this)
        skriver = true
        stopp = false
        send.text = "Stopp"
        status.text = "Tenker …"
        historie.stille = true
        val start = historie.text.length
        var forste = true
        val venter = StringBuilder()
        var planlagt = false
        val tom = Runnable {
            planlagt = false
            if (venter.isEmpty()) return@Runnable
            status.text = "Skriver …"
            if (forste) {
                forste = false
                if (historie.text.isNotBlank()) legg("\n\n")
                sisteStart = start
            }
            val bit = venter.toString()
            venter.setLength(0)
            legg(if (historie.text.endsWith("\n\n")) bit.trimStart() else bit)
            nederst()
        }
        val kort = Lager.lengde(this, n) == "kort" && Lager.notater(this, n)
        val svar = StringBuilder()
        var vist = 0
        Thread {
            val r = runCatching {
                val meldinger = Motor.meldinger(n, notater, lengdeValg, instruks, if (notater) finn(n, adresse) else emptyList())
                Ollama.skriv(adresse, modell, meldinger, { stopp }, when (Lager.lengde(this, n)) { "kort" -> 350; "middels" -> 700; "lang" -> 1400; else -> 1500 } + (if (notater) 200 else 0), { aktiv = it }, varme) { raa ->
                    if (stopp) return@skriv
                    svar.append(raa)
                    val synlig = Motor.utenPlan(svar.toString())
                    var slutt = synlig.length
                    if (kort) {
                        val (s, ferdig) = Motor.kortSlutt(synlig)
                        slutt = s
                        if (ferdig) stopp = true
                    }
                    val bit = if (slutt > vist) synlig.substring(vist, slutt).let { if (kort) it.replace(Regex("\n{2,}"), "\n") else it } else ""
                    vist = maxOf(vist, slutt)
                    if (bit.isNotEmpty()) runOnUiThread {
                        venter.append(bit)
                        if (!planlagt) {
                            planlagt = true
                            handler.postDelayed(tom, 120)
                        }
                    }
                }
                if (vist == 0 && svar.isNotBlank()) {
                    val rest = svar.toString().trim().replace(Regex("(?is)^<plan>.*?(</plan>|\n\n)"), "").trim()
                    runOnUiThread { venter.append(rest) }
                }
            }
            aktiv = null
            runOnUiThread {
                handler.removeCallbacks(tom)
                tom.run()
                skriver = false
                send.text = "Send"
                historie.stille = false
                val t = historie.text
                val slutt = t.toString().trimEnd().length
                if (slutt < t.length) {
                    programmert = true
                    t.delete(slutt, t.length)
                    programmert = false
                }
                if (sisteStart >= 0) merk(t, sisteStart)
                lagreNa()
                if (isDestroyed) return@runOnUiThread
                nederst()
                r.onSuccess {
                    status.text = ""
                    if (Lager.oppsummert(this, n) >= 0) oppsummer() else noter(Lager.bygg(this, n))
                    minnes()
                }
                r.onFailure { status.text = if (stopp) "Stoppet." else "Fikk ikke svar fra PC-en: ${it.message ?: it.javaClass.simpleName}. Trykk Prøv igjen." }
            }
        }.start()
    }

    private fun bakgrunn(tekst: String, meldinger: List<Melding>, ferdig: (String) -> Unit) {
        val adresse = Lager.adresse(this)
        val modell = Lager.modell(this)
        if (adresse.isEmpty() || modell.isEmpty()) return
        if (skriver) return
        jobb = true
        avbrutt = false
        status.text = tekst
        Thread {
            val r = runCatching { Ollama.skriv(adresse, modell, meldinger, tilkobling = { bak = it }) {} }
            bak = null
            runOnUiThread {
                if (status.text == tekst) status.text = ""
                if (avbrutt) return@runOnUiThread
                jobb = false
                if (isDestroyed) return@runOnUiThread
                r.onSuccess(ferdig)
                r.onFailure { if (!skriver) status.text = "Fikk ikke kontakt med PC-en i bakgrunnen: ${it.message ?: ""}" }
                if (!jobb) varm()
            }
        }.start()
    }

    private fun varm() {
        val n = s ?: return
        if (skriver || jobb) return
        val adresse = Lager.adresse(this)
        val modell = Lager.modell(this)
        if (adresse.isEmpty() || modell.isEmpty()) return
        synk()
        val meldinger = if (Lager.notater(this, n)) Motor.varmMeldinger(n, Lager.instruks(this)) else Motor.vanlig(n, Lager.lengde(this, n)).dropLast(1) + Melding("user", "(Wait.)")
        Thread {
            runCatching { Ollama.skriv(adresse, modell, meldinger, maks = 1, tilkobling = { bak = it }) {} }
            bak = null
        }.start()
    }

    private fun oppsummer() {
        val n = s ?: return
        if (jobb) return
        synk()
        val nr = Lager.oppsummert(this, n)
        val biter = n.biter(Motor.STATUSBIT)
        if (nr < 0 || nr >= biter.size) {
            Lager.settOppsummert(this, n, -1)
            return varm()
        }
        val sammendrag = if (nr == 0) "" else n.notat(Samtale.STATUS).trim()
        bakgrunn("Oppsummerer historien (del ${nr + 1} av ${biter.size}) …", Motor.statusMeldinger(sammendrag, biter[nr], nr + 1, biter.size)) { svar ->
            val ny = Motor.rens(svar)
            if (ny.isNotEmpty()) {
                n.settNotat(Samtale.STATUS, ny)
                Lager.settOppsummert(this, n, nr + 1)
                lagreNa()
                if (nr + 1 < biter.size) oppsummer() else {
                    Lager.settOppsummert(this, n, -1)
                    status.text = "Historien er oppsummert. Se Status under Notater."
                }
            }
        }
    }

    private fun noter(alle: Boolean) {
        val n = s ?: return
        if (jobb) return
        if (!Lager.notater(this, n)) return
        synk()
        val notert = Lager.notert(this, n)
        val til = Motor.nesteNotat(n, notert, alle) ?: run {
            if (alle) Lager.settBygg(this, n, false)
            return sammenfatt()
        }
        val meldinger = Motor.notatMeldinger(n, notert, til)
        bakgrunn((if (alle) "Lager notater på nytt" else "Oppdaterer notater i bakgrunnen") + " (tur $til av ${n.turer}) …", meldinger) { svar ->
            val ok = Motor.lesNotater(n, svar)
            if (ok) {
                Lager.settNotert(this, n, til)
                lagreNa()
            }
            if (ok && alle && til < n.turer) noter(true) else {
                if (alle && til >= n.turer) Lager.settBygg(this, n, false)
                sammenfatt()
            }
        }
    }

    private fun sammenfatt() {
        val n = s ?: return
        if (jobb) return
        if (!Lager.notater(this, n)) return sporTracker()
        synk()
        val slaSammen = Motor.slaSammenMeldinger(n)
        if (slaSammen != null) return bakgrunn("Slår sammen gamle sammendrag …", slaSammen) { svar ->
            if (Motor.lesSlaSammen(n, svar)) {
                lagreNa()
                sammenfatt()
            } else sporTracker()
        }
        val (fra, til) = Motor.nesteSammendrag(n) ?: return sporTracker()
        bakgrunn("Lager sammendrag (tur $til av ${n.turer}) …", Motor.sammendragMeldinger(n, fra, til)) { svar ->
            val ny = Motor.rens(svar)
            if (ny.isEmpty()) return@bakgrunn sporTracker()
            Motor.settSammendrag(n, Motor.sammendrag(n) + Motor.Bit(fra + 1, til, ny))
            lagreNa()
            sammenfatt()
        }
    }

    private fun finn(n: Samtale, adresse: String): List<String> {
        val m = minner ?: return emptyList()
        if (m.isEmpty() || utenMinner || Motor.skjulte(n) == 0) return emptyList()
        val nylig = n.deler().filter { !it.skjult }.takeLast(2).joinToString("\n\n") { it.tekst }.takeLast(1_500)
        return runCatching { Motor.velg(n, m, Ollama.vektorer(adresse, MINNEMODELL, listOf("search_query: $nylig")).first()) }.getOrDefault(emptyList())
    }

    private fun minnes() {
        val n = s ?: return
        val m = minner ?: return
        if (minnes || utenMinner || !Lager.notater(this, n)) return
        val adresse = Lager.adresse(this)
        if (adresse.isEmpty()) return
        synk()
        val alle = Motor.passasjer(n).dropLast(2).map { it.second }
        val behold = alle.map { Motor.nokkel(it) }.toSet()
        val nye = alle.filter { Motor.nokkel(it) !in m }.distinct()
        if (nye.isEmpty() && behold.containsAll(m.keys)) return
        minnes = true
        val id = n.id
        Thread {
            val r = runCatching {
                for (bolk in nye.chunked(16)) {
                    if (isDestroyed) break
                    val v = Ollama.vektorer(adresse, MINNEMODELL, bolk.map { "search_document: $it" })
                    bolk.zip(v).forEach { (t, x) -> m[Motor.nokkel(t)] = x }
                }
            }
            m.keys.retainAll(behold)
            runCatching { Lager.lagreMinner(this, id, m) }
            runOnUiThread {
                minnes = false
                r.onFailure {
                    if (it.message.orEmpty().contains("not found")) {
                        utenMinner = true
                        if (status.text.isEmpty()) status.text = "Kjør «ollama pull $MINNEMODELL» på PC-en, så finner appen igjen gamle deler av historien."
                    }
                }
            }
        }.start()
    }

    private fun sporTracker() {
        val n = s ?: return
        if (jobb || !n.tracker || tracker.text.isBlank()) return
        synk()
        val for_ = tracker.text.toString()
        bakgrunn("Oppdaterer info i bakgrunnen …", Motor.trackerMeldinger(n)) { svar ->
            val ny = Motor.rens(svar)
            if (ny.isNotEmpty() && ny.length <= maxOf(for_.length * 5 / 4, 400) && tracker.text.toString() == for_) {
                tracker.setText(ny)
                lagreNa()
            }
        }
    }

    private fun lagMal() {
        val n = s ?: return
        if (jobb) return
        synk()
        bakgrunn("Lager mal …", Motor.malMeldinger(n)) { svar ->
            val ny = Motor.rens(svar)
            if (ny.isNotEmpty()) {
                tracker.setText(ny)
                lagreNa()
            }
        }
    }

    private fun eksporter() {
        val n = s ?: return
        lagreNa()
        val navn = n.tittel.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifEmpty { "samtale" }
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, "$navn.json"), 2)
    }

    @Deprecated("Activity API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        val n = s ?: return
        if (requestCode != 2 || resultCode != RESULT_OK) return
        synk()
        val tekst = n.eksport(Lager.notater(this, n))
        Thread {
            val r = runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(tekst.toByteArray()) } }
            runOnUiThread { Toast.makeText(this, if (r.isSuccess) "Eksportert." else "Kunne ikke lagre fila.", Toast.LENGTH_LONG).show() }
        }.start()
    }
}

class Historiefelt(k: android.content.Context) : EditText(k) {
    var stille = false

    override fun bringPointIntoView(offset: Int) = if (stille) false else super.bringPointIntoView(offset)

    override fun requestRectangleOnScreen(rectangle: android.graphics.Rect?, immediate: Boolean) = if (stille) false else super.requestRectangleOnScreen(rectangle, immediate)
}

private const val MINE = "Mine notater"
private const val MINNEMODELL = "nomic-embed-text"
