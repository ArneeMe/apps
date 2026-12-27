package me.arnee.galleri

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi

class VisActivity : Side() {
    private lateinit var bla: Bla
    private lateinit var topp: LinearLayout
    private lateinit var bunn: LinearLayout
    private lateinit var tittel: TextView
    private var filer: List<Fil> = emptyList()
    private var naa: Uri? = null
    private val ekstern by lazy { intent.action == Intent.ACTION_VIEW }
    private val mappe by lazy { intent.getStringExtra("mappe") ?: Media.ALLE }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        applyOverrideConfiguration(Configuration().apply { uiMode = Configuration.UI_MODE_NIGHT_YES })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        naa = (savedInstanceState?.getString("uri") ?: intent.getStringExtra("uri"))?.let { Uri.parse(it) } ?: intent.data
        val ui = WaddleUi
        val k = this
        val pad = ui.dp(k, WaddleTokens.SPACE_2)
        tittel = ui.text(k, "").apply { isSingleLine = true }
        topp = ui.row(k).apply {
            setBackgroundColor(Film.SLOR)
            addView(knapp("arrow-left", "Tilbake") { finish() })
            addView(tittel, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        bunn = ui.row(k).apply {
            gravity = Gravity.CENTER
            setBackgroundColor(Film.SLOR)
            setPadding(pad, 0, pad, 0)
        }
        listOf(
            knapp("share", "Del") { fil()?.let { del(listOf(it)) } },
            knapp("info-box", "Om bildet") { fil()?.let { om(it) } },
            knapp("trash", "Slett") { fil()?.let { slett(it) } }.also { it.visibility = if (ekstern) View.GONE else View.VISIBLE },
        ).forEach { bunn.addView(it, LinearLayout.LayoutParams(0, ui.dp(k, WaddleTokens.SPACE_12), 1f)) }
        bla = Bla(k, { blad(filer[it]) }) { i ->
            naa = filer[i].uri
            tittel.text = Media.dato(filer[i].tid)
            rammer(true)
        }
        val rot = FrameLayout(k).apply {
            setBackgroundColor(WaddleTokens.Dark.BG)
            addView(bla, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(topp, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
            addView(bunn, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        }
        rot.setOnApplyWindowInsetsListener { _, insets ->
            val i = insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            topp.setPadding(i.left, i.top, i.right, 0)
            bunn.setPadding(i.left, 0, i.right, i.bottom)
            bunnhoyde = ui.dp(k, WaddleTokens.SPACE_12) + i.bottom
            (bla.naa as? Film)?.bunn(bunnhoyde)
            insets
        }
        setContentView(rot)
        window.setDecorFitsSystemWindows(false)
        window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        window.insetsController?.run {
            setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        last()
    }

    private var bunnhoyde = 0

    override fun onSaveInstanceState(ut: Bundle) {
        super.onSaveInstanceState(ut)
        naa?.let { ut.putString("uri", it.toString()) }
    }

    override fun onPause() {
        super.onPause()
        (bla.naa as? Film)?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        bla.slipp()
    }

    private fun fil() = filer.getOrNull(bla.plass)

    private fun last() {
        val u = naa ?: return finish()
        if (ekstern) {
            val type = contentResolver.getType(u) ?: intent.type.orEmpty()
            filer = listOf(Fil(0, type.startsWith("video"), System.currentTimeMillis(), "", "", 0, "", type, 0, 0, 0, u))
            bla.sett(1, 0)
            tittel.text = ""
            return
        }
        hent({ Media.velg(Media.hent(this), mappe) }) { alle ->
            val gammel = bla.plass
            filer = alle
            if (alle.isEmpty()) return@hent finish()
            val i = alle.indexOfFirst { it.uri == u }
            bla.sett(alle.size, if (i >= 0) i else gammel)
        }
    }

    private fun blad(f: Fil): View {
        val liten = Smaa.ferdig(f)?.let { BitmapDrawable(resources, it) }
        return if (f.video) Film(this, f.uri, liten) { rammer(it) }.apply { bunn(bunnhoyde) } else Foto(this, f.uri, liten) { rammer(topp.visibility != View.VISIBLE) }
    }

    private fun rammer(pa: Boolean) {
        topp.visibility = if (pa) View.VISIBLE else View.GONE
        bunn.visibility = topp.visibility
        window.insetsController?.run { if (pa) show(WindowInsets.Type.systemBars()) else hide(WindowInsets.Type.systemBars()) }
    }

    private fun slett(f: Fil) {
        val i = bla.plass
        flytt(listOf(f), true) {
            filer = filer.filter { it.uri != f.uri }
            if (filer.isEmpty()) finish() else {
                naa = filer[i.coerceAtMost(filer.size - 1)].uri
                bla.sett(filer.size, i)
            }
        }
    }

    private fun om(f: Fil) {
        AlertDialog.Builder(this).setMessage(
            listOfNotNull(
                f.navn.ifEmpty { null },
                if (ekstern) null else Media.dato(f.tid),
                f.mappe.ifEmpty { null }?.let { "Mappe: $it" },
                if (f.bredde > 0 && f.hoyde > 0) "${f.bredde} × ${f.hoyde}" else null,
                if (f.bytes > 0) Media.storrelse(f.bytes) else null,
                if (f.video && f.varighet > 0) "Varighet: ${Media.varighet(f.varighet)}" else null,
                f.type,
            ).joinToString("\n"),
        ).setPositiveButton("OK", null).show()
    }
}
