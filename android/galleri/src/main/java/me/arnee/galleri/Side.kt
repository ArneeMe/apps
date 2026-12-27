package me.arnee.galleri

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import java.util.concurrent.Executors
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

abstract class Side : Activity() {
    private var etter: (() -> Unit)? = null

    fun <T> hent(les: () -> T, svar: (T) -> Unit) {
        ko.execute {
            val r = runCatching(les)
            runOnUiThread { if (!isDestroyed) r.onSuccess(svar).onFailure { beskjed("Fikk ikke lest bildene.") } }
        }
    }

    fun beskjed(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    fun knapp(ikon: String, navn: String, trykk: () -> Unit): ImageView = WaddleUi.icon(this, ikon).apply {
        val side = WaddleUi.dp(context, WaddleTokens.SPACE_12)
        val pad = WaddleUi.dp(context, WaddleTokens.SPACE_3)
        layoutParams = LinearLayout.LayoutParams(side, side)
        setPadding(pad, pad, pad, pad)
        contentDescription = navn
        Deler.klikkbar(this, trykk)
    }

    fun vis(rot: View) {
        rot.setBackgroundColor(WaddleUi.palette(this).bg)
        rot.setOnApplyWindowInsetsListener { v, insets ->
            val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            v.setPadding(i.left, i.top, i.right, i.bottom)
            insets
        }
        setContentView(rot)
        val lys = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (WaddleUi.isDark(this)) 0 else lys, lys)
    }

    fun del(filer: List<Fil>) {
        if (filer.isEmpty()) return
        val uris = ArrayList(filer.map { it.uri })
        val type = if (filer.all { it.type == filer[0].type }) filer[0].type else if (filer.none { it.video }) "image/*" else if (filer.all { it.video }) "video/*" else "*/*"
        val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0]) else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        i.type = type
        i.clipData = ClipData(null, arrayOf(type), ClipData.Item(uris[0])).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(i, null))
    }

    fun flytt(filer: List<Fil>, iKurven: Boolean, ferdig: () -> Unit) = be(filer, ferdig) { MediaStore.createTrashRequest(contentResolver, it, iKurven) }

    fun slettForGodt(filer: List<Fil>, ferdig: () -> Unit) = be(filer, ferdig) { MediaStore.createDeleteRequest(contentResolver, it) }

    private fun be(filer: List<Fil>, ferdig: () -> Unit, lag: (List<Uri>) -> android.app.PendingIntent) {
        if (filer.isEmpty()) return
        if (filer.size > 2_000) return beskjed("Velg høyst 2000 om gangen.")
        runCatching {
            etter = ferdig
            startIntentSenderForResult(lag(filer.map { it.uri }).intentSender, ENDRE, null, 0, 0, 0)
        }.onFailure {
            etter = null
            beskjed("Får ikke endret denne fila.")
        }
    }

    override fun onActivityResult(kode: Int, resultat: Int, data: Intent?) {
        super.onActivityResult(kode, resultat, data)
        if (kode != ENDRE) return
        val e = etter
        etter = null
        if (resultat == RESULT_OK) e?.invoke()
    }

    companion object {
        private const val ENDRE = 50
        private val ko = Executors.newSingleThreadExecutor()
        val BRED get() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        val REST get() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
    }
}
