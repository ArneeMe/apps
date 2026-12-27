package me.arnee.galleri

import android.app.AlertDialog
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MainActivity : Side() {
    private val mappe by lazy { intent.getStringExtra("mappe") ?: Media.ALLE }
    private val kurv get() = mappe == Media.PAPIRKURV
    private lateinit var topp: LinearLayout
    private lateinit var info: LinearLayout
    private lateinit var liste: ListView
    private lateinit var bunn: LinearLayout
    private var filer: List<Fil>? = null
    private var rader: List<Rad> = emptyList()
    private val valgte = LinkedHashSet<Uri>()
    private val hoved = Handler(Looper.getMainLooper())
    private var nektet = false
    private val vakt = object : ContentObserver(hoved) {
        override fun onChange(selv: Boolean) {
            hoved.removeCallbacks(les)
            hoved.postDelayed(les, 500)
        }
    }
    private val les = Runnable { last() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = WaddleUi
        val k = this
        val pad = ui.dp(k, WaddleTokens.SPACE_4)
        topp = ui.row(k).apply { setPadding(pad, pad, pad / 2, pad / 2) }
        info = ui.column(k).apply { setPadding(pad, pad / 2, pad, pad) }
        bunn = ui.row(k).apply {
            setPadding(pad, pad / 2, pad, pad / 2)
            visibility = View.GONE
        }
        liste = ListView(k).apply {
            divider = null
            selector = android.graphics.drawable.ColorDrawable(0)
            isFastScrollEnabled = true
            adapter = bilder
        }
        vis(ui.column(k, 0).apply {
            addView(topp, BRED)
            addView(info, BRED)
            addView(liste, REST)
            addView(bunn, BRED)
        })
        visTopp()
        if (!Media.noe(k)) requestPermissions(Media.onsket(), 1)
    }

    override fun onStart() {
        super.onStart()
        contentResolver.registerContentObserver(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), true, vakt)
        last()
    }

    override fun onStop() {
        super.onStop()
        contentResolver.unregisterContentObserver(vakt)
        hoved.removeCallbacks(les)
    }

    override fun onRequestPermissionsResult(kode: Int, tillatelser: Array<out String>, svar: IntArray) {
        super.onRequestPermissionsResult(kode, tillatelser, svar)
        nektet = !Media.alt(this)
        last()
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (valgte.isEmpty()) super.onBackPressed() else velgIngen()
    }

    private fun last() {
        if (!Media.noe(this)) return visInfo()
        hent({ Media.velg(Media.hent(this, kurv), mappe).let { it to Media.rader(it) } }) { (f, r) ->
            val gjort = f == filer
            filer = f
            rader = r
            valgte.retainAll(f.map { it.uri }.toSet())
            if (!gjort) bilder.notifyDataSetChanged()
            visInfo()
            visTopp()
        }
    }

    private fun tilgang() {
        if (nektet && Media.onsket().none { shouldShowRequestPermissionRationale(it) }) startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        else requestPermissions(Media.onsket(), 1)
    }

    private fun visInfo() {
        val ui = WaddleUi
        val k = this
        info.removeAllViews()
        when {
            !Media.noe(k) -> {
                info.addView(ui.text(k, "Galleri må få lese bilder og video på telefonen for å vise dem. Ingenting sendes noe sted.", muted = true))
                info.addView(ui.button(k, "Gi tilgang", primary = true) { tilgang() })
            }
            !Media.alt(k) -> info.addView(ui.button(k, "Viser bare de du har valgt. Vis alle") { tilgang() })
            filer?.isEmpty() == true -> info.addView(ui.text(k, if (kurv) "Papirkurven er tom." else "Ingen bilder eller video her.", muted = true))
            kurv -> info.addView(ui.text(k, "Android sletter dem for godt etter omtrent 30 dager.", WaddleTokens.TEXT_SM, muted = true))
        }
        info.visibility = if (info.childCount == 0) View.GONE else View.VISIBLE
    }

    private fun visTopp() {
        val ui = WaddleUi
        val k = this
        val velger = valgte.isNotEmpty()
        topp.removeAllViews()
        topp.addView(Deler.pingvin(k))
        topp.addView(ui.text(k, if (velger) "${valgte.size} valgt" else intent.getStringExtra("navn") ?: "Galleri", WaddleTokens.TEXT_LG, bold = true).apply { isSingleLine = true }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (velger) topp.addView(knapp("close", "Velg ingen") { velgIngen() })
        else if (mappe == Media.ALLE) topp.addView(knapp("folder", "Mapper") { startActivity(Intent(k, MapperActivity::class.java)) })
        bunn.visibility = if (velger) View.VISIBLE else View.GONE
        bunn.removeAllViews()
        if (!velger) return
        fun legg(navn: String, trykk: (List<Fil>) -> Unit) = bunn.addView(ui.button(k, navn) { trykk(filer.orEmpty().filter { it.uri in valgte }) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (kurv) {
            legg("Hent tilbake") { flytt(it, false) { velgIngen(); last() } }
            legg("Slett for godt") { slettForGodt(it) { velgIngen(); last() } }
        } else {
            legg("Del") { del(it) }
            legg("Slett") { flytt(it, true) { velgIngen(); last() } }
        }
    }

    private fun velgIngen() {
        valgte.clear()
        visTopp()
        bilder.notifyDataSetChanged()
    }

    private fun bytt(f: Fil) {
        if (!valgte.remove(f.uri)) valgte.add(f.uri)
        visTopp()
        bilder.notifyDataSetChanged()
    }

    private fun trykk(f: Fil) {
        if (valgte.isNotEmpty()) return bytt(f)
        if (kurv) {
            AlertDialog.Builder(this).setItems(arrayOf("Hent tilbake", "Slett for godt")) { _, i ->
                if (i == 0) flytt(listOf(f), false) { last() } else slettForGodt(listOf(f)) { last() }
            }.show()
            return
        }
        startActivity(Intent(this, VisActivity::class.java).putExtra("mappe", mappe).putExtra("uri", f.uri.toString()))
    }

    private inner class Rute(val ramme: FrameLayout, val bilde: ImageView, val tid: TextView, val merke: ImageView)

    private val bilder = object : BaseAdapter() {
        override fun getCount() = rader.size
        override fun getItem(i: Int) = rader[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getViewTypeCount() = 2
        override fun getItemViewType(i: Int) = if (rader[i] is Rad.Tittel) 0 else 1
        override fun isEnabled(i: Int) = false

        override fun getView(i: Int, gammel: View?, eier: ViewGroup): View = when (val r = rader[i]) {
            is Rad.Tittel -> (gammel as? TextView ?: tittel()).apply { text = r.tekst }
            is Rad.Bilder -> (gammel as? LinearLayout ?: rad(eier.width)).apply { fyll(this, r.filer) }
        }
    }

    private fun tittel() = WaddleUi.text(this, "", bold = true).apply {
        val pad = WaddleUi.dp(context, WaddleTokens.SPACE_4)
        setPadding(pad, pad, pad, pad / 2)
    }

    private fun rad(bredde: Int): LinearLayout {
        val ui = WaddleUi
        val k = this
        val luft = ui.dp(k, WaddleTokens.BORDER_WIDTH)
        val side = ((if (bredde > 0) bredde else resources.displayMetrics.widthPixels) - luft * (Media.KOLONNER - 1)) / Media.KOLONNER
        val p = ui.palette(k)
        return LinearLayout(k).apply {
            setPadding(0, 0, 0, luft)
            tag = List(Media.KOLONNER) { n ->
                val bilde = ImageView(k).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setBackgroundColor(p.surface)
                }
                val tid = ui.text(k, "", WaddleTokens.TEXT_SM, bold = true).apply {
                    val pad = ui.dp(k, WaddleTokens.SPACE_1)
                    setPadding(pad, 0, pad, 0)
                    setTextColor(WaddleTokens.Dark.TEXT)
                    setBackgroundColor(Film.SLOR)
                }
                val merke = ui.icon(k, "check", color = p.onAccent).apply { setBackgroundColor(p.accent) }
                val ramme = FrameLayout(k).apply {
                    addView(bilde, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                    addView(tid, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.END))
                    addView(merke, FrameLayout.LayoutParams(ui.dp(k, WaddleTokens.SPACE_6), ui.dp(k, WaddleTokens.SPACE_6), Gravity.TOP or Gravity.START))
                }
                addView(ramme, LinearLayout.LayoutParams(side, side).apply { if (n > 0) marginStart = luft })
                Rute(ramme, bilde, tid, merke)
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun fyll(rad: LinearLayout, filer: List<Fil>) {
        (rad.tag as List<Rute>).forEachIndexed { i, r ->
            val f = filer.getOrNull(i)
            r.ramme.visibility = if (f == null) View.INVISIBLE else View.VISIBLE
            if (f == null) {
                r.bilde.tag = null
                r.bilde.setImageBitmap(null)
                return@forEachIndexed
            }
            Smaa.vis(r.bilde, f, r.ramme.layoutParams.width)
            r.tid.visibility = if (f.video) View.VISIBLE else View.GONE
            r.tid.text = Media.varighet(f.varighet)
            val valgt = f.uri in valgte
            r.merke.visibility = if (valgt) View.VISIBLE else View.GONE
            r.bilde.alpha = if (valgt) 0.5f else 1f
            r.ramme.isSelected = valgt
            r.ramme.contentDescription = "${if (f.video) "Video" else "Bilde"}, ${Media.dato(f.tid)}"
            r.ramme.setOnClickListener { trykk(f) }
            r.ramme.setOnLongClickListener {
                bytt(f)
                true
            }
        }
    }
}
