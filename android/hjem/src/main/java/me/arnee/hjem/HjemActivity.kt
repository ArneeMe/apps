package me.arnee.hjem

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.app.AlertDialog
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.UserHandle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

const val WIDGETVERT = 4711

class HjemActivity : Activity() {
    private class Avgang(val stopp: String, val linje: String, val mot: String, val avreise: Long, val sanntid: Boolean)
    private class Drag(val app: App, val ny: Boolean, var liste: List<String>, val full: Boolean, var sone: Int = 0)

    private val ko = Executors.newFixedThreadPool(2)
    private val lager by lazy { Lager(this) }
    private val vert by lazy { AppWidgetHost(applicationContext, WIDGETVERT) }
    private val ui = WaddleUi
    private var alle: List<App> = emptyList()
    private var hjem: List<String> = emptyList()
    private var varsel: List<Punkt> = emptyList()
    private var avganger: List<Avgang> = emptyList()
    private var spoling = 0
    private var dyp = 0f
    private var drag: Drag? = null
    private var himmelfarge = 0
    private var hentet = 0L
    private var sistAvgang = 0L
    private var trygg = false
    private var iTopp = 0
    private var iBunn = 0
    private var redigerer = false
    private var animasjon: ValueAnimator? = null

    private lateinit var rot: Rot
    private lateinit var scene: SceneFlate
    private lateinit var lag: LinearLayout
    private lateinit var klokke: TextView
    private lateinit var dato: TextView
    private lateinit var ver: TextView
    private lateinit var snor: Snor
    private lateinit var dokk: LinearLayout
    private lateinit var sokeknapp: View
    private lateinit var fugl: View
    private lateinit var tegneflate: TegneFlate
    private lateinit var boble: TextView
    private lateinit var modusKnapp: TextView
    private lateinit var innredKnapp: ImageView
    private lateinit var kant: KantFlate
    private lateinit var bokst: LinearLayout
    private lateinit var funn: LinearLayout
    private lateinit var tegnet: LinearLayout
    private lateinit var ring: FrameLayout
    private lateinit var hav: Hav
    private lateinit var havInnhold: LinearLayout
    private lateinit var opp: View
    private lateinit var finn: LinearLayout
    private lateinit var felt: EditText
    private lateinit var svar: TextView
    private lateinit var skjulKnapp: TextView
    private lateinit var fjern: LinearLayout
    private lateinit var skygge: ImageView
    private var treff: List<App> = emptyList()
    private val avgangskort = ArrayList<Pair<String, LinearLayout>>()

    private val pakker = object : LauncherApps.Callback() {
        override fun onPackageRemoved(p: String?, u: UserHandle?) = lastApper()
        override fun onPackageAdded(p: String?, u: UserHandle?) = lastApper()
        override fun onPackageChanged(p: String?, u: UserHandle?) = lastApper()
        override fun onPackagesAvailable(p: Array<out String>?, u: UserHandle?, r: Boolean) = lastApper()
        override fun onPackagesUnavailable(p: Array<out String>?, u: UserHandle?, r: Boolean) = lastApper()
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        applyOverrideConfiguration(Configuration().apply { uiMode = Configuration.UI_MODE_NIGHT_YES })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val forrige = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { lager.krasj() }
            forrige?.uncaughtException(t, e)
        }
        if (lager.ustabil()) return visTrygg()
        window.setDecorFitsSystemWindows(false)
        varsel = Met.lagret(this)
        bygg()
        getSystemService(LauncherApps::class.java).registerCallback(pakker)
        lastApper()
        settModus(lager.modus, true)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!trygg) getSystemService(LauncherApps::class.java).unregisterCallback(pakker)
        ko.shutdown()
    }

    override fun onStart() {
        super.onStart()
        if (trygg) return
        runCatching { vert.startListening() }
        fyllSnor()
        hentVaer()
        hentAvganger()
        if (alle.isNotEmpty()) fyllApper()
    }

    override fun onStop() {
        super.onStop()
        if (trygg) return
        runCatching { vert.stopListening() }
        lukkAlt()
        spoling = 0
    }

    override fun onResume() {
        super.onResume()
        if (!trygg) scene.start()
    }

    override fun onPause() {
        super.onPause()
        if (!trygg) scene.stopp()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (trygg) return
        lukkAlt(true)
        spoling = 0
        snor.smoothScrollTo(0, 0)
        vis()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!trygg) lukkAlt(true)
    }

    private fun lastApper() {
        if (ko.isShutdown) return
        ko.execute {
            val ny = runCatching { Apper.hent(this) }.getOrDefault(emptyList())
            runOnUiThread {
                if (isDestroyed || ny.isEmpty()) return@runOnUiThread
                alle = ny
                hjem = lager.hjem ?: Apper.forstegang(this, ny).also { lager.hjem = it }
                fyllApper()
            }
        }
    }

    private fun finnApp(n: String) = alle.firstOrNull { it.nokkel == n }
    private fun synlige() = lager.skjult.toSet().let { s -> alle.filter { it.nokkel !in s } }
    private fun naa() = System.currentTimeMillis() + spoling * 60_000L
    private fun time() = Instant.now().atZone(ZoneId.systemDefault()).hour

    private fun apne(a: App, fra: View?) {
        lager.apnet(a.nokkel, time())
        val r = fra?.let { v -> IntArray(2).also { v.getLocationOnScreen(it) }.let { android.graphics.Rect(it[0], it[1], it[0] + v.width, it[1] + v.height) } }
        val valg = fra?.let { ActivityOptions.makeClipRevealAnimation(it, 0, 0, it.width, it.height).toBundle() }
        runCatching { getSystemService(LauncherApps::class.java).startMainActivity(a.komponent, a.bruker, r, valg) }.onFailure { si("Fikk ikke åpnet ${a.navn}.") }
    }

    private fun tekst(t: String, storrelse: Float = WaddleTokens.TEXT_BASE, fet: Boolean = false) = ui.text(this, t, storrelse, fet)

    private fun bred() = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)

    private fun ramme(b: Int = MATCH_PARENT, h: Int = WRAP_CONTENT, g: Int = Gravity.TOP or Gravity.START) = FrameLayout.LayoutParams(b, h, g)

    private fun plate(v: View) = v.apply { background = ui.outline(this@HjemActivity, WaddleTokens.Dark.BG, Farger.PLATEKANT) }

    private fun ikonknapp(navn: String, beskrivelse: String, trykk: () -> Unit) = ui.icon(this, navn).apply {
        val side = dp(WaddleTokens.SPACE_12)
        val pad = dp(WaddleTokens.SPACE_3)
        layoutParams = LinearLayout.LayoutParams(side, side)
        setPadding(pad, pad, pad, pad)
        contentDescription = beskrivelse
        Deler.klikkbar(this, trykk)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun bygg() {
        val k = this
        rot = Rot(k)
        scene = SceneFlate(k, resources.openRawResource(R.raw.fugl).bufferedReader().readLines().drop(4).take(24)).apply {
            klargjor = { s ->
                val sted = lager.sted
                s.tid = naa()
                s.sol = Sol.hoyde(s.tid, sted.lat, sted.lon)
                s.vaer = Met.ved(varsel, s.tid)
                s.dyp = (dyp / punkt).toInt()
                s.rull = hav.scrollY / punkt
            }
            paaTikk = { n ->
                if (n % 20 == 0) {
                    vis()
                    val na = System.currentTimeMillis()
                    if (na - hentet > 30 * 60_000) hentVaer()
                    if (na - sistAvgang > 60_000) hentAvganger()
                }
                if (this.scene?.rolig == false && drag == null) snor.svai(n, this.scene!!.vaer.vind)
            }
        }
        klokke = tekst("", fet = true).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 68f)
            includeFontPadding = false
            setPadding(dp(WaddleTokens.SPACE_3), 0, dp(WaddleTokens.SPACE_3), 0)
            setOnTouchListener(Klokketak())
        }
        dato = tekst("")
        ver = tekst("", fet = true)
        snor = Snor(k)
        dokk = ui.column(k, 6)
        sokeknapp = plate(ui.row(k, WaddleTokens.SPACE_3)).apply {
            this as LinearLayout
            setPadding(dp(WaddleTokens.SPACE_4), 0, dp(WaddleTokens.SPACE_4), 0)
            minimumHeight = dp(52)
            addView(ui.icon(k, "search", color = WaddleTokens.Dark.MUTED))
            addView(ui.text(k, "Søk", muted = true))
            Deler.klikkbar(this) { apneFinn() }
        }
        lag = LinearLayout(k).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            clipToPadding = false
            addView(klokke, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            addView(dato, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            addView(ver, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            addView(snor, bred().apply { topMargin = dp(WaddleTokens.SPACE_3) })
            addView(View(k), LinearLayout.LayoutParams(1, 0, 1f))
            addView(dokk, bred().apply {
                marginStart = dp(WaddleTokens.SPACE_3)
                marginEnd = marginStart
                bottomMargin = dp(WaddleTokens.SPACE_3)
            })
            addView(sokeknapp, bred().apply {
                marginStart = dp(WaddleTokens.SPACE_4)
                marginEnd = marginStart
            })
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> rot.post { plasser() } }
        }
        fugl = View(k).apply {
            contentDescription = "Pingvinen"
            setOnTouchListener(Fugletak())
        }
        tegneflate = TegneFlate(k, { x, y -> if (iFugl(x + tegneflate.left, y + tegneflate.top)) kakk() }, { tyst() }) { s -> tolk(s) }
        boble = tekst("").apply {
            val pad = dp(WaddleTokens.SPACE_2)
            setTextColor(Farger.BLEKK)
            background = ui.outline(k, Farger.PAPIR, Farger.BLEKK)
            setPadding(pad * 3 / 2, pad, pad * 3 / 2, pad)
            maxWidth = dp(240)
            visibility = View.GONE
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        modusKnapp = tekst("", WaddleTokens.TEXT_SM, true).apply {
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(WaddleTokens.SPACE_12)
            minWidth = dp(WaddleTokens.SPACE_12)
            Deler.klikkbar(this) { settModus(Modus.entries[(lager.modus.ordinal + 1) % Modus.entries.size], true) }
        }
        innredKnapp = ikonknapp("sliders", "Innred") { startActivity(Intent(k, InnredActivity::class.java)) }
        kant = KantFlate(k).apply { setOnTouchListener(Kanttak()) }
        bokst = plate(LinearLayout(k)).apply { visibility = View.GONE } as LinearLayout
        bokst.orientation = LinearLayout.VERTICAL
        funn = plate(LinearLayout(k)).apply { visibility = View.GONE } as LinearLayout
        funn.orientation = LinearLayout.VERTICAL
        tegnet = plate(ui.column(k)).apply {
            val pad = dp(WaddleTokens.SPACE_3)
            setPadding(pad, pad, pad, pad)
            visibility = View.GONE
        } as LinearLayout
        ring = FrameLayout(k).apply {
            visibility = View.GONE
            clipChildren = false
            setOnClickListener { lukkAlt() }
        }
        havInnhold = ui.column(k, WaddleTokens.SPACE_3)
        hav = Hav(k) { dykk(false) }.apply {
            addView(havInnhold)
            visibility = View.INVISIBLE
        }
        opp = ui.button(k, "Opp igjen") { dykk(false) }.apply { visibility = View.GONE }
        fjern = LinearLayout(k).apply { visibility = View.GONE }
        skygge = ImageView(k).apply { visibility = View.GONE }
        byggFinn()
        rot.addView(scene, ramme(h = MATCH_PARENT))
        rot.addView(lag, ramme(h = MATCH_PARENT))
        rot.addView(fugl, ramme(1, 1))
        rot.addView(tegneflate, ramme(h = 1))
        rot.addView(kant, ramme(dp(WaddleTokens.SPACE_12), 1, Gravity.TOP or Gravity.END))
        rot.addView(boble, ramme(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        rot.addView(modusKnapp, ramme(WRAP_CONTENT, WRAP_CONTENT))
        rot.addView(innredKnapp, ramme(dp(WaddleTokens.SPACE_12), dp(WaddleTokens.SPACE_12), Gravity.TOP or Gravity.END))
        rot.addView(bokst, ramme(dp(40), 1, Gravity.TOP or Gravity.END))
        rot.addView(funn, ramme(dp(240), WRAP_CONTENT, Gravity.TOP or Gravity.END))
        rot.addView(ring, ramme(h = MATCH_PARENT))
        rot.addView(tegnet, ramme(g = Gravity.BOTTOM))
        rot.addView(hav, ramme(h = MATCH_PARENT))
        rot.addView(opp, ramme(g = Gravity.BOTTOM))
        rot.addView(finn, ramme(h = MATCH_PARENT))
        rot.addView(fjern, ramme())
        rot.addView(skygge, ramme(dp(64), dp(64)))
        rot.kanDykke = { _, y -> lager.modus == Modus.DYKK && dyp == 0f && finn.visibility != View.VISIBLE && y > klokke.bottom }
        rot.dykk = { d, slutt ->
            if (dyp == 0f) {
                animasjon?.cancel()
                hav.scrollTo(0, 0)
                tyst()
            }
            if (slutt) dykk(d > dp(64)) else settDyp((d * 1.6f).coerceIn(1f, rot.height.toFloat()))
        }
        rot.setOnApplyWindowInsetsListener { _, insets ->
            val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val t = insets.getInsets(WindowInsets.Type.ime())
            iTopp = i.top
            iBunn = i.bottom
            val s = dp(WaddleTokens.SPACE_2)
            lag.setPadding(0, i.top + s * 2, 0, i.bottom + s)
            finn.setPadding(s * 2, i.top + s * 2, s * 2, maxOf(i.bottom, t.bottom) + s)
            havInnhold.setPadding(s * 3 / 2, 0, s * 3 / 2, i.bottom + dp(96))
            fjern.setPadding(0, i.top, 0, 0)
            for ((v, m) in listOf(modusKnapp to s * 3 / 2, innredKnapp to s)) (v.layoutParams as FrameLayout.LayoutParams).run {
                topMargin = i.top + s
                leftMargin = m
                rightMargin = m
            }
            for (v in listOf(opp, tegnet)) (v.layoutParams as FrameLayout.LayoutParams).run {
                leftMargin = s * 2
                rightMargin = s * 2
                bottomMargin = i.bottom + s * 2
            }
            rot.requestLayout()
            insets
        }
        setContentView(rot)
        window.insetsController?.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
    }

    private fun plasser() {
        val s = scene.scene ?: return
        val p = scene.punkt
        val topp = snor.bottom + dp(4)
        val bunn = dokk.top - dp(6)
        s.flakY = dokk.top / p - 16
        fun sett(v: View, b: Int, h: Int, x: Int, y: Int) {
            val l = v.layoutParams as FrameLayout.LayoutParams
            if (l.width == b && l.height == h && l.topMargin == y && l.leftMargin == x) return
            l.width = b
            l.height = h
            l.topMargin = y
            l.leftMargin = x
            v.layoutParams = l
        }
        sett(fugl, 64 * p, 56 * p, rot.width / 2 - 32 * p, (s.flakY - 54) * p)
        sett(tegneflate, MATCH_PARENT, maxOf(1, bunn - topp), 0, topp)
        sett(kant, dp(WaddleTokens.SPACE_12), maxOf(1, bunn - topp), 0, topp)
        sett(bokst, dp(40), maxOf(1, bunn - topp), 0, topp)
        (bokst.layoutParams as FrameLayout.LayoutParams).rightMargin = dp(4)
        plasserBoble()
    }

    private fun plasserBoble() {
        val s = scene.scene ?: return
        boble.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        boble.translationY = ((s.flakY - 64) * scene.punkt - boble.measuredHeight).toFloat().coerceAtLeast(lag.paddingTop.toFloat())
    }

    private fun iFugl(x: Float, y: Float) = x >= fugl.left && x <= fugl.right && y >= fugl.top && y <= fugl.bottom

    private fun vis() {
        val s = scene.scene ?: return
        val z = Instant.ofEpochMilli(naa()).atZone(ZoneId.systemDefault())
        val v = s.vaer
        klokke.text = z.format(KLOKKE)
        dato.text = z.format(DATO)
        ver.text = if (varsel.isEmpty()) "Henter været" else "${if (v.grader < 0) "−${-v.grader}" else v.grader}°, ${v.slag.ord}, ${v.vind} m/s"
        val f = Farger.paa(Farger.himmel(s.sol, v.slag)[0])
        if (f != himmelfarge) {
            himmelfarge = f
            for (t in listOf(klokke, dato, ver, modusKnapp)) t.setTextColor(f)
            innredKnapp.imageTintList = android.content.res.ColorStateList.valueOf(f)
            snor.farge = f
            kant.farge = f
            val lys = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            window.insetsController?.setSystemBarsAppearance(if (f == Farger.BLEKK) lys else 0, lys)
        }
        visAvganger()
    }

    private val tystSenere = Runnable { tyst() }

    private fun tyst() {
        boble.visibility = View.GONE
    }

    private fun si(t: String, ms: Long = 3_500) {
        boble.text = t
        boble.visibility = View.VISIBLE
        plasserBoble()
        boble.removeCallbacks(tystSenere)
        boble.postDelayed(tystSenere, ms)
    }

    private fun kakk() {
        scene.scene?.hopp()
        val s = scene.scene ?: return
        if (s.klaer == Klaer.NATT) return si("Zzz.")
        val na = System.currentTimeMillis()
        val a = avganger.firstOrNull { it.avreise > na }
        si(listOfNotNull(
            a?.let { "${it.linje} mot ${it.mot} går ${minutter(it.avreise - na).let { m -> if (m == "nå") m else "om $m" }}." },
            when (s.vaer.slag) {
                Slag.REGN -> "Ta med paraply. Jeg har bare én."
                Slag.STORM -> "Hold deg inne. Jeg har ikke noe valg."
                Slag.SNO -> "Snø. Endelig vanlig vær."
                Slag.TAAKE -> "Jeg ser ingenting. Du heller ikke."
                Slag.KLART -> if (s.sol > 0) "Sol. Mistenkelig." else "Klart. Se opp."
                Slag.SKYET -> "Grått. Det kler meg."
            },
            if (s.vaer.grader <= -10) "${-s.vaer.grader} minus. Nå snakker vi." else null,
        ).random())
    }

    private fun settModus(m: Modus, snakk: Boolean = false) {
        lager.modus = m
        lukkAlt()
        modusKnapp.text = "${m.ordinal + 1} av ${Modus.entries.size}\n${m.navn}"
        modusKnapp.contentDescription = "Måte å finne apper på: ${m.navn}. Trykk for neste."
        kant.visibility = if (m == Modus.KANT) View.VISIBLE else View.GONE
        tegneflate.visibility = if (m == Modus.TEGN) View.VISIBLE else View.GONE
        if (snakk) si(m.hjelp, 5_000)
    }

    private fun lukkAlt(mykt: Boolean = false) {
        if (mykt) dykk(false) else {
            animasjon?.cancel()
            settDyp(0f)
        }
        for (v in listOf(bokst, funn, tegnet, ring)) v.visibility = View.GONE
        lag.animate().cancel()
        lag.alpha = 1f
        if (finn.visibility == View.VISIBLE) lukkFinn()
    }

    private fun stille() {
        lag.animate().alpha(.12f).setDuration(WaddleTokens.MOTION_FAST).start()
        tyst()
    }

    private fun settDyp(v: Float) {
        dyp = v
        lag.translationY = -v
        fugl.translationY = -v
        val h = rot.height.toFloat()
        hav.translationY = h - v
        hav.visibility = if (v > 0) View.VISIBLE else View.INVISIBLE
        opp.visibility = if (v > 0 && v >= h - 1) View.VISIBLE else View.GONE
        val oppe = if (v > dp(20)) View.INVISIBLE else View.VISIBLE
        modusKnapp.visibility = oppe
        innredKnapp.visibility = oppe
        if (v > 0) scene.oppdater()
    }

    private fun dykk(ned: Boolean) {
        animasjon?.cancel()
        val h = rot.height.toFloat()
        val til = if (ned) h else 0f
        if (dyp == til) return
        animasjon = ValueAnimator.ofFloat(dyp, til).apply {
            duration = (60 + 260 * abs(til - dyp) / maxOf(1f, h)).toLong()
            interpolator = android.view.animation.DecelerateInterpolator(1.5f)
            addUpdateListener { settDyp(it.animatedValue as Float) }
            start()
        }
    }

    private inner class Klokketak : View.OnTouchListener {
        private var x0 = 0f
        private var fra = 0
        private var drar = false
        private val hjem = Runnable { tilbake() }

        private fun tilbake() {
            val f = spoling
            ValueAnimator.ofFloat(1f, 0f).apply {
                duration = 350
                addUpdateListener {
                    spoling = (f * (it.animatedValue as Float)).toInt()
                    scene.oppdater()
                    vis()
                }
                start()
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.removeCallbacks(hjem)
                    x0 = e.rawX
                    fra = spoling
                    drar = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - x0) / resources.displayMetrics.density
                    if (abs(dx) > 8) drar = true
                    if (drar) {
                        spoling = (fra + (dx * 4).toInt()).coerceIn(0, 2880)
                        scene.oppdater()
                        vis()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (drar) v.postDelayed(hjem, 8_000) else if (spoling != 0) tilbake() else si("Dra i klokka, så spoler du været framover.")
            }
            return true
        }
    }

    private inner class Fugletak : View.OnTouchListener {
        private var viser = false
        private val hold = Runnable {
            viser = true
            visRing()
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    viser = false
                    if (lager.modus == Modus.RING) v.postDelayed(hold, 260)
                }
                MotionEvent.ACTION_MOVE -> if (viser) merkRing(e.rawX, e.rawY)
                MotionEvent.ACTION_UP -> {
                    v.removeCallbacks(hold)
                    if (!viser) kakk() else merkRing(e.rawX, e.rawY)?.let { (a, b) ->
                        lukkAlt()
                        apne(a, b)
                    }
                }
                MotionEvent.ACTION_CANCEL -> v.removeCallbacks(hold)
            }
            return true
        }
    }

    private fun visRing() {
        val skjult = lager.skjult
        val valg = (lager.bruk.trolig(time(), 8) + hjem + lager.bruk.mest(8)).distinct().filter { it !in skjult }.mapNotNull { finnApp(it) }.take(8)
        if (valg.isEmpty()) return
        fugl.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        ring.removeAllViews()
        val b = dp(88)
        val cx = rot.width / 2f
        val radius = minOf(dp(136).toFloat(), cx - dp(50))
        val cy = (fugl.top + fugl.height * .52f).coerceIn(iTopp + radius * 1.12f + dp(50), rot.height - iBunn - radius * 1.12f - dp(60))
        valg.forEachIndexed { i, a ->
            val v = -PI / 2 + i * 2 * PI / valg.size
            ring.addView(appknapp(a), ramme(b).apply {
                leftMargin = (cx + cos(v) * radius - b / 2).toInt()
                topMargin = (cy + sin(v) * radius * 1.12 - dp(32)).toInt()
            })
        }
        ring.visibility = View.VISIBLE
        stille()
    }

    private fun merkRing(x: Float, y: Float): Pair<App, View>? {
        var best: View? = null
        var av = dp(46).toDouble()
        val p = IntArray(2)
        for (i in 0 until ring.childCount) {
            val bilde = (ring.getChildAt(i) as ViewGroup).getChildAt(0)
            bilde.getLocationOnScreen(p)
            val d = hypot(x - p[0] - bilde.width / 2.0, y - p[1] - bilde.height / 2.0)
            if (d < av) {
                av = d
                best = ring.getChildAt(i)
            }
        }
        for (i in 0 until ring.childCount) ring.getChildAt(i).let { (((it as ViewGroup).getChildAt(0) as ImageView).drawable as Plate).trykket = it === best }
        return best?.let { (it.tag as App) to it }
    }

    private inner class Kanttak : View.OnTouchListener {
        private var bokstaver: List<String> = emptyList()
        private var valgt = ""
        private var rad: View? = null

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val x = e.x + v.left
            val y = e.y + v.top
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    bokstaver = synlige().map { it.bokstav }.distinct()
                    valgt = ""
                    rad = null
                    bokst.removeAllViews()
                    bokstaver.forEach { b ->
                        bokst.addView(tekst(b, WaddleTokens.TEXT_SM, true).apply {
                            gravity = Gravity.CENTER
                            includeFontPadding = false
                        }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
                    }
                    bokst.visibility = View.VISIBLE
                    stille()
                    flytt(x, y)
                }
                MotionEvent.ACTION_MOVE -> flytt(x, y)
                MotionEvent.ACTION_UP -> rad?.let {
                    val a = it.tag as App
                    lukkAlt()
                    apne(a, null)
                }
                MotionEvent.ACTION_CANCEL -> lukkAlt()
            }
            return true
        }

        private fun flytt(x: Float, y: Float) {
            if (bokstaver.isEmpty()) return
            if (valgt.isEmpty() || x > rot.width - dp(58)) {
                val i = ((y - bokst.top) / maxOf(1, bokst.height) * bokstaver.size).toInt().coerceIn(0, bokstaver.size - 1)
                rad = null
                if (bokstaver[i] != valgt) {
                    valgt = bokstaver[i]
                    kant.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    for (n in 0 until bokst.childCount) (bokst.getChildAt(n) as TextView).run {
                        setBackgroundColor(if (n == i) WaddleTokens.Dark.ACCENT else 0)
                        setTextColor(if (n == i) WaddleTokens.Dark.ON_ACCENT else WaddleTokens.Dark.TEXT)
                    }
                    visFunn(valgt, y)
                }
            } else {
                rad = (0 until funn.childCount).map { funn.getChildAt(it) }.firstOrNull { y >= funn.top + it.top && y < funn.top + it.bottom && x > funn.left - dp(30) }
            }
            for (n in 0 until funn.childCount) funn.getChildAt(n).let { merkRad(it, it === rad) }
        }
    }

    private fun merkRad(v: View, pa: Boolean) {
        v.setBackgroundColor(if (pa) WaddleTokens.Dark.ACCENT else 0)
        ((v as ViewGroup).getChildAt(1) as TextView).setTextColor(if (pa) WaddleTokens.Dark.ON_ACCENT else WaddleTokens.Dark.TEXT)
    }

    private fun visFunn(b: String, y: Float) {
        val plass = (rot.height - iTopp - iBunn - dp(24)) / dp(56)
        val a = synlige().filter { it.bokstav == b }.take(plass)
        funn.removeAllViews()
        a.forEach { app ->
            funn.addView(apprad(app).apply { setOnClickListener { lukkAlt(); apne(app, null) } }, LinearLayout.LayoutParams(MATCH_PARENT, dp(56)))
        }
        (funn.layoutParams as FrameLayout.LayoutParams).run {
            rightMargin = dp(58)
            topMargin = (y - a.size * dp(28)).toInt().coerceIn(iTopp + dp(8), maxOf(iTopp + dp(8), rot.height - iBunn - a.size * dp(56) - dp(8)))
        }
        funn.visibility = View.VISIBLE
        funn.requestLayout()
    }

    private fun apprad(a: App) = ui.row(this, WaddleTokens.SPACE_3).apply {
        val pad = dp(WaddleTokens.SPACE_2)
        setPadding(pad, 0, pad, 0)
        tag = a
        addView(ImageView(context).apply { setImageDrawable(a.ikon()) }, LinearLayout.LayoutParams(dp(40), dp(40)))
        addView(tekst(a.navn).apply {
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    }

    private fun tolk(s: List<Strek>) {
        val mulige = synlige().map { it.bokstav }.toSet()
        val l = Bokstav.tolk(s, mulige)
        if (l.isEmpty()) return
        visTegnet(l, l[0])
    }

    private fun visTegnet(l: List<String>, valgt: String) {
        tegnet.removeAllViews()
        tegnet.addView(ui.row(this).apply {
            l.forEach { b ->
                addView(ui.button(context, b, primary = b == valgt) { visTegnet(l, b) }.apply {
                    minWidth = dp(WaddleTokens.SPACE_12)
                    minimumWidth = minWidth
                    setPadding(0, 0, 0, 0)
                    textSize = WaddleTokens.TEXT_LG
                })
            }
            addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            addView(ikonknapp("close", "Lukk") { lukkAlt() })
        })
        synlige().filter { it.bokstav == valgt }.take(12).chunked(4).forEach { tegnet.addView(knapperad(it), bred()) }
        tegnet.visibility = View.VISIBLE
        stille()
    }

    private fun appknapp(a: App) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        tag = a
        contentDescription = a.navn
        addView(ImageView(context).apply { setImageDrawable(a.ikon()) }, LinearLayout.LayoutParams(dp(52), dp(52)))
        addView(tekst(a.navn, WaddleTokens.TEXT_SM).apply {
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setBackgroundColor(WaddleTokens.Dark.BG)
            setPadding(dp(2), 0, dp(2), 0)
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(WaddleTokens.SPACE_1) })
        setOnClickListener {
            if (drag != null) return@setOnClickListener
            val bilde = getChildAt(0)
            apne(a, bilde)
            if (dyp > 0 || ring.visibility == View.VISIBLE || tegnet.visibility == View.VISIBLE) rot.postDelayed({ lukkAlt() }, 300)
        }
        setOnLongClickListener {
            loft(a, parent?.parent !== dokk)
            true
        }
    }

    private fun knapperad(l: List<App>) = LinearLayout(this).apply {
        l.forEach { addView(appknapp(it), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)) }
        repeat(4 - l.size) { addView(View(context), LinearLayout.LayoutParams(0, 1, 1f)) }
    }

    private fun fyllApper() {
        fyllDokk(hjem, null)
        val s = synlige()
        val mest = (lager.bruk.mest(8) + hjem).distinct().filter { it !in lager.skjult }.mapNotNull { finnApp(it) }.take(8)
        havInnhold.removeAllViews()
        havInnhold.addView(View(this), LinearLayout.LayoutParams(1, dp(184) + iTopp))
        for ((t, l) in listOf("Mest brukt" to mest, "Alle" to s)) {
            if (l.isEmpty()) continue
            havInnhold.addView(tekst(t, fet = true).apply { setPadding(dp(WaddleTokens.SPACE_2), dp(WaddleTokens.SPACE_3), 0, 0) })
            l.chunked(4).forEach { havInnhold.addView(knapperad(it), bred()) }
        }
        if (finn.visibility == View.VISIBLE) sok()
    }

    private fun fyllDokk(l: List<String>, hull: String?) {
        dokk.removeAllViews()
        val a = l.mapNotNull { finnApp(it) }
        a.chunked(4).forEach { r ->
            dokk.addView(knapperad(r).also { v -> r.forEachIndexed { i, app -> if (app.nokkel == hull) v.getChildAt(i).alpha = .25f } }, bred())
        }
        if (a.isEmpty()) dokk.addView(View(this), LinearLayout.LayoutParams(1, dp(76)))
    }

    private fun loft(a: App, ny: Boolean) {
        if (redigerer) return
        val d = Drag(a, ny, hjem, ny && a.nokkel !in hjem && hjem.mapNotNull { finnApp(it) }.size >= 8)
        if (ny) lukkAlt()
        tyst()
        drag = d
        fjern.removeAllViews()
        for (t in listOf(if (ny) "Skjul" else "Fjern", "Om appen")) fjern.addView(tekst(t, fet = true).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, dp(96), 1f))
        fjern.setBackgroundColor(WaddleTokens.Dark.BG)
        fjern.visibility = View.VISIBLE
        skygge.setImageDrawable(a.ikon())
        skygge.visibility = View.VISIBLE
        rot.drar = { e -> dra(e.x, e.y, e.actionMasked) }
        fyllDokk(hjem, a.nokkel)
        dra(rot.sisteX, rot.sisteY, MotionEvent.ACTION_MOVE)
    }

    private fun dra(x: Float, y: Float, hva: Int) {
        val d = drag ?: return
        skygge.translationX = x - dp(32)
        skygge.translationY = y - dp(56)
        d.sone = if (y > iTopp + dp(96)) 0 else if (x < rot.width / 2f) 1 else 2
        for (i in 0 until fjern.childCount) (fjern.getChildAt(i) as TextView).run {
            val pa = d.sone == i + 1
            setBackgroundColor(if (pa) WaddleTokens.Dark.ACCENT else 0)
            setTextColor(if (pa) WaddleTokens.Dark.ON_ACCENT else WaddleTokens.Dark.TEXT)
        }
        val n = d.app.nokkel
        val uten = hjem.filter { it != n && finnApp(it) != null }.toMutableList()
        val ny = if (y > dokk.top - dp(70) && y < dokk.bottom + dp(30)) {
            val rader = maxOf(1, dokk.childCount)
            val rad = ((y - dokk.top) / maxOf(1, dokk.height) * rader).toInt().coerceIn(0, rader - 1)
            val kol = ((x - dokk.left) / maxOf(1, dokk.width) * 4).toInt().coerceIn(0, 3)
            val i = (rad * 4 + kol).coerceAtMost(if (d.full) uten.size - 1 else uten.size)
            if (d.full) uten[i] = n else uten.add(i, n)
            uten
        } else if (d.ny) uten.takeIf { n !in hjem } ?: hjem else hjem
        if (ny != d.liste) {
            d.liste = ny
            fyllDokk(ny, n)
        }
        if (hva == MotionEvent.ACTION_UP || hva == MotionEvent.ACTION_CANCEL) slipp(d, hva == MotionEvent.ACTION_CANCEL)
    }

    private fun slipp(d: Drag, avbrutt: Boolean) {
        drag = null
        rot.drar = null
        fjern.visibility = View.GONE
        skygge.visibility = View.GONE
        val n = d.app.nokkel
        if (!avbrutt) when {
            d.sone == 1 && !d.ny -> {
                hjem = hjem - n
                si("${d.app.navn} er borte herfra. Du finner den fortsatt i søket.")
            }
            d.sone == 1 -> {
                lager.skjult = (lager.skjult + n).distinct()
                hjem = hjem - n
                si("${d.app.navn} er skjult. Hent den tilbake i søket.")
            }
            d.sone == 2 -> runCatching { getSystemService(LauncherApps::class.java).startAppDetailsActivity(d.app.komponent, d.app.bruker, null, null) }
            else -> hjem = d.liste
        }
        lager.hjem = hjem
        fyllApper()
    }

    private fun byggFinn() {
        val k = this
        felt = Deler.felt(k, "App eller regnestykke").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            typeface = ui.font(k)
            imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable) = sok()
            })
            setOnEditorActionListener { _, _, _ ->
                if (!redigerer) treff.firstOrNull()?.let {
                    lukkFinn()
                    apne(it, null)
                }
                true
            }
        }
        svar = tekst("", WaddleTokens.TEXT_XL, true).apply { setTextIsSelectable(true) }
        skjulKnapp = ui.text(k, "", muted = true).apply {
            minHeight = dp(WaddleTokens.SPACE_12)
            gravity = Gravity.CENTER_VERTICAL
            Deler.klikkbar(this) {
                redigerer = !redigerer
                sok()
            }
        }
        val liste = ListView(k).apply {
            divider = null
            adapter = rader
            setOnItemClickListener { _, _, i, _ ->
                val a = treff[i]
                if (redigerer) {
                    lager.skjult = if (a.nokkel in lager.skjult) lager.skjult - a.nokkel else lager.skjult + a.nokkel
                    hjem = hjem - lager.skjult.toSet()
                    lager.hjem = hjem
                    fyllApper()
                } else {
                    lukkFinn()
                    apne(a, null)
                }
            }
            setOnItemLongClickListener { _, _, i, _ ->
                if (!redigerer) loft(treff[i], true)
                !redigerer
            }
        }
        finn = ui.column(k, WaddleTokens.SPACE_2).apply {
            setBackgroundColor(WaddleTokens.Dark.BG)
            isClickable = true
            visibility = View.GONE
            addView(ui.row(k).apply {
                addView(felt, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(ikonknapp("close", "Lukk") { lukkFinn() })
            }, bred())
            addView(svar, bred())
            addView(liste, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(skjulKnapp, bred())
        }
    }

    private val rader = object : BaseAdapter() {
        override fun getCount() = treff.size
        override fun getItem(i: Int) = treff[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, gammel: View?, eier: ViewGroup): View {
            val a = treff[i]
            val skjult = a.nokkel in lager.skjult
            return apprad(a).apply {
                minimumHeight = dp(60)
                alpha = if (skjult) .45f else 1f
                if (redigerer) addView(ui.icon(context, if (skjult) "eye-off" else "eye"))
            }
        }
    }

    private fun apneFinn() {
        redigerer = false
        tyst()
        finn.visibility = View.VISIBLE
        felt.setText("")
        sok()
        felt.requestFocus()
        getSystemService(InputMethodManager::class.java).showSoftInput(felt, 0)
    }

    private fun lukkFinn() {
        finn.visibility = View.GONE
        redigerer = false
        felt.clearFocus()
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(rot.windowToken, 0)
    }

    private fun sok() {
        val q = felt.text.toString().trim().lowercase()
        treff = (if (redigerer) alle else synlige()).filter { q in it.navn.lowercase() }.sortedBy { !it.navn.lowercase().startsWith(q) }
        val r = Regn.ut(q)
        svar.text = r?.let { "= $it" }.orEmpty()
        svar.visibility = if (r == null) View.GONE else View.VISIBLE
        skjulKnapp.text = if (redigerer) "Ferdig" else "Skjul apper (${lager.skjult.size} skjult)"
        rader.notifyDataSetChanged()
    }

    private fun hentVaer() {
        val na = System.currentTimeMillis()
        if (varsel.isNotEmpty() && na - lager.vaerHentet < 30 * 60_000 || na - hentet < 60_000) return
        hentet = na
        ko.execute {
            val ny = runCatching { Met.varsel(lager.sted) }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return@execute
            runCatching { Met.lagre(this, ny) }
            lager.vaerHentet = na
            runOnUiThread {
                varsel = ny
                scene.oppdater()
                vis()
            }
        }
    }

    private fun hentAvganger() {
        sistAvgang = System.currentTimeMillis()
        if (!lager.avganger) return
        ko.execute {
            val ny = runCatching {
                contentResolver.query(Uri.parse("content://me.arnee.avganger.hjem/"), null, null, null, null)?.use { c ->
                    generateSequence { if (c.moveToNext()) Avgang(c.getString(0), c.getString(1), c.getString(2), c.getLong(3), c.getInt(4) == 1) else null }.toList()
                }
            }.getOrNull().orEmpty()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                val nyeStopp = ny.map { it.stopp }.distinct() != avganger.map { it.stopp }.distinct()
                avganger = ny.sortedBy { it.avreise }
                if (nyeStopp) fyllSnor() else visAvganger()
            }
        }
    }

    private fun minutter(ms: Long) = (ms / 60_000).let { if (it <= 0) "nå" else "$it min" }

    private fun visAvganger() {
        val na = System.currentTimeMillis()
        avgangskort.forEach { (stopp, kort) ->
            val l = avganger.filter { it.stopp == stopp && it.avreise > na - 30_000 }.take(3)
            for (i in 0 until 3) {
                val r = kort.getChildAt(i + 1) as LinearLayout
                val a = l.getOrNull(i)
                (r.getChildAt(0) as TextView).text = a?.let { "${it.linje} ${it.mot}" }.orEmpty()
                (r.getChildAt(1) as TextView).text = a?.let { minutter(it.avreise - na) }.orEmpty()
            }
        }
    }

    private fun heng(v: View, b: Int, h: Int, hold: () -> Unit) {
        snor.rad.addView(Oppheng(this, hold).apply { addView(v, ramme(MATCH_PARENT, MATCH_PARENT)) }, LinearLayout.LayoutParams(b, h).apply { marginEnd = dp(WaddleTokens.SPACE_3) })
    }

    private fun fyllSnor() {
        snor.rad.removeAllViews()
        avgangskort.clear()
        val hoyde = dp(if (lager.hoyWidget) 172 else 108)
        if (lager.avganger) avganger.map { it.stopp }.distinct().forEach { stopp ->
            val kort = plate(ui.column(this, 2)).apply {
                val pad = dp(10)
                setPadding(pad, pad, pad, pad)
            } as LinearLayout
            kort.addView(ui.row(this).apply {
                addView(ui.icon(context, "bus", 20))
                addView(tekst(stopp, WaddleTokens.TEXT_SM, true).apply { isSingleLine = true })
            })
            repeat(3) {
                kort.addView(ui.row(this).apply {
                    addView(tekst("", WaddleTokens.TEXT_SM).apply {
                        isSingleLine = true
                        ellipsize = TextUtils.TruncateAt.END
                    }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                    addView(tekst("", WaddleTokens.TEXT_SM))
                })
            }
            kort.setOnClickListener { alle.firstOrNull { it.pakke == "me.arnee.avganger" }?.let { apne(it, kort) } }
            avgangskort += stopp to kort
            heng(kort, dp(172), hoyde) { meny("Avganger", null) }
        }
        val awm = AppWidgetManager.getInstance(this)
        for (id in lager.widgeter) {
            val info = awm.getAppWidgetInfo(id) ?: continue
            val tetthet = resources.displayMetrics.density
            val b = (info.minWidth / tetthet).toInt().coerceIn(140, (rot.width / tetthet).toInt().takeIf { it > 0 }?.minus(40) ?: 340)
            runCatching {
                val v = vert.createView(applicationContext, id, info)
                v.setPadding(0, 0, 0, 0)
                val h = (hoyde / tetthet).toInt()
                v.updateAppWidgetSize(Bundle(), b, h, b, h)
                heng(v, dp(b), hoyde) { meny(info.loadLabel(packageManager), id) }
            }
        }
        if (snor.rad.childCount == 0) heng(plate(ui.row(this)).apply {
            this as LinearLayout
            gravity = Gravity.CENTER
            addView(ui.icon(context, "plus"))
            addView(tekst("Heng opp en widget"))
            Deler.klikkbar(this) { startActivity(Intent(context, WidgetActivity::class.java)) }
        }, dp(240), dp(72)) {}
        visAvganger()
    }

    private fun meny(navn: String, id: Int?) {
        val l = lager.widgeter
        val i = l.indexOf(id)
        val valg = ArrayList<Pair<String, () -> Unit>>()
        fun flytt(til: Int) {
            lager.widgeter = (l - id!!).toMutableList().apply { add(til, id) }
            fyllSnor()
        }
        if (id != null && i > 0) valg += "Flytt til venstre" to { flytt(i - 1) }
        if (id != null && i < l.size - 1) valg += "Flytt til høyre" to { flytt(i + 1) }
        valg += (if (lager.hoyWidget) "Lave widgeter" else "Høye widgeter") to {
            lager.hoyWidget = !lager.hoyWidget
            fyllSnor()
        }
        valg += "Heng opp en ny" to { startActivity(Intent(this, WidgetActivity::class.java)) }
        valg += "Ta ned" to {
            if (id == null) lager.avganger = false else {
                lager.widgeter = l - id
                runCatching { vert.deleteAppWidgetId(id) }
            }
            fyllSnor()
        }
        AlertDialog.Builder(this).setTitle(navn).setItems(valg.map { it.first }.toTypedArray()) { _, n -> valg[n].second() }.show()
    }

    private fun visTrygg() {
        trygg = true
        val apper = runCatching { Apper.hent(this) }.getOrDefault(emptyList())
        val k = this
        ui.screen(k, ui.column(k).apply {
            addView(tekst("Pingvinhjem krasjet", WaddleTokens.TEXT_LG, true))
            addView(ui.text(k, "Det skjedde to ganger på et minutt. Her er appene dine så lenge.", muted = true))
            addView(ui.button(k, "Prøv igjen", primary = true) {
                lager.glemKrasj()
                recreate()
            })
            addView(ui.button(k, "Bytt hjemskjerm") { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) })
            apper.forEach { a -> addView(apprad(a).apply { setOnClickListener { apne(a, null) } }, LinearLayout.LayoutParams(MATCH_PARENT, dp(60))) }
        })
    }

    private companion object {
        val NORSK: Locale = Locale.forLanguageTag("nb-NO")
        val KLOKKE: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        val DATO: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d. MMMM", NORSK)
    }
}
