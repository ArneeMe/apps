package me.arnee.hjem

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.app.AlarmManager
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.UserHandle
import android.provider.AlarmClock
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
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
    private val vert by lazy { Vert(applicationContext) }
    private val ui = WaddleUi
    private var alle: List<App> = emptyList()
    private var hjem: List<String> = emptyList()
    private var varsel: List<Punkt> = emptyList()
    private var avganger: List<Avgang> = emptyList()
    private var spoling = 0
    private var dyp = 0f
    private var side = 0f
    private var fraAlfa = 1f
    private var drag: Drag? = null
    private var himmelfarge = 0
    private var morkeIkoner = false
    private var hentet = 0L
    private var sistAvgang = 0L
    private var trygg = false
    private var iTopp = 0
    private var iBunn = 0
    private var redigerer = false
    private var snormerke = 0
    private var appmerke = 0
    private var flytterKort = false
    private var animasjon: ValueAnimator? = null

    private lateinit var rot: Rot
    private lateinit var scene: SceneFlate
    private lateinit var lag: LinearLayout
    private lateinit var klokke: TextView
    private lateinit var dato: TextView
    private lateinit var ver: TextView
    private lateinit var vekker: TextView
    private var alarm: AlarmManager.AlarmClockInfo? = null
    private var alarmLest = 0L
    private lateinit var snor: Snor
    private lateinit var dokk: LinearLayout
    private lateinit var sokeknapp: View
    private lateinit var fugl: View
    private lateinit var tegneflate: TegneFlate
    private lateinit var boble: TextView
    private lateinit var innredKnapp: ImageView
    private lateinit var kant: KantFlate
    private lateinit var bokst: LinearLayout
    private lateinit var funn: LinearLayout
    private lateinit var tegnet: LinearLayout
    private lateinit var ring: FrameLayout
    private lateinit var hav: Hav
    private lateinit var havInnhold: LinearLayout
    private lateinit var opp: View
    private lateinit var verk: Verksted
    private lateinit var verkInnhold: LinearLayout
    private lateinit var verkKnapper: LinearLayout
    private lateinit var finn: LinearLayout
    private lateinit var felt: EditText
    private lateinit var svar: TextView
    private lateinit var skjulKnapp: TextView
    private lateinit var fjern: LinearLayout
    private lateinit var skygge: ImageView
    private var treff: List<App> = emptyList()
    private val avgangskort = ArrayList<Pair<String, LinearLayout>>()
    private var vaerkort: LinearLayout? = null
    private val spilleknapper = ArrayList<ImageView>()
    private var spiller: Boolean? = null
    private val spotify by lazy { Spiller(this, MUSIKK.first()) }
    private var lydtekst: TextView? = null
    private var styrke: Styrke? = null
    private var trykketSpill = 0L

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
        lukkAlt()
        if (!lager.hilst) {
            lager.hilst = true
            si("Skriv over meg. Sveip opp eller til venstre under meg. Hold på meg.", 9_000)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!trygg) getSystemService(LauncherApps::class.java).unregisterCallback(pakker)
        ko.shutdown()
    }

    override fun onStart() {
        super.onStart()
        if (trygg) return
        alarmLest = 0
        if (snormerke != merkeSnor()) fyllSnor()
        if (alle.isNotEmpty() && appmerke != merkeApper()) fyllApper()
        scene.oppdater()
        vis()
        rot.postDelayed(etterpaa, 400)
    }

    private val etterpaa = Runnable {
        runCatching { vert.startListening() }
        hentVaer()
        hentAvganger()
    }

    private fun merkeSnor() = listOf(lager.snor, lager.widgeter, lager.hele, lager.egneFarger, lager.nede, lager.hoyWidget, lager.avganger, lager.vaerkort, lager.lydkort, lager.sted.navn, avganger.map { it.stopp }.distinct()).hashCode()

    private fun merkeApper() = listOf(System.identityHashCode(alle), hjem, lager.skjult, lager.bruk.mest(200)).hashCode()

    override fun onStop() {
        super.onStop()
        if (trygg) return
        rot.removeCallbacks(etterpaa)
        runCatching { vert.stopListening() }
        spotify.slutt()
        lukkAlt()
        spoling = 0
        rot.postDelayed({ if (!isDestroyed && alle.isNotEmpty() && appmerke != merkeApper()) fyllApper() }, 800)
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
    private fun synlig(n: List<String>) = synlige().associateBy { it.nokkel }.let { s -> n.distinct().mapNotNull { s[it] } }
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
                s.stup = (dyp / maxOf(1, rot.height)).coerceIn(0f, 1f)
                s.dyp = (Scene.kamera(s.stup) * rot.height / punkt).toInt()
                s.side = if (side >= rot.width && side > 0) s.bredde else (side / punkt).toInt()
                s.rull = (if (side > 0) verk.scrollY else hav.scrollY) / punkt
            }
            paaTikk = { n ->
                if (n % 20 == 0) {
                    vis()
                    val na = System.currentTimeMillis()
                    if (na - hentet > 30 * 60_000) hentVaer()
                    if (na - sistAvgang > 60_000) hentAvganger()
                }
                if (this.scene?.rolig == false && ledig() && !flytterKort) snor.svai(n, this.scene!!.vaer.vind)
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
        vekker = tekst("").apply {
            val side = dp(18)
            setCompoundDrawablesRelative(k.getDrawable(R.drawable.ic_alarm_clock)?.mutate()?.apply { setBounds(0, 0, side, side) }, null, null, null)
            compoundDrawablePadding = dp(WaddleTokens.SPACE_2)
            setPadding(dp(WaddleTokens.SPACE_3), dp(WaddleTokens.SPACE_1), dp(WaddleTokens.SPACE_3), dp(WaddleTokens.SPACE_1))
            visibility = View.GONE
            Deler.klikkbar(this) { alarm?.showIntent?.let { runCatching { it.send() } } ?: runCatching { startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS)) } }
        }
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
            addView(vekker, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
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
            setOnClickListener { kakk() }
        }
        tegneflate = TegneFlate(k, Himmel())
        boble = tekst("").apply {
            val pad = dp(WaddleTokens.SPACE_2)
            setTextColor(Farger.BLEKK)
            background = ui.outline(k, Farger.PAPIR, Farger.BLEKK)
            setPadding(pad * 3 / 2, pad, pad * 3 / 2, pad)
            maxWidth = dp(240)
            visibility = View.GONE
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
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
            translationY = resources.displayMetrics.heightPixels * 2f
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        verkInnhold = ui.column(k, WaddleTokens.SPACE_3)
        verk = Verksted(k) { d, fart -> if (fart == null) settSide((rot.width - d).coerceIn(0f, rot.width.toFloat())) else gaTilSiden(if (abs(fart) > dp(500)) fart < 0 else d < dp(72), -fart) }.apply {
            addView(verkInnhold)
            visibility = View.INVISIBLE
            setOnScrollChangeListener { _, _, _, _, _ -> statuslinje() }
        }
        verkKnapper = LinearLayout(k).apply { visibility = View.INVISIBLE }
        opp = ui.button(k, "Opp igjen") { dykk(false) }.apply { visibility = View.INVISIBLE }
        fjern = LinearLayout(k).apply { visibility = View.GONE }
        skygge = ImageView(k).apply { visibility = View.GONE }
        byggFinn()
        rot.addView(scene, ramme(h = MATCH_PARENT))
        rot.addView(lag, ramme(h = MATCH_PARENT))
        rot.addView(fugl, ramme(1, 1))
        rot.addView(tegneflate, ramme(h = 1))
        rot.addView(kant, ramme(dp(WaddleTokens.SPACE_12), 1, Gravity.TOP or Gravity.END))
        rot.addView(boble, ramme(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        rot.addView(innredKnapp, ramme(dp(WaddleTokens.SPACE_12), dp(WaddleTokens.SPACE_12), Gravity.TOP or Gravity.END))
        rot.addView(bokst, ramme(dp(40), 1, Gravity.TOP or Gravity.END))
        rot.addView(funn, ramme(dp(240), WRAP_CONTENT, Gravity.TOP or Gravity.END))
        rot.addView(ring, ramme(h = MATCH_PARENT))
        rot.addView(tegnet, ramme(g = Gravity.BOTTOM))
        rot.addView(hav, ramme(h = MATCH_PARENT))
        rot.addView(opp, ramme(g = Gravity.BOTTOM))
        rot.addView(verk, ramme(h = MATCH_PARENT))
        rot.addView(verkKnapper, ramme(g = Gravity.BOTTOM))
        rot.addView(finn, ramme(h = MATCH_PARENT))
        rot.addView(fjern, ramme())
        rot.addView(skygge, ramme(dp(64), dp(64)))
        rot.kanDykke = { _, y -> ledig() && ring.visibility != View.VISIBLE && y > tegneflate.bottom }
        rot.fanger = { _, y -> tegneflate.takeIf { it.opptatt && y > snor.top && y < dokk.top } }
        fun begynn() {
            animasjon?.cancel()
            lag.animate().cancel()
            val alfa = lag.alpha
            rydd()
            fraAlfa = alfa
        }
        rot.dykk = { d, fart ->
            if (dyp == 0f) {
                begynn()
                hav.scrollTo(0, 0)
            }
            if (fart != null) dykk(if (abs(fart) > dp(500)) fart > 0 else d > dp(56))
            else if (d > dp(88)) {
                rot.slipp()
                dykk(true)
            } else settDyp((rot.height * Scene.SATS * d / dp(88)).coerceAtLeast(1f))
        }
        rot.side = { d, fart ->
            if (side == 0f) {
                begynn()
                verk.scrollTo(0, 0)
            }
            if (fart != null) gaTilSiden(if (abs(fart) > dp(500)) fart > 0 else d > dp(72), fart) else settSide(d.coerceIn(1f, rot.width.toFloat()))
        }
        rot.setOnApplyWindowInsetsListener { _, insets ->
            val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val t = insets.getInsets(WindowInsets.Type.ime())
            iTopp = i.top
            iBunn = i.bottom
            val s = dp(WaddleTokens.SPACE_2)
            lag.setPadding(0, i.top + s * 2, 0, i.bottom + s)
            finn.setPadding(s * 2, i.top + s * 2, s * 2, maxOf(i.bottom, t.bottom) + s)
            for (v in listOf(havInnhold, verkInnhold)) v.setPadding(s * 3 / 2, 0, s * 3 / 2, i.bottom + dp(96))
            fjern.setPadding(0, i.top, 0, 0)
            (innredKnapp.layoutParams as FrameLayout.LayoutParams).run {
                topMargin = i.top + s
                rightMargin = s
            }
            for (v in listOf(opp, tegnet, verkKnapper)) (v.layoutParams as FrameLayout.LayoutParams).run {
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
        if (lager.flakY != s.flakY) lager.flakY = s.flakY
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
        sett(tegneflate, MATCH_PARENT, maxOf(1, (s.flakY + 2) * p - topp), 0, topp)
        sett(kant, dp(WaddleTokens.SPACE_12), maxOf(1, bunn - topp), 0, topp)
        sett(bokst, dp(40), maxOf(1, bunn - topp), 0, topp)
        (bokst.layoutParams as FrameLayout.LayoutParams).rightMargin = dp(4)
        plasserBoble()
        if (himmelfarge == 0) {
            scene.oppdater()
            vis()
        }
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
        klokke.sett(z.format(KLOKKE))
        dato.sett(z.format(DATO))
        ver.sett(if (varsel.isEmpty()) "Henter været" else "${grader(v.grader)}, ${v.slag.ord}, ${v.vind} m/s")
        val na = System.currentTimeMillis()
        if (na - alarmLest > 10_000) {
            alarmLest = na
            alarm = getSystemService(AlarmManager::class.java).nextAlarmClock
        }
        Vekker.tekst(naa(), alarm?.triggerTime, ZoneId.systemDefault()).let { t ->
            vekker.visibility = if (t == null) View.GONE else View.VISIBLE
            if (t != null && vekker.text.toString() != t) {
                vekker.text = t
                vekker.contentDescription = "Alarm $t"
            }
        }
        val f = Farger.paa(Farger.himmel(s.sol, v.slag)[0])
        if (f != himmelfarge) {
            himmelfarge = f
            for (t in listOf(klokke, dato, ver, vekker)) t.setTextColor(f)
            vekker.compoundDrawableTintList = android.content.res.ColorStateList.valueOf(f)
            innredKnapp.imageTintList = android.content.res.ColorStateList.valueOf(f)
            snor.farge = f
            kant.farge = f
            statuslinje()
        }
        visAvganger()
        if (spilleknapper.isNotEmpty() && System.currentTimeMillis() - trykketSpill > 4_500) visSpill()
        visLyd()
    }

    private fun statuslinje() {
        val morke = himmelfarge == Farger.BLEKK && finn.visibility != View.VISIBLE && drag == null && dyp < rot.height * .6f && (side == 0f || verk.scrollY < dp(24))
        if (morke == morkeIkoner) return
        morkeIkoner = morke
        val lys = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
        window.insetsController?.setSystemBarsAppearance(if (morke) lys else 0, lys)
    }

    private val tystSenere = Runnable { tyst() }

    private fun tyst() {
        if (boble.visibility == View.VISIBLE) boble.visibility = View.INVISIBLE
    }

    private fun si(t: String, ms: Long = 3_500) {
        if (dyp > 0 || side > 0) return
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
        if (s.klaer == Klaer.MAI) return si(listOf("Hurra for 17. mai!", "Hvor mange is har du spist?", "Hipp hipp!", "Jeg går i toget. Det er bare meg.", "Pølse først. Så tale.").random())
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

    private fun lukkAlt(mykt: Boolean = false) {
        if (mykt) {
            if (side > 0) gaTilSiden(false) else dykk(false)
        } else {
            animasjon?.cancel()
            settDyp(0f)
            settSide(0f)
        }
        rydd()
        if (finn.visibility == View.VISIBLE) lukkFinn()
    }

    private fun ledig() = dyp == 0f && side == 0f && finn.visibility != View.VISIBLE && drag == null

    private fun rydd() {
        tegneflate.avbryt()
        lukkPaneler()
        tyst()
        lag.animate().cancel()
        fraAlfa = 1f
        if (dyp == 0f && side == 0f) lag.alpha = 1f
    }

    private fun lukkPaneler() {
        for (v in listOf(bokst, funn, tegnet, ring)) {
            v.visibility = View.GONE
            v.removeAllViews()
        }
        skrevet.clear()
        pauser.clear()
    }

    private fun stille() {
        lag.animate().alpha(.12f).setDuration(WaddleTokens.MOTION_FAST).start()
        tyst()
    }

    private fun settDyp(v: Float) {
        dyp = v
        if (v > 0) tyst()
        statuslinje()
        val h = maxOf(1f, rot.height.toFloat())
        val p = v / h
        val kamera = Scene.kamera(p) * h
        val oppe = (1 - (p - Scene.SATS / 2) / .2f).coerceIn(0f, 1f)
        for (f in listOf(lag, fugl, kant)) f.translationY = -kamera
        lag.alpha = if (v > 0) oppe * fraAlfa else 1f
        kant.alpha = oppe
        innredKnapp.alpha = oppe
        innredKnapp.visibility = if (oppe > 0) View.VISIBLE else View.INVISIBLE
        hav.translationY = if (v > 0) h - kamera else resources.displayMetrics.heightPixels * 2f
        hav.importantForAccessibility = if (v > 0) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        for (i in 0 until havInnhold.childCount) havInnhold.getChildAt(i).run {
            val n = minOf(i, 9)
            val t = ((p - .55f - n * .022f) / .28f).coerceIn(0f, 1f)
            alpha = t
            translationY = (1 - t) * (1 - t) * dp(44)
        }
        val nede = ((p - .82f) / .18f).coerceIn(0f, 1f)
        opp.visibility = if (nede > 0) View.VISIBLE else View.INVISIBLE
        opp.alpha = nede
        opp.translationY = (1 - nede) * dp(40)
        scene.rest = (kamera % scene.punkt).toInt()
        if (v > 0 || scene.scene?.stup != 0f) scene.oppdater()
    }

    private fun settSide(v: Float) {
        if (v == 0f && side == 0f) return
        side = v
        if (v > 0) tyst()
        statuslinje()
        val b = maxOf(1f, rot.width.toFloat())
        val p = v / b
        val hjemme = (1 - p / .5f).coerceIn(0f, 1f)
        for (f in listOf(lag, fugl, kant)) f.translationX = -v
        lag.alpha = if (v > 0) hjemme * fraAlfa else 1f
        kant.alpha = hjemme
        innredKnapp.alpha = hjemme
        innredKnapp.visibility = if (hjemme > 0) View.VISIBLE else View.INVISIBLE
        verk.translationX = b - v
        verk.visibility = if (v > 0) View.VISIBLE else View.INVISIBLE
        for (i in 0 until verkInnhold.childCount) verkInnhold.getChildAt(i).translationX = (1 - p) * dp(36) * minOf(i, 9)
        val framme = ((p - .7f) / .3f).coerceIn(0f, 1f)
        verkKnapper.visibility = if (framme > 0) View.VISIBLE else View.INVISIBLE
        verkKnapper.alpha = framme
        verkKnapper.translationY = (1 - framme) * dp(40)
        scene.oppdater()
    }

    private fun gaTilSiden(inn: Boolean, fart: Float = 0f) = gli(side, if (inn) rot.width.toFloat() else 0f, rot.width.toFloat(), fart) { settSide(it) }

    private fun dykk(ned: Boolean) {
        animasjon?.cancel()
        val h = rot.height.toFloat()
        val til = if (ned) h else 0f
        if (dyp == til || h == 0f) return
        animasjon = ValueAnimator.ofFloat(dyp, til).apply {
            duration = ((if (ned) 1_000 else 620) * abs(til - dyp) / h).toLong().coerceAtLeast(120)
            interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener { settDyp(it.animatedValue as Float) }
            start()
        }
    }

    private fun gli(fra: Float, til: Float, hele: Float, fart: Float, sett: (Float) -> Unit) {
        animasjon?.cancel()
        val vei = til - fra
        if (vei == 0f) return
        val tid = 220 + 480 * abs(vei) / maxOf(1f, hele)
        val start = (fart * tid / 1_000 / vei * .3f).coerceIn(.05f, .9f)
        animasjon = ValueAnimator.ofFloat(fra, til).apply {
            duration = tid.toLong()
            interpolator = android.view.animation.PathInterpolator(.3f, start, .35f, 1f)
            addUpdateListener { sett(it.animatedValue as Float) }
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

    private inner class Himmel : Himmelbruk {
        override fun ledig() = this@HjemActivity.ledig()

        override fun paaFugl(x: Float, y: Float) = iFugl(x + tegneflate.left, y + tegneflate.top)

        override fun kakk(x: Float, y: Float) {
            if (listOf(tegnet, bokst, funn).any { it.visibility == View.VISIBLE }) lukkAlt() else if (paaFugl(x, y)) kakk()
        }

        override fun hold() = visRing()

        override fun pek(rawX: Float, rawY: Float, slipp: Boolean) {
            val valgt = merkRing(rawX, rawY)
            if (slipp && valgt != null) {
                lukkAlt()
                apne(valgt.first, valgt.second)
            }
        }

        override fun skriver() {
            tyst()
            if (bokst.visibility == View.VISIBLE) {
                lukkPaneler()
                lag.animate().cancel()
                lag.alpha = 1f
            }
        }

        override fun skrevet(streker: List<Strek>, pauser: List<Long>, sist: Boolean) = tolk(streker, pauser, sist)
    }

    private fun visRing() {
        val valg = synlig(lager.ring).ifEmpty { synlig(lager.bruk.trolig(time(), 8) + hjem + lager.bruk.mest(8)) }.take(Lager.RINGPLASS)
        if (valg.isEmpty()) return
        fugl.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        lukkPaneler()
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
                    if (!ledig()) return false
                    rydd()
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

    private val bokstav by lazy { Bokstav(resources.openRawResource(R.raw.bokstaver)) }
    private val skrevet = ArrayList<Strek>()
    private val pauser = ArrayList<Long>()

    private fun tolk(nye: List<Strek>, nyePauser: List<Long>, sist: Boolean): Boolean {
        val s = synlige()
        if (s.isEmpty()) return true
        val lest = bokstav.les(skrevet + nye, s.map { it.navn }, pauser + nyePauser)
        val faste = hjem.toSet()
        val treff = s.mapIndexed { i, a -> a to lest.kostnader[i] - if (a.nokkel in faste) .7 else 0.0 }.sortedBy { it.second }
        val forsprang = if (treff.size > 1) treff[1].second - treff[0].second else 1.0
        val nok = lest.bokstaver.length >= 3
        if ((nok || sist) && forsprang > if (nok) 1.0 else 1.6) {
            val a = treff[0].first
            lukkAlt()
            si(a.navn, 1_200)
            apne(a, null)
            return true
        }
        if (!sist) return false
        skrevet += nye
        pauser += nyePauser
        visTegnet(lest.bokstaver, treff.filter { it.second < treff[0].second + 3.5 }.map { it.first }.take(8))
        return true
    }

    private fun visTegnet(lest: String, l: List<App>) {
        tegnet.removeAllViews()
        tegnet.addView(ui.row(this).apply {
            addView(tekst(lest, WaddleTokens.TEXT_LG, true))
            addView(tekst("Velg, eller skriv videre", WaddleTokens.TEXT_SM).apply { setTextColor(WaddleTokens.Dark.MUTED) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(ikonknapp("close", "Lukk") { lukkAlt() })
        })
        l.chunked(4).forEach { tegnet.addView(knapperad(it), bred()) }
        tegnet.visibility = View.VISIBLE
        stille()
    }

    private fun appknapp(a: App, stor: Boolean = false) = LinearLayout(this).apply {
        forceHasOverlappingRendering(false)
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        tag = a
        contentDescription = a.navn
        addView(ImageView(context).apply { setImageDrawable(a.ikon()) }, LinearLayout.LayoutParams(dp(if (stor) 60 else 52), dp(if (stor) 60 else 52)))
        addView(tekst(a.navn, WaddleTokens.TEXT_SM).apply {
            if (stor && ' ' in a.navn) maxLines = 2 else isSingleLine = true
            gravity = Gravity.CENTER
            ellipsize = TextUtils.TruncateAt.END
            setBackgroundColor(WaddleTokens.Dark.BG)
            setPadding(dp(2), 0, dp(2), 0)
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(WaddleTokens.SPACE_1) })
        setOnClickListener {
            if (drag != null) return@setOnClickListener
            val bilde = getChildAt(0)
            apne(a, bilde)
            if (dyp > 0 || side > 0 || ring.visibility == View.VISIBLE || tegnet.visibility == View.VISIBLE) rot.postDelayed({ lukkAlt() }, 300)
        }
        setOnLongClickListener {
            loft(a, parent?.parent !== dokk)
            true
        }
    }

    private fun knapperad(l: List<App>, stor: Boolean = false) = LinearLayout(this).apply {
        forceHasOverlappingRendering(false)
        l.forEach { addView(appknapp(it, stor), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)) }
        repeat(4 - l.size) { addView(View(context), LinearLayout.LayoutParams(0, 1, 1f)) }
    }

    private fun fyllApper() {
        appmerke = merkeApper()
        fyllDokk(hjem, null)
        val s = synlige()
        val mest = synlig(lager.bruk.mest(8) + hjem).take(8)
        havInnhold.removeAllViews()
        havInnhold.addView(View(this), LinearLayout.LayoutParams(1, dp(184) + iTopp))
        for ((t, l) in listOf("Mest brukt" to mest, "Alle" to s)) {
            if (l.isEmpty()) continue
            havInnhold.addView(tekst(t, fet = true).apply { setPadding(dp(WaddleTokens.SPACE_2), dp(WaddleTokens.SPACE_3), 0, 0) })
            l.chunked(4).forEach { havInnhold.addView(knapperad(it, true), bred().apply { bottomMargin = dp(WaddleTokens.SPACE_4) }) }
        }
        fyllVerksted(s)
        if (finn.visibility == View.VISIBLE) sok()
    }

    private fun fyllVerksted(s: List<App>) {
        val brukt = lager.bruk.mest(200)
        val mine = s.filter { it.pakke.startsWith(MINE) && it.pakke != packageName }
        val butikk = mine.firstOrNull { it.pakke == "${MINE}butikk" }
        val rekke = mine.filter { it != butikk }.sortedBy { a -> brukt.indexOf(a.nokkel).let { if (it < 0) Int.MAX_VALUE else it } }
        verkInnhold.removeAllViews()
        verkInnhold.addView(View(this), LinearLayout.LayoutParams(1, (Scene.VERKBAKKE + 10) * scene.punkt))
        verkInnhold.addView(tekst(if (rekke.isEmpty()) "Ingen egne apper ennå. Hent noen i Butikk." else "Verkstedet · ${rekke.size} apper", fet = true).apply { setPadding(dp(WaddleTokens.SPACE_2), 0, 0, 0) })
        rekke.chunked(4).forEach { verkInnhold.addView(knapperad(it, true), bred().apply { bottomMargin = dp(WaddleTokens.SPACE_4) }) }
        verkKnapper.removeAllViews()
        verkKnapper.addView(ui.button(this, "Hjem igjen") { gaTilSiden(false) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        if (butikk != null) verkKnapper.addView(ui.button(this, "Åpne Butikk") { apne(butikk, null) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(WaddleTokens.SPACE_3) })
    }

    private fun fyllDokk(l: List<String>, hull: String?) {
        dokk.removeAllViews()
        val a = synlig(l)
        a.chunked(4).forEach { r ->
            dokk.addView(knapperad(r).also { v -> r.forEachIndexed { i, app -> if (app.nokkel == hull) v.getChildAt(i).alpha = .25f } }, bred())
        }
        if (a.isEmpty()) dokk.addView(View(this), LinearLayout.LayoutParams(1, dp(76)))
    }

    private fun loft(a: App, ny: Boolean) {
        if (redigerer) return
        val d = Drag(a, ny, hjem, ny && a.nokkel !in hjem && hjem.mapNotNull { finnApp(it) }.size >= 8)
        if (ny) lukkAlt() else rydd()
        drag = d
        statuslinje()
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
        d.sone = if (iFugl(x, y)) 3 else if (y > iTopp + dp(96)) 0 else if (x < rot.width / 2f) 1 else 2
        if (d.sone == 3 && boble.visibility != View.VISIBLE) si("Slipp, så legger jeg den i ringen.") else if (d.sone != 3) tyst()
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
        statuslinje()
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
            d.sone == 3 -> leggIRing(d.app)
            d.sone == 2 -> runCatching { getSystemService(LauncherApps::class.java).startAppDetailsActivity(d.app.komponent, d.app.bruker, null, null) }
            else -> hjem = d.liste
        }
        lager.hjem = hjem
        fyllApper()
    }

    private fun leggIRing(a: App) {
        val l = synlig(lager.ring).map { it.nokkel }
        if (a.nokkel in l) return si("${a.navn} ligger i ringen alt.")
        if (l.size >= Lager.RINGPLASS) return si("Ringen er full. Rydd i den under Innred.")
        lager.ring = l + a.nokkel
        si("${a.navn} er i ringen. Hold på meg for å se den.")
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
        rydd()
        finn.visibility = View.VISIBLE
        statuslinje()
        felt.setText("")
        sok()
        felt.requestFocus()
        getSystemService(InputMethodManager::class.java).showSoftInput(felt, 0)
    }

    private fun lukkFinn() {
        finn.visibility = View.GONE
        statuslinje()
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
            for (i in 0 until 3) l.getOrNull(i).let { a -> kort.rad(i, a?.let { "${it.linje} ${it.mot}" }.orEmpty(), a?.let { minutter(it.avreise - na) }.orEmpty()) }
        }
        vaerkort?.let { v ->
            val f = Met.framover(varsel, na)
            for (i in 0 until 3) f.getOrNull(i).let { p -> v.rad(i, p?.let { "${Instant.ofEpochMilli(it.first).atZone(ZoneId.systemDefault()).format(KLOKKE)} ${it.second.slag.ord}" }.orEmpty(), p?.let { grader(it.second.grader) }.orEmpty()) }
        }
    }

    private fun grader(g: Int) = "${if (g < 0) "−${-g}" else g}°"

    private fun heng(v: View, b: Int, h: Int, nokkel: String = "", navn: String = "") {
        lateinit var ramme: View
        ramme = plate(Oppheng(this) { if (nokkel.isNotEmpty()) loftKort(ramme, nokkel, navn) }).apply {
            this as ViewGroup
            val kant = dp(WaddleTokens.BORDER_WIDTH)
            setPadding(kant, kant, kant, kant)
            addView(v, ramme(MATCH_PARENT, MATCH_PARENT))
            tag = nokkel
        }
        snor.rad.addView(ramme, LinearLayout.LayoutParams(b, h).apply { marginEnd = dp(WaddleTokens.SPACE_3) })
    }

    private fun medSpiller(v: View) = FrameLayout(this).apply {
        addView(v, ramme(h = MATCH_PARENT))
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER
            setBackgroundColor(WaddleTokens.Dark.BG)
            isClickable = true
            addView(ikonknapp("play", "Spill") { spill() }.also {
                it.background = ui.outline(context, WaddleTokens.Dark.ACCENT, WaddleTokens.Dark.ACCENT)
                spilleknapper += it
            })
            addView(ikonknapp("chevron-right", "Neste") { if (Lyd.spiller(this@HjemActivity) && spotify.spiller == null) Lyd.tast(this@HjemActivity, KeyEvent.KEYCODE_MEDIA_NEXT) else spotify.neste() })
        }, ramme(dp(100), MATCH_PARENT, Gravity.END))
        spiller = null
        visSpill()
    }

    private fun spill() {
        val paa = spiller == true
        trykketSpill = System.currentTimeMillis()
        visSpill(!paa)
        if (paa) return if (spotify.spiller == true) spotify.pause() else Lyd.tast(this, KeyEvent.KEYCODE_MEDIA_PAUSE)
        spotify.spill()
        val trykk = trykketSpill
        rot.postDelayed({
            if (trykk != trykketSpill || isDestroyed || spotify.spiller == true || Lyd.spiller(this)) return@postDelayed
            visSpill(false)
            alle.firstOrNull { it.pakke in MUSIKK }?.let { apne(it, null) }
        }, 4_000)
    }

    private fun lydkort() = ui.column(this, WaddleTokens.SPACE_2).apply {
        val k = this@HjemActivity
        val pad = dp(8)
        setPadding(pad, pad, pad, pad)
        addView(ui.row(k).apply {
            addView(ui.icon(k, "volume-2", 20))
            addView(tekst("Lyd", WaddleTokens.TEXT_SM, true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(tekst("", WaddleTokens.TEXT_SM).also { lydtekst = it })
        })
        addView(Styrke(k).also { styrke = it }, LinearLayout.LayoutParams(MATCH_PARENT, dp(8)))
        addView(LinearLayout(k).apply {
            fun knapp(ikon: String, hva: String, trykk: () -> Unit) = addView(ikonknapp(ikon, hva, trykk), LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
            knapp("minus", "Lyd ned") { endreLyd(false) }
            knapp("plus", "Lyd opp") { endreLyd(true) }
            knapp("sliders", "Lydmeny") { runCatching { startActivity(Lyd.meny(k)) }.onFailure { si("Fant ikke lydmenyen.") } }
        }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        visLyd()
    }

    private fun endreLyd(opp: Boolean) {
        Lyd.endre(this, opp)
        visLyd()
    }

    private fun visLyd() {
        val t = lydtekst ?: return
        t.sett(Lyd.prosent(this))
        styrke?.sett(Lyd.trinn(this))
    }

    private fun visSpill(naa: Boolean = Lyd.spiller(this) || spotify.spiller == true) {
        if (naa == spiller) return
        spiller = naa
        for (b in spilleknapper) {
            b.setImageDrawable(getDrawable(if (naa) R.drawable.ic_pause else R.drawable.ic_play)?.mutate()?.apply { setTint(WaddleTokens.Dark.ON_ACCENT) })
            b.imageTintList = null
            b.contentDescription = if (naa) "Pause" else "Spill"
        }
    }

    private fun loftKort(v: View, nokkel: String, navn: String) {
        if (!ledig()) return
        rydd()
        val fraX = rot.sisteX
        var drar = false
        flytterKort = true
        v.rotation = 0f
        v.alpha = .7f
        val rull = object : Runnable {
            override fun run() {
                val kant = dp(48)
                val steg = if (rot.sisteX < kant) -dp(8) else if (rot.sisteX > rot.width - kant) dp(8) else 0
                if (drar && steg != 0) {
                    snor.scrollBy(steg, 0)
                    flyttKort(v, rot.sisteX)
                }
                if (flytterKort) snor.postDelayed(this, 16)
            }
        }
        snor.post(rull)
        rot.drar = { e ->
            if (abs(e.x - fraX) > dp(12)) drar = true
            if (drar) flyttKort(v, e.x)
            if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
                rot.drar = null
                flytterKort = false
                v.alpha = 1f
                if (drar) {
                    lager.snor = Rekke.flett(lager.snor, (0 until snor.rad.childCount).map { snor.rad.getChildAt(it).tag as String })
                    snormerke = merkeSnor()
                } else if (e.actionMasked == MotionEvent.ACTION_UP) meny(navn, nokkel)
            }
        }
    }

    private fun flyttKort(v: View, fingerX: Float) {
        val x = fingerX - snor.left + snor.scrollX
        val her = snor.rad.indexOfChild(v)
        val til = (0 until snor.rad.childCount).firstOrNull { i -> snor.rad.getChildAt(i).let { c -> i != her && x >= c.left && x < c.right && (if (i > her) x > (c.left + c.right) / 2 else x < (c.left + c.right) / 2) } } ?: return
        snor.rad.removeView(v)
        snor.rad.addView(v, til)
        v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun kort(ikon: String, tittel: String) = ui.column(this, 2).apply {
        val pad = dp(8)
        setPadding(pad, pad, pad, pad)
        addView(ui.row(this@HjemActivity).apply {
            addView(ui.icon(context, ikon, 20))
            addView(tekst(tittel, WaddleTokens.TEXT_SM, true).apply { isSingleLine = true })
        })
        repeat(3) {
            addView(ui.row(this@HjemActivity).apply {
                addView(tekst("", WaddleTokens.TEXT_SM).apply {
                    isSingleLine = true
                    ellipsize = TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(tekst("", WaddleTokens.TEXT_SM))
            })
        }
    }

    private fun LinearLayout.rad(i: Int, a: String, b: String) = (getChildAt(i + 1) as LinearLayout).run {
        (getChildAt(0) as TextView).sett(a)
        (getChildAt(1) as TextView).sett(b)
    }

    private fun TextView.sett(t: String) {
        if (text.toString() != t) text = t
    }

    private fun halv() = ((rot.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels) - 2 * dp(20) - dp(WaddleTokens.SPACE_3)) / 2

    private fun fyllSnor() {
        snor.rad.removeAllViews()
        avgangskort.clear()
        vaerkort = null
        spilleknapper.clear()
        lydtekst = null
        styrke = null
        val hoyde = dp(if (lager.hoyWidget) 172 else 108)
        val tetthet = resources.displayMetrics.density
        val awm = AppWidgetManager.getInstance(this)
        val hele = lager.hele
        fun bredde(n: String) = if (n in hele) 2 * halv() + dp(WaddleTokens.SPACE_3) else halv()
        val stopp = if (lager.avganger) avganger.map { it.stopp }.distinct().filter { STOPP + it !in lager.nede } else emptyList()
        val lyd = if (lager.lydkort) listOf(LYD) else emptyList()
        if (lager.lydkort && LYD !in lager.snor) lager.snor = lyd + lager.snor
        val finnes = lyd + stopp.map { STOPP + it } + (if (lager.vaerkort) listOf(VAER) else emptyList()) + lager.widgeter.map { "$it" }
        snormerke = merkeSnor()
        for (n in Rekke.ordne(lager.snor, finnes)) when {
            n == LYD -> heng(lydkort(), bredde(n), hoyde, n, "Lyd")
            n == VAER -> kort("cloud-sun", lager.sted.navn.substringBefore(",")).let { v ->
                v.setOnClickListener { alle.firstOrNull { it.pakke == "${MINE}vaer" }?.let { apne(it, v) } }
                vaerkort = v
                heng(v, bredde(n), hoyde, n, "Været")
            }
            n.startsWith(STOPP) -> kort("bus", n.removePrefix(STOPP)).let { v ->
                v.setOnClickListener { alle.firstOrNull { it.pakke == "${MINE}avganger" }?.let { apne(it, v) } }
                avgangskort += n.removePrefix(STOPP) to v
                heng(v, bredde(n), hoyde, n, n.removePrefix(STOPP))
            }
            else -> {
                val id = n.toInt()
                val info = awm.getAppWidgetInfo(id) ?: continue
                runCatching {
                    val v = vert.createView(this, id, info) as WaddleWidget
                    v.setPadding(0, 0, 0, 0)
                    val bd = (bredde(n) / tetthet).toInt() - 4
                    val hd = (hoyde / tetthet).toInt() - 4
                    v.updateAppWidgetSize(Bundle(), bd, hd, bd, hd)
                    heng(if (info.provider.packageName in MUSIKK && n !in hele) medSpiller(v) else v, bredde(n), hoyde, n, info.loadLabel(packageManager))
                }
            }
        }
        if (snor.rad.childCount == 0) heng(ui.row(this).apply {
            gravity = Gravity.CENTER
            addView(ui.icon(context, "plus"))
            addView(tekst("Heng opp en widget"))
            Deler.klikkbar(this) { startActivity(Intent(context, WidgetActivity::class.java)) }
        }, dp(240), dp(72))
        visAvganger()
    }

    private fun meny(navn: String, nokkel: String) {
        val id = nokkel.toIntOrNull()
        val valg = ArrayList<Pair<String, () -> Unit>>()
        fun bytt(liste: List<String>) = if (nokkel in liste) liste - nokkel else liste + nokkel
        valg += (if (nokkel in lager.hele) "Halv bredde" else "Hel bredde") to { lager.hele = bytt(lager.hele) }
        if (id != null) valg += (if (nokkel in lager.egneFarger) "Bruk pingvinstil" else "Bruk appens stil") to { lager.egneFarger = bytt(lager.egneFarger) }
        valg += (if (lager.hoyWidget) "Lav snor" else "Høy snor") to { lager.hoyWidget = !lager.hoyWidget }
        valg += "Heng opp en ny" to { startActivity(Intent(this, WidgetActivity::class.java)) }
        valg += "Ta ned" to {
            when {
                nokkel == VAER -> lager.vaerkort = false
                nokkel == LYD -> lager.lydkort = false
                id == null -> {
                    lager.nede = lager.nede + nokkel
                    if (avganger.all { STOPP + it.stopp in lager.nede }) {
                        lager.avganger = false
                        lager.nede = emptyList()
                    }
                }
                else -> {
                    lager.widgeter = lager.widgeter - id
                    lager.hele = lager.hele - nokkel
                    lager.egneFarger = lager.egneFarger - nokkel
                    lager.snor = lager.snor - nokkel
                    runCatching { vert.deleteAppWidgetId(id) }
                }
            }
        }
        AlertDialog.Builder(this).setTitle(navn).setItems(valg.map { it.first }.toTypedArray()) { _, n ->
            valg[n].second()
            fyllSnor()
        }.show()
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
        const val STOPP = "stopp:"
        const val MINE = "me.arnee."
        const val VAER = "vaer"
        const val LYD = "lyd"
        val MUSIKK = setOf("com.spotify.music")
        val NORSK: Locale = Locale.forLanguageTag("nb-NO")
        val KLOKKE: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        val DATO: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d. MMMM", NORSK)
    }
}
