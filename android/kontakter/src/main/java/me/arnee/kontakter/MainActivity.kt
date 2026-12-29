package me.arnee.kontakter

import android.content.ContentUris
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import java.util.concurrent.Executors
import me.arnee.design.WaddleTokens
import me.arnee.felles.Deler

class MainActivity : Grunn() {
    private sealed class Linje {
        class Tittel(val tekst: String) : Linje()
        class En(val kort: Kort) : Linje()
    }

    private enum class Velger { INGEN, KONTAKT, NUMMER, EPOST, LEGGTIL }

    private var alle: List<Kort>? = null
    private var linjer: List<Linje> = emptyList()
    private var startet = false
    private var foreldet = true
    private lateinit var sok: android.widget.EditText
    private lateinit var tomt: TextView
    private val bilder = LruCache<Long, Bitmap>(300)
    private val bildeko = Executors.newFixedThreadPool(2)
    private val vakt = object : ContentObserver(Handler(Looper.getMainLooper())) {
        private val hent = Runnable { hent() }
        override fun onChange(selv: Boolean) {
            foreldet = true
            window.decorView.removeCallbacks(hent)
            window.decorView.postDelayed(hent, 400)
        }
    }

    private val velger by lazy {
        val type = intent.resolveType(this).orEmpty()
        when (intent.action) {
            Intent.ACTION_PICK, Intent.ACTION_GET_CONTENT -> if (type.endsWith("/phone_v2")) Velger.NUMMER else if (type.endsWith("/email_v2")) Velger.EPOST else Velger.KONTAKT
            Intent.ACTION_INSERT_OR_EDIT -> Velger.LEGGTIL
            else -> Velger.INGEN
        }
    }

    override fun erStartet() = startet

    override fun start() {
        startet = true
        val k = this
        val p = ui.palette(k)
        sok = Deler.felt(k, "Søk").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable) = fyll()
            })
        }
        tomt = ui.text(k, "", muted = true)
        val tittel = when (velger) {
            Velger.INGEN -> "Kontakter"
            Velger.LEGGTIL -> "Legg til i"
            Velger.NUMMER -> "Velg nummer"
            Velger.EPOST -> "Velg e-post"
            Velger.KONTAKT -> "Velg kontakt"
        }
        val rot = ui.column(k).apply {
            setBackgroundColor(p.bg)
            addView(if (velger == Velger.INGEN) hode(tittel, knapp("sliders", "Rydd, eksporter og importer") { startActivity(Intent(k, FlyttActivity::class.java)) }, knapp("plus", "Ny kontakt") { startActivity(Intent(k, RedigerActivity::class.java)) }) else hode(tittel), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(sok, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            if (velger == Velger.LEGGTIL) addView(ui.button(k, "Lag ny kontakt", primary = true) { rediger(null) }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(tomt, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(ListView(k).apply {
                divider = null
                isFastScrollEnabled = true
                clipToPadding = false
                adapter = rader
                setOnItemClickListener { _, _, i, _ -> (linjer.getOrNull(i) as? Linje.En)?.let { trykk(it.kort) } }
            }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            val pad = dp(WaddleTokens.SPACE_4)
            setPadding(pad, pad, pad, 0)
            setOnApplyWindowInsetsListener { v, i ->
                val b = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(pad + b.left, pad + b.top, pad + b.right, maxOf(b.bottom, i.getInsets(WindowInsets.Type.ime()).bottom))
                i
            }
        }
        setContentView(rot)
        window.setDecorFitsSystemWindows(false)
        val lys = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (ui.isDark(k)) 0 else lys, lys)
        contentResolver.registerContentObserver(ContactsContract.AUTHORITY_URI, true, vakt)
        fyll()
        hent()
    }

    override fun onDestroy() {
        super.onDestroy()
        contentResolver.unregisterContentObserver(vakt)
        bildeko.shutdown()
    }

    private fun hent() {
        if (!foreldet) return
        foreldet = false
        bak({ lager.kort() }) { r ->
            r.onSuccess {
                bilder.evictAll()
                alle = it
                fyll()
            }.onFailure { tomt.text = "Fikk ikke lest kontaktene." }
        }
    }

    private fun fyll() {
        val a = alle
        val q = sok.text.toString()
        val treff = a.orEmpty().filter { (velger != Velger.NUMMER || it.numre.isNotEmpty()) && (velger != Velger.EPOST || it.eposter.isNotEmpty()) && it.treff(q) }
        val ut = ArrayList<Linje>()
        if (q.isBlank()) treff.filter { it.favoritt }.takeIf { it.isNotEmpty() }?.let { f ->
            ut += Linje.Tittel("Favoritter")
            f.forEach { ut += Linje.En(it) }
        }
        var bokstav = ""
        for (k in if (q.isBlank()) treff else treff.sortedBy { !it.navn.lowercase().split(' ').any { o -> o.startsWith(q.trim().lowercase()) } }) {
            val b = k.navn.first().uppercase().takeIf { it[0].isLetter() } ?: "#"
            if (b != bokstav && q.isBlank()) {
                bokstav = b
                ut += Linje.Tittel(b)
            }
            ut += Linje.En(k)
        }
        linjer = ut
        rader.notifyDataSetChanged()
        tomt.text = if (a == null) "Leser kontaktene …" else if (a.isEmpty()) "Ingen kontakter ennå. Trykk på pluss, eller importer en fil." else "Ingen treff."
        tomt.visibility = if (ut.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun trykk(k: Kort) {
        when (velger) {
            Velger.INGEN -> startActivity(Intent(this, KontaktActivity::class.java).setAction(Intent.ACTION_VIEW).setData(lager.uri(k.id, k.nokkel)))
            Velger.LEGGTIL -> rediger(k)
            Velger.KONTAKT -> svar(lager.uri(k.id, k.nokkel))
            Velger.NUMMER -> velgRad(k, Phone.CONTENT_URI, Phone.CONTENT_ITEM_TYPE)
            Velger.EPOST -> velgRad(k, Email.CONTENT_URI, Email.CONTENT_ITEM_TYPE)
        }
    }

    private fun rediger(k: Kort?) {
        startActivity(Intent(this, RedigerActivity::class.java).setAction(if (k == null) Intent.ACTION_INSERT else Intent.ACTION_EDIT).apply {
            if (k != null) data = lager.uri(k.id, k.nokkel)
            intent.extras?.let { putExtras(it) }
        })
        finish()
    }

    private fun velgRad(k: Kort, kilde: Uri, mime: String) {
        val valg = ArrayList<Pair<Long, String>>()
        contentResolver.query(kilde, arrayOf("_id", "data1"), "contact_id=${k.id}", null, null)?.use { c -> while (c.moveToNext()) valg += c.getLong(0) to c.getString(1).orEmpty() }
        fun ferdig(id: Long) = svar(ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, id), mime)
        val ulike = valg.distinctBy { if (mime == Phone.CONTENT_ITEM_TYPE) Nummer.kjerne(it.second) else it.second }
        if (ulike.size == 1) return ferdig(ulike[0].first)
        android.app.AlertDialog.Builder(this).setTitle(k.navn).setItems(ulike.map { it.second }.toTypedArray()) { _, i -> ferdig(ulike[i].first) }.show()
    }

    private fun svar(uri: Uri, mime: String? = null) {
        setResult(RESULT_OK, Intent().setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        finish()
    }

    private class Holder(val bokstaver: TextView, val bilde: ImageView, val navn: TextView, val detalj: TextView) {
        var id = 0L
    }

    private val rader = object : BaseAdapter() {
        override fun getCount() = linjer.size
        override fun getItem(i: Int) = linjer[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getViewTypeCount() = 2
        override fun getItemViewType(i: Int) = if (linjer[i] is Linje.En) 1 else 0
        override fun isEnabled(i: Int) = linjer[i] is Linje.En
        override fun areAllItemsEnabled() = false

        override fun getView(i: Int, gammel: View?, eier: ViewGroup): View = when (val l = linjer[i]) {
            is Linje.Tittel -> ((gammel as? TextView) ?: ui.text(this@MainActivity, "", WaddleTokens.TEXT_SM, bold = true, muted = true).apply { setPadding(0, dp(WaddleTokens.SPACE_4), 0, dp(WaddleTokens.SPACE_1)) }).apply { text = l.tekst }
            is Linje.En -> (gammel ?: lag()).apply { vis(tag as Holder, l.kort) }
        }

        private fun lag(): View {
            val plate = plate(40, "", null)
            val navn = ui.text(this@MainActivity, "")
            val detalj = ui.text(this@MainActivity, "", WaddleTokens.TEXT_SM, muted = true)
            for (t in listOf(navn, detalj)) {
                t.isSingleLine = true
                t.ellipsize = TextUtils.TruncateAt.END
            }
            return ui.row(this@MainActivity, WaddleTokens.SPACE_3).apply {
                minimumHeight = dp(60)
                addView(plate)
                addView(ui.column(context, 0).apply {
                    addView(navn)
                    addView(detalj)
                }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                tag = Holder((plate as FrameLayout).getChildAt(0) as TextView, plate.getChildAt(1) as ImageView, navn, detalj)
            }
        }

        private fun vis(h: Holder, k: Kort) {
            h.id = k.id
            h.bokstaver.text = initialer(k.navn)
            h.navn.text = k.navn
            h.detalj.text = (if (velger == Velger.EPOST) k.eposter else k.numre.map { Nummer.pent(it) } + k.eposter).filter { it != k.navn }.let { it.firstOrNull().orEmpty() + if (it.size > 1) " +${it.size - 1}" else "" }
            h.detalj.visibility = if (h.detalj.text.isEmpty()) View.GONE else View.VISIBLE
            h.bilde.setImageBitmap(bilder[k.id])
            if (k.bilde != null && bilder[k.id] == null && !bildeko.isShutdown) bildeko.execute {
                val b = lager.bilde(k.id, false)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } ?: return@execute
                runOnUiThread {
                    bilder.put(k.id, b)
                    if (h.id == k.id) h.bilde.setImageBitmap(b)
                }
            }
        }
    }
}
