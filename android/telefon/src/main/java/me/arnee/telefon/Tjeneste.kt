package me.arnee.telefon

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import java.util.concurrent.CopyOnWriteArrayList

object Samtaler {
    val liste = CopyOnWriteArrayList<Call>()
    val lyttere = CopyOnWriteArrayList<() -> Unit>()
    var tjeneste: Tjeneste? = null
    var startet = HashMap<Call, Long>()

    @Suppress("DEPRECATION")
    fun tilstand(c: Call) = if (Build.VERSION.SDK_INT >= 31) c.details.state else c.state

    fun gjeldende(): Call? = liste.firstOrNull { tilstand(it) == Call.STATE_RINGING }
        ?: liste.firstOrNull { tilstand(it) == Call.STATE_ACTIVE || tilstand(it) == Call.STATE_DIALING || tilstand(it) == Call.STATE_CONNECTING }
        ?: liste.lastOrNull()

    fun nummer(c: Call) = c.details.handle?.schemeSpecificPart.orEmpty()

    fun endret() = lyttere.forEach { it() }

    @Suppress("DEPRECATION")
    fun lyd(): CallAudioState? = tjeneste?.callAudioState

    fun demp(av: Boolean) = tjeneste?.setMuted(av)

    @Suppress("DEPRECATION")
    fun hoyttaler(pa: Boolean) = tjeneste?.setAudioRoute(if (pa) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_WIRED_OR_EARPIECE)

    fun svar(c: Call) = c.answer(VideoProfile.STATE_AUDIO_ONLY)

    fun leggPa(c: Call) = if (tilstand(c) == Call.STATE_RINGING) c.reject(false, null) else c.disconnect()
}

class Tjeneste : InCallService() {
    private var ringetone: Ringtone? = null
    private var vibrator: Vibrator? = null

    private val tilbakekall = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            if (state == Call.STATE_ACTIVE) Samtaler.startet.putIfAbsent(call, System.currentTimeMillis())
            oppdater()
        }
    }

    override fun onCallAdded(call: Call) {
        Samtaler.tjeneste = this
        Samtaler.liste.add(call)
        call.registerCallback(tilbakekall)
        if (Samtaler.tilstand(call) == Call.STATE_ACTIVE) Samtaler.startet[call] = System.currentTimeMillis()
        if (Samtaler.tilstand(call) != Call.STATE_RINGING) {
            startActivity(Intent(this, SamtaleActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        oppdater()
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(tilbakekall)
        Samtaler.liste.remove(call)
        Samtaler.startet.remove(call)
        oppdater()
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState?) = Samtaler.endret()

    override fun onDestroy() {
        stoppRing()
        if (Samtaler.tjeneste === this) Samtaler.tjeneste = null
        super.onDestroy()
    }

    private fun oppdater() {
        val c = Samtaler.gjeldende()
        if (c != null && Samtaler.tilstand(c) == Call.STATE_RINGING) ring() else stoppRing()
        varsel(c)
        Samtaler.endret()
    }

    private fun ring() {
        if (ringetone?.isPlaying == true) return
        val lyd = getSystemService(AudioManager::class.java)
        if (lyd.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            ringetone = RingtoneManager.getRingtone(this, RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_RINGTONE))?.apply {
                audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                if (Build.VERSION.SDK_INT >= 28) isLooping = true
                play()
            }
        }
        if (lyd.ringerMode != AudioManager.RINGER_MODE_SILENT) {
            vibrator = getSystemService(Vibrator::class.java)?.apply { vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 800), 0)) }
        }
    }

    private fun stoppRing() {
        ringetone?.stop()
        ringetone = null
        vibrator?.cancel()
        vibrator = null
    }

    private fun varsel(c: Call?) {
        val varsler = getSystemService(NotificationManager::class.java)
        if (c == null) {
            varsler.cancel(ID)
            return
        }
        varsler.createNotificationChannel(NotificationChannel(INN, "Innkommende samtaler", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })
        varsler.createNotificationChannel(NotificationChannel(PAGAR, "Pågående samtale", NotificationManager.IMPORTANCE_LOW))
        val nummer = Samtaler.nummer(c)
        val navn = Data.navn(this, nummer) ?: nummer.ifEmpty { "Ukjent nummer" }
        val apne = PendingIntent.getActivity(this, 0, Intent(this, SamtaleActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val handling = { hva: String, kode: Int -> PendingIntent.getBroadcast(this, kode, Intent(this, Handling::class.java).setAction(hva), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
        val ringer = Samtaler.tilstand(c) == Call.STATE_RINGING
        val b = Notification.Builder(this, if (ringer) INN else PAGAR)
            .setSmallIcon(R.drawable.ic_phone)
            .setContentTitle(navn)
            .setContentText(if (ringer) "Ringer deg" else "Samtale")
            .setContentIntent(apne)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_CALL)
        if (ringer) {
            b.setFullScreenIntent(apne, true)
            b.addAction(Notification.Action.Builder(null, "Avvis", handling(AVVIS, 1)).build())
            b.addAction(Notification.Action.Builder(null, "Svar", PendingIntent.getActivity(this, 2, Intent(this, SamtaleActivity::class.java).putExtra("svar", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build())
        } else {
            Samtaler.startet[c]?.let { b.setWhen(it).setUsesChronometer(true).setShowWhen(true) }
            b.addAction(Notification.Action.Builder(null, "Legg på", handling(AVVIS, 1)).build())
        }
        varsler.notify(ID, b.build())
    }

    companion object {
        const val ID = 1
        const val INN = "innkommende"
        const val PAGAR = "pagar"
        const val AVVIS = "me.arnee.telefon.AVVIS"
    }
}

class Handling : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val c = Samtaler.gjeldende() ?: return
        if (intent.action == Tjeneste.AVVIS) Samtaler.leggPa(c)
    }
}
