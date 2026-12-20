package me.arnee.logg

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build

class Tjeneste : Service() {
    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("opptak", "Opptak", NotificationManager.IMPORTANCE_LOW))
        try {
            if (Build.VERSION.SDK_INT >= 30) startForeground(1, varsel(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(1, varsel())
            if (Opptak.aktiv == null) {
                val app = applicationContext
                Opptak.aktiv = Opptak(Lager.venter(app)) { Sender.send(app) }.also { it.start() }
                Sender.oppdater()
            }
        } catch (e: Exception) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        val o = Opptak.aktiv
        Opptak.aktiv = null
        o?.stopp()
        Sender.oppdater()
        super.onDestroy()
    }

    private fun varsel(): Notification = Notification.Builder(this, "opptak")
        .setSmallIcon(R.drawable.ic_mic)
        .setContentTitle("Logg")
        .setContentText("Tar opp")
        .setWhen(System.currentTimeMillis())
        .setUsesChronometer(true)
        .setShowWhen(true)
        .setOngoing(true)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        .build()
}
