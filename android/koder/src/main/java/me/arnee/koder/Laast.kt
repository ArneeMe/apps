package me.arnee.koder

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager

abstract class Laast : Activity() {
    private var spor = false

    protected val apen get() = apnet || !getSystemService(KeyguardManager::class.java).isDeviceSecure

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        spor = savedInstanceState?.getBoolean("spor") == true
    }

    override fun onSaveInstanceState(ut: Bundle) {
        super.onSaveInstanceState(ut)
        ut.putBoolean("spor", spor)
    }

    override fun onStart() {
        super.onStart()
        if (synlige++ == 0 && SystemClock.elapsedRealtime() - forlatt > FRIST) apnet = false
    }

    override fun onStop() {
        super.onStop()
        if (--synlige == 0) forlatt = SystemClock.elapsedRealtime()
    }

    protected fun lasOpp() {
        if (spor || apen) return
        @Suppress("DEPRECATION")
        val i = getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent("Koder", "Lås opp for å se kodene.") ?: return
        spor = true
        startActivityForResult(i, LAS)
    }

    override fun onActivityResult(kode: Int, resultat: Int, data: Intent?) {
        super.onActivityResult(kode, resultat, data)
        if (kode != LAS) return
        spor = false
        if (resultat == RESULT_OK) {
            apnet = true
            last()
        }
    }

    open fun last() {}

    companion object {
        private const val LAS = 100
        private const val FRIST = 30_000L
        private var apnet = false
        private var synlige = 0
        private var forlatt = 0L
    }
}
