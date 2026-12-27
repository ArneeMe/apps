package me.arnee.nett

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.TypedValue
import android.view.View
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi

class Graf(context: Context, private val band: Band, private val alle: List<Wifi>, private val mitt: String?) : View(context) {
    private val p = WaddleUi.palette(context)
    private val strek = WaddleUi.dp(context, WaddleTokens.BORDER_WIDTH).toFloat()
    private val luft = WaddleUi.dp(context, WaddleTokens.SPACE_1).toFloat()
    private val linje = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strek
    }
    private val flate = Paint()
    private val tekst = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = WaddleUi.font(context)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, WaddleTokens.TEXT_SM, resources.displayMetrics)
    }

    init {
        contentDescription = "Kanaler på ${band.navn}. Lista under viser det samme."
    }

    override fun onDraw(c: Canvas) {
        val venstre = tekst.measureText("-90") + luft * 2
        val hoyre = width.toFloat() - luft
        val topp = tekst.textSize + luft * 2
        val bunn = height - tekst.textSize - luft * 2
        fun x(mhz: Int) = venstre + (mhz - band.fra).toFloat() / (band.til - band.fra) * (hoyre - venstre)
        fun y(dbm: Int) = bunn - (dbm.coerceIn(-95, -25) + 95) / 70f * (bunn - topp)
        tekst.color = p.muted
        linje.color = p.border
        linje.strokeWidth = strek / 2
        for (dbm in listOf(-90, -70, -50, -30)) {
            tekst.textAlign = Paint.Align.LEFT
            c.drawText("$dbm", 0f, y(dbm) + tekst.textSize / 3, tekst)
            c.drawLine(venstre, y(dbm), hoyre, y(dbm), linje)
        }
        linje.strokeWidth = strek
        c.drawLine(venstre, bunn, hoyre, bunn, linje)
        tekst.textAlign = Paint.Align.CENTER
        Kanaler.merker(band).forEach { c.drawText("$it", x(Kanaler.mhz(band, it)).coerceAtMost(hoyre - tekst.measureText("$it") / 2), height - luft, tekst) }
        val nett = alle.filter { it.band == band }
        nett.sortedBy { it.bssid.equals(mitt, true) }.forEach { w ->
            val eget = w.bssid.equals(mitt, true)
            val skra = (x(w.til) - x(w.fra)) / 8
            val form = Path().apply {
                moveTo(x(w.fra), bunn)
                lineTo(x(w.fra) + skra, y(w.dbm))
                lineTo(x(w.til) - skra, y(w.dbm))
                lineTo(x(w.til), bunn)
            }
            flate.color = if (eget) p.accent else p.muted
            flate.alpha = if (eget) 70 else 20
            c.drawPath(form, flate)
            linje.color = if (eget) p.accent else p.muted
            c.drawPath(form, linje)
        }
        val brukt = ArrayList<FloatArray>()
        nett.filter { it.navn.isNotEmpty() }.sortedByDescending { if (it.bssid.equals(mitt, true)) 0 else it.dbm }.distinctBy { it.navn }.forEach { w ->
            if (brukt.size >= 4) return@forEach
            val navn = if (w.navn.length > 14) w.navn.take(13) + "…" else w.navn
            val b = tekst.measureText(navn)
            val midt = x(w.senter).coerceIn(venstre + b / 2, hoyre - b / 2)
            val grunn = y(w.dbm) - luft
            val boks = floatArrayOf(midt - b / 2 - luft, grunn - tekst.textSize, midt + b / 2 + luft, grunn + luft)
            if (brukt.any { it[0] < boks[2] && it[2] > boks[0] && it[1] < boks[3] && it[3] > boks[1] }) return@forEach
            brukt += boks
            flate.color = p.surface
            flate.alpha = 220
            c.drawRect(boks[0], boks[1], boks[2], boks[3], flate)
            tekst.color = p.text
            tekst.typeface = WaddleUi.font(context, w.bssid.equals(mitt, true))
            c.drawText(navn, midt, grunn, tekst)
            tekst.typeface = WaddleUi.font(context)
        }
    }
}
