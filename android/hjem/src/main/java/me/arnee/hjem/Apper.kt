package me.arnee.hjem

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.Telephony
import java.text.Collator
import java.util.Locale
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import org.json.JSONObject

class App(val navn: String, val komponent: ComponentName, val bruker: UserHandle, val nokkel: String, private val plate: Plate) {
    fun ikon() = plate.kopi()
    val pakke: String get() = komponent.packageName
    val bokstav get() = navn.trim().firstOrNull()?.uppercase() ?: "#"
}

object Apper {
    private var ikoner: JSONObject? = null

    fun hent(k: Context): List<App> {
        val la = k.getSystemService(LauncherApps::class.java)
        val um = k.getSystemService(UserManager::class.java)
        val kart = ikoner ?: runCatching { JSONObject(k.assets.open("ikoner.json").bufferedReader().use { it.readText() }) }.getOrDefault(JSONObject()).also { ikoner = it }
        val meg = Process.myUserHandle()
        val ordne = Collator.getInstance(Locale.forLanguageTag("nb-NO"))
        return la.profiles.flatMap { p ->
            la.getActivityList(null, p).filter { it.componentName.packageName != k.packageName }.map { a ->
                val c = a.componentName
                val valg = kart.optJSONArray(c.packageName)
                val navn = a.label.toString().ifBlank { c.packageName }
                App(
                    if (p == meg) navn else "$navn (jobb)", c, p, "${c.flattenToShortString()}#${um.getSerialNumberForUser(p)}",
                    Plate.lag(k, valg?.optString(0), valg?.optString(1)?.let { runCatching { Color.parseColor(it) }.getOrNull() }) { runCatching { a.getIcon(0) }.getOrNull() },
                )
            }
        }.sortedWith { a, b -> ordne.compare(a.navn, b.navn) }
    }

    fun forstegang(k: Context, alle: List<App>): List<String> {
        val pm = k.packageManager
        fun pakke(p: String?) = alle.firstOrNull { it.pakke == p }?.nokkel
        fun kjent(vararg p: String) = p.firstNotNullOfOrNull { pakke(it) }
        val telefon = pakke(pm.resolveActivity(Intent(Intent.ACTION_DIAL), 0)?.activityInfo?.packageName) ?: kjent("me.arnee.telefon", "com.android.dialer")
        val sms = pakke(runCatching { Telephony.Sms.getDefaultSmsPackage(k) }.getOrNull()) ?: kjent("me.arnee.sms", "foundation.e.message")
        val nett = pakke(pm.resolveActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org")), 0)?.activityInfo?.packageName) ?: kjent("com.vivaldi.browser", "org.mozilla.firefox", "foundation.e.browser")
        val over = listOfNotNull(kjent("com.spotify.music"), kjent("com.Slack"), kjent("com.anthropic.claude"), kjent("ch.protonmail.android", "foundation.e.mail"), kjent("me.arnee.avganger"), kjent("me.arnee.galleri"))
        return (over.take(4) + listOfNotNull(telefon, sms, kjent("org.thoughtcrime.securesms"), nett)).distinct().take(8)
    }
}

class Plate private constructor(private val k: Context, private val farge: Int?, private val eget: Drawable?, private val bilde: Drawable?) : Drawable() {
    private val maling = Paint()
    fun kopi() = Plate(k, farge, eget, bilde)

    var trykket = false
        set(v) {
            field = v
            invalidateSelf()
        }

    override fun draw(c: Canvas) {
        val b = bounds
        val s = b.width() / 52f
        val kant = maxOf(1f, WaddleUi.dp(k, WaddleTokens.BORDER_WIDTH).toFloat())
        maling.color = if (trykket) WaddleTokens.Dark.ACCENT else Farger.PLATEKANT
        c.drawRect(b, maling)
        maling.color = if (trykket) WaddleTokens.Dark.ACCENT else WaddleTokens.Dark.BG
        c.drawRect(b.left + kant, b.top + kant, b.right - kant, b.bottom - kant, maling)
        val side = ((if (eget != null) 24 else 32) * s).toInt()
        val x = b.centerX() - side / 2
        val y = b.centerY() - side / 2 - (if (eget != null) (3 * s).toInt() else 0)
        eget?.setTint(if (trykket) WaddleTokens.Dark.ON_ACCENT else WaddleTokens.Dark.PENGUIN_PAPER)
        bilde?.setBounds(x, y, x + side, y + side)
        bilde?.draw(c)
        if (eget != null) {
            maling.color = farge ?: WaddleTokens.Dark.MUTED
            c.drawRect(b.left + 12 * s, b.bottom - 9 * s, b.right - 12 * s, b.bottom - 6 * s, maling)
        }
    }

    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE

    companion object {
        fun lag(k: Context, symbol: String?, farge: Int?, ekte: () -> Drawable?): Plate {
            val eget = symbol?.let { k.resources.getIdentifier("ic_" + it.replace('-', '_'), "drawable", k.packageName) }?.takeIf { it != 0 }?.let { k.getDrawable(it)?.mutate() }
            return Plate(k, farge, eget, eget ?: ekte())
        }
    }
}
