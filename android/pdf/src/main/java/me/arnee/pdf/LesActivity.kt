package me.arnee.pdf

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.Executors
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

open class LesActivity : Activity() {
    private val ko = Executors.newSingleThreadExecutor()
    private lateinit var rot: FrameLayout
    private lateinit var topp: LinearLayout
    private lateinit var melding: TextView
    private lateinit var tittel: TextView
    private lateinit var teller: TextView
    private lateinit var maane: ImageView
    private var dok: Dokument? = null
    private var sider: Sider? = null
    private var uri: Uri? = null
    private var navn = ""
    private var huskes = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val u = intent.data ?: return finish()
        uri = u
        val ui = WaddleUi
        val k = this
        val p = ui.palette(k)
        val pad = ui.dp(k, WaddleTokens.SPACE_2)
        tittel = ui.text(k, "").apply {
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
        }
        maane = knapp("moon", "Mørke sider") { snu() }
        topp = ui.row(k, 0).apply {
            setBackgroundColor(p.bg)
            addView(knapp("arrow-left", "Tilbake") { finish() })
            addView(tittel, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(maane)
            addView(knapp("share", "Del") { del() })
        }
        teller = ui.text(k, "", bold = true).apply {
            background = ui.outline(k, p.bg, p.border)
            gravity = Gravity.CENTER
            minHeight = ui.dp(k, WaddleTokens.SPACE_12)
            setPadding(pad * 2, 0, pad * 2, 0)
            visibility = View.GONE
            Deler.klikkbar(this) { hopp() }
        }
        melding = ui.text(k, "Åpner …", muted = true).apply {
            gravity = Gravity.CENTER
            setPadding(pad * 4, 0, pad * 4, 0)
        }
        rot = FrameLayout(k).apply {
            setBackgroundColor(p.surface)
            addView(melding, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
            addView(topp, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
            addView(teller, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        }
        rot.setOnApplyWindowInsetsListener { _, insets ->
            val i = insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            topp.setPadding(i.left, i.top, i.right, 0)
            (teller.layoutParams as FrameLayout.LayoutParams).bottomMargin = i.bottom + pad * 2
            teller.requestLayout()
            kantTopp = i.top + ui.dp(k, WaddleTokens.SPACE_12)
            kantBunn = i.bottom
            sider?.kanter(kantTopp, kantBunn)
            insets
        }
        setContentView(rot)
        window.setDecorFitsSystemWindows(false)
        window.insetsController?.run {
            val lys = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            setSystemBarsAppearance(if (ui.isDark(k)) 0 else lys, lys)
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val fra = savedInstanceState?.let { it.getInt("side") to it.getFloat("del") }
        ko.execute {
            val n = Pdf.navn(k, u)
            val r = runCatching { apne(u) }
            runOnUiThread {
                if (isDestroyed) {
                    r.getOrNull()?.lukk()
                    return@runOnUiThread
                }
                navn = n
                tittel.text = n
                r.onSuccess { visDokument(it, fra) }.onFailure {
                    melding.text = if (it is SecurityException && kanLeses(u)) "Fila har passord. Den kan ikke åpnes her." else if (it is SecurityException) "Appen har ikke lenger tilgang til fila. Åpne den på nytt fra PDF." else "Fila kan ikke åpnes. Den er kanskje skadet eller flyttet."
                }
            }
        }
    }

    private var kantTopp = 0
    private var kantBunn = 0

    open fun apne(u: Uri): Dokument = Pdf.apne(this, u)

    private fun kanLeses(u: Uri) = runCatching { contentResolver.openFileDescriptor(u, "r")!!.close() }.isSuccess

    private fun knapp(ikon: String, beskrivelse: String, trykk: () -> Unit) = WaddleUi.icon(this, ikon).apply {
        val side = WaddleUi.dp(context, WaddleTokens.SPACE_12)
        val pad = WaddleUi.dp(context, WaddleTokens.SPACE_3)
        layoutParams = LinearLayout.LayoutParams(side, side)
        setPadding(pad, pad, pad, pad)
        contentDescription = beskrivelse
        Deler.klikkbar(this, trykk)
    }

    private fun visDokument(d: Dokument, fra: Pair<Int, Float>?) {
        if (d.storrelser.isEmpty()) {
            d.lukk()
            melding.text = "Fila har ingen sider."
            return
        }
        dok = d
        huskes = Nylige.kanHuskes(this, uri!!)
        melding.visibility = View.GONE
        teller.visibility = View.VISIBLE
        val s = Sider(this, d, ko, { rammer(topp.visibility != View.VISIBLE) }) { i ->
            teller.text = "${i + 1} / ${d.storrelser.size}"
            teller.contentDescription = "Side ${i + 1} av ${d.storrelser.size}. Trykk for å gå til en side."
        }
        s.kanter(kantTopp, kantBunn)
        s.snudd = Nylige.snudd(this)
        visMaane()
        val start = fra ?: Nylige.finn(this, uri!!)?.let { it.side to it.del }
        if (start != null) s.ga(start.first, start.second)
        sider = s
        rot.addView(s, 0, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    private fun rammer(pa: Boolean) {
        topp.visibility = if (pa) View.VISIBLE else View.GONE
        teller.visibility = topp.visibility
        window.insetsController?.run { if (pa) show(WindowInsets.Type.systemBars()) else hide(WindowInsets.Type.systemBars()) }
    }

    private fun visMaane() {
        val pa = Nylige.snudd(this)
        maane.imageTintList = android.content.res.ColorStateList.valueOf(WaddleUi.palette(this).let { if (pa) it.accent else it.text })
        maane.contentDescription = if (pa) "Lyse sider" else "Mørke sider"
    }

    private fun snu() {
        Nylige.settSnudd(this, !Nylige.snudd(this))
        sider?.snudd = Nylige.snudd(this)
        visMaane()
    }

    private fun hopp() {
        val d = dok ?: return
        val felt = Deler.felt(this, "1 til ${d.storrelser.size}").apply { inputType = InputType.TYPE_CLASS_NUMBER }
        AlertDialog.Builder(this)
            .setTitle("Gå til side")
            .setView(FrameLayout(this).apply {
                val pad = WaddleUi.dp(context, WaddleTokens.SPACE_4)
                setPadding(pad, pad, pad, 0)
                addView(felt)
            })
            .setPositiveButton("Gå") { _, _ -> felt.text.toString().toIntOrNull()?.let { sider?.ga(it.coerceIn(1, d.storrelser.size) - 1) } }
            .setNegativeButton("Avbryt", null)
            .show()
        felt.requestFocus()
    }

    private fun del() {
        val u = uri ?: return
        val i = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = ClipData(null, arrayOf("application/pdf"), ClipData.Item(u))
        runCatching { startActivity(Intent.createChooser(i, null)) }.onFailure { android.widget.Toast.makeText(this, "Appen du åpnet fila fra, lar den ikke deles videre.", android.widget.Toast.LENGTH_LONG).show() }
    }

    override fun onSaveInstanceState(ut: Bundle) {
        super.onSaveInstanceState(ut)
        sider?.plass()?.let { (s, d) ->
            ut.putInt("side", s)
            ut.putFloat("del", d)
        }
    }

    override fun onPause() {
        super.onPause()
        val s = sider ?: return
        val (side, del) = s.plass()
        if (huskes) Nylige.husk(this, Nylig(uri.toString(), navn, side, del, dok!!.storrelser.size))
    }

    override fun onDestroy() {
        super.onDestroy()
        sider?.slipp()
        ko.execute { dok?.lukk() }
        ko.shutdown()
    }
}
