package me.arnee.galleri

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class MapperActivity : Side() {
    private var mapper: List<Mappe>? = null

    override fun onStart() {
        super.onStart()
        visMapper()
        hent({
            val alle = Media.hent(this)
            val video = alle.filter { it.video }
            listOf(Mappe(Media.VIDEO, "Video", video.size, video.firstOrNull())) + Media.mapper(alle)
        }) {
            mapper = it
            visMapper()
        }
    }

    private fun visMapper() {
        val ui = WaddleUi
        val k = this
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_3).apply {
            addView(Deler.tittel(k, "Mapper"))
            mapper?.forEach { addView(rad(it)) }
            if (mapper != null) addView(Deler.klikkbar(ui.listRow(k, "Papirkurv", iconName = "trash")) { apne(Media.PAPIRKURV, "Papirkurv") })
        })
    }

    private fun apne(id: String, navn: String) = startActivity(Intent(this, MainActivity::class.java).putExtra("mappe", id).putExtra("navn", navn))

    private fun rad(m: Mappe): View = WaddleUi.row(this, WaddleTokens.SPACE_3).apply {
        val ui = WaddleUi
        val k = this@MapperActivity
        val side = ui.dp(k, WaddleTokens.SPACE_12 + WaddleTokens.SPACE_4)
        addView(ImageView(k).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(ui.palette(k).surface)
            m.forside?.let { Smaa.vis(this, it, side) }
        }, LinearLayout.LayoutParams(side, side))
        addView(ui.column(k, WaddleTokens.SPACE_1).apply {
            addView(ui.text(k, m.navn))
            addView(ui.text(k, "${m.antall}", WaddleTokens.TEXT_SM, muted = true))
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        Deler.klikkbar(this) { apne(m.id, m.navn) }
    }
}
