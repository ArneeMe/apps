package me.arnee.hjem

import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.KeyEvent

object Lyd {
    private fun am(k: Context) = k.getSystemService(AudioManager::class.java)

    fun trinn(k: Context) = am(k).run { getStreamVolume(AudioManager.STREAM_MUSIC) to getStreamMaxVolume(AudioManager.STREAM_MUSIC) }

    fun prosent(k: Context) = trinn(k).let { (a, b) -> "${Math.round(a * 100f / maxOf(1, b))} %" }

    fun endre(k: Context, opp: Boolean) {
        val maks = trinn(k).second
        repeat(maxOf(1, maks / 15)) { runCatching { am(k).adjustStreamVolume(AudioManager.STREAM_MUSIC, if (opp) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0) } }
    }

    fun spiller(k: Context) = am(k).isMusicActive

    fun tast(k: Context, kode: Int) {
        am(k).dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, kode))
        am(k).dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, kode))
    }

    fun meny(k: Context): Intent = Intent(Settings.Panel.ACTION_VOLUME).takeIf { it.resolveActivity(k.packageManager) != null } ?: Intent(Settings.ACTION_SOUND_SETTINGS)

    val FLISER = listOf(Triple(LydNed::class.java, "Lyd ned", R.drawable.ic_minus), Triple(LydOpp::class.java, "Lyd opp", R.drawable.ic_plus), Triple(LydMeny::class.java, "Lydmeny", R.drawable.ic_volume_2))

    fun leggTilFliser(k: Context, ferdig: () -> Unit) {
        if (Build.VERSION.SDK_INT < 33) return ferdig()
        fun neste(i: Int) {
            val (klasse, navn, ikon) = FLISER.getOrNull(i) ?: return ferdig()
            k.getSystemService(StatusBarManager::class.java).requestAddTileService(ComponentName(k, klasse), navn, Icon.createWithResource(k, ikon), k.mainExecutor) { neste(i + 1) }
        }
        neste(0)
    }
}

abstract class LydFlis : TileService() {
    protected fun vis() {
        val t = qsTile ?: return
        t.state = Tile.STATE_INACTIVE
        t.subtitle = Lyd.prosent(this)
        t.updateTile()
    }

    override fun onStartListening() = vis()
}

class LydNed : LydFlis() {
    override fun onClick() {
        Lyd.endre(this, false)
        vis()
    }
}

class LydOpp : LydFlis() {
    override fun onClick() {
        Lyd.endre(this, true)
        vis()
    }
}

class LydMeny : LydFlis() {
    override fun onClick() {
        val i = Lyd.meny(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE)) else @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated") startActivityAndCollapse(i)
    }
}

class Spiller(private val k: Context, private val pakke: String) {
    private var leser: MediaBrowser? = null
    private var styring: MediaController? = null

    val spiller: Boolean?
        get() = styring?.playbackState?.state?.let { it == PlaybackState.STATE_PLAYING || it == PlaybackState.STATE_BUFFERING || it == PlaybackState.STATE_CONNECTING }

    private fun med(gjor: (MediaController?) -> Unit) {
        styring?.let { return gjor(it) }
        slutt()
        val tjeneste = k.packageManager.queryIntentServices(Intent("android.media.browse.MediaBrowserService").setPackage(pakke), 0).firstOrNull()?.serviceInfo ?: return gjor(null)
        var svart = false
        fun svar(c: MediaController?) {
            if (svart) return
            svart = true
            styring = c
            gjor(c)
        }
        leser = runCatching {
            MediaBrowser(k, ComponentName(tjeneste.packageName, tjeneste.name), object : MediaBrowser.ConnectionCallback() {
                override fun onConnected() = svar(runCatching { MediaController(k, leser!!.sessionToken) }.getOrNull())
                override fun onConnectionFailed() = svar(null)
                override fun onConnectionSuspended() {
                    styring = null
                }
            }, null).also { it.connect() }
        }.getOrNull() ?: return svar(null)
    }

    private fun knapp(kode: Int) {
        val mottaker = k.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(pakke), 0).firstOrNull()?.activityInfo ?: return
        for (h in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) runCatching {
            k.sendBroadcast(Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(ComponentName(mottaker.packageName, mottaker.name)).putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(h, kode)))
        }
    }

    fun spill() = med { c -> if (c != null) c.transportControls.play() else knapp(KeyEvent.KEYCODE_MEDIA_PLAY) }

    fun pause() = med { c -> if (c != null) c.transportControls.pause() else knapp(KeyEvent.KEYCODE_MEDIA_PAUSE) }

    fun neste() = med { c -> if (c != null) c.transportControls.skipToNext() else knapp(KeyEvent.KEYCODE_MEDIA_NEXT) }

    fun slutt() {
        runCatching { leser?.disconnect() }
        leser = null
        styring = null
    }
}
