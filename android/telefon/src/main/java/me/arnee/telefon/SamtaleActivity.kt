package me.arnee.telefon

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.view.Gravity
import android.view.WindowManager
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi

class SamtaleActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val lytter: () -> Unit = { handler.post { vis() } }
    private var tastatur = false
    private var tastet = ""
    private var klokke: TextView? = null
    private var naerhet: PowerManager.WakeLock? = null
    private val tikk = object : Runnable {
        override fun run() {
            oppdaterKlokke()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = android.media.AudioManager.STREAM_VOICE_CALL
        if (Build.VERSION.SDK_INT < 27) {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        naerhet = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "telefon:naerhet")
        svarHvisBedt(intent)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        svarHvisBedt(intent)
    }

    private fun svarHvisBedt(i: android.content.Intent?) {
        if (i?.getBooleanExtra("svar", false) != true) return
        Samtaler.liste.firstOrNull { Samtaler.tilstand(it) == Call.STATE_RINGING }?.let { Samtaler.svar(it) }
    }

    override fun onResume() {
        super.onResume()
        Samtaler.lyttere.add(lytter)
        vis()
        handler.post(tikk)
    }

    override fun onPause() {
        super.onPause()
        Samtaler.lyttere.remove(lytter)
        handler.removeCallbacks(tikk)
    }

    override fun onDestroy() {
        if (naerhet?.isHeld == true) naerhet?.release()
        super.onDestroy()
    }

    private fun oppdaterKlokke() {
        val c = Samtaler.gjeldende() ?: return
        val start = Samtaler.startet[c] ?: return
        val s = (System.currentTimeMillis() - start) / 1000
        klokke?.text = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }

    private fun volum(retning: Int) {
        getSystemService(android.media.AudioManager::class.java).adjustStreamVolume(android.media.AudioManager.STREAM_VOICE_CALL, retning, android.media.AudioManager.FLAG_SHOW_UI)
    }

    private fun vis() {
        val c = Samtaler.gjeldende()
        if (c == null) {
            finish()
            return
        }
        val ui = WaddleUi
        val k = this
        val tilstand = Samtaler.tilstand(c)
        val lyd = Samtaler.lyd()
        val hoyttaler = lyd?.route == CallAudioState.ROUTE_SPEAKER
        val aktiv = tilstand == Call.STATE_ACTIVE || tilstand == Call.STATE_HOLDING
        if (aktiv && !hoyttaler) {
            if (naerhet?.isHeld == false) naerhet?.acquire(4 * 3600_000L)
        } else if (naerhet?.isHeld == true) naerhet?.release()
        val nummer = Samtaler.nummer(c)
        val navn = Data.navn(k, nummer)
        val status = when (tilstand) {
            Call.STATE_RINGING -> "Ringer deg"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "Ringer"
            Call.STATE_HOLDING -> "Venter"
            Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED -> "Avsluttet"
            else -> ""
        }
        klokke = ui.text(k, status, WaddleTokens.TEXT_LG, muted = true).apply { gravity = Gravity.CENTER_HORIZONTAL }
        val fyll = { LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_6).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(ui.icon(k, "user", 96))
            addView(ui.text(k, navn ?: nummer.ifEmpty { "Ukjent nummer" }, WaddleTokens.TEXT_XL, bold = true).apply { gravity = Gravity.CENTER_HORIZONTAL })
            if (navn != null) addView(ui.text(k, nummer, muted = true).apply { gravity = Gravity.CENTER_HORIZONTAL })
            addView(klokke)
            if (tilstand == Call.STATE_RINGING) {
                addView(ui.row(k, WaddleTokens.SPACE_3).apply {
                    addView(ui.button(k, "Avvis") { Samtaler.leggPa(c) }, fyll())
                    addView(ui.button(k, "Svar", primary = true) { Samtaler.svar(c) }, fyll())
                })
                return@apply
            }
            if (tastatur) {
                addView(ui.text(k, tastet.ifEmpty { " " }, WaddleTokens.TEXT_XL, bold = true).apply { gravity = Gravity.CENTER_HORIZONTAL })
                addView(Tastatur.lag(k, { tegn ->
                    c.playDtmfTone(tegn)
                    c.stopDtmfTone()
                    tastet += tegn
                    vis()
                }), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
            addView(ui.row(k, WaddleTokens.SPACE_3).apply {
                addView(ui.button(k, "Demp", primary = lyd?.isMuted == true) { Samtaler.demp(lyd?.isMuted != true) }, fyll())
                addView(ui.button(k, "Høyttaler", primary = hoyttaler) { Samtaler.hoyttaler(!hoyttaler) }, fyll())
            })
            addView(ui.row(k, WaddleTokens.SPACE_3).apply {
                addView(ui.button(k, "Volum −") { volum(android.media.AudioManager.ADJUST_LOWER) }, fyll())
                addView(ui.button(k, "Volum +") { volum(android.media.AudioManager.ADJUST_RAISE) }, fyll())
            })
            addView(ui.row(k, WaddleTokens.SPACE_3).apply {
                addView(ui.button(k, "Tastatur", primary = tastatur) {
                    tastatur = !tastatur
                    vis()
                }, fyll())
                addView(ui.button(k, if (tilstand == Call.STATE_HOLDING) "Fortsett" else "Sett på vent", primary = tilstand == Call.STATE_HOLDING) {
                    if (tilstand == Call.STATE_HOLDING) c.unhold() else c.hold()
                }, fyll())
            })
            addView(ui.button(k, "Legg på", primary = true) { Samtaler.leggPa(c) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        })
        oppdaterKlokke()
    }
}

object Tastatur {
    fun lag(k: Activity, trykk: (Char) -> Unit, hold: ((Char) -> Boolean)? = null) = GridLayout(k).apply {
        columnCount = 3
        val mellom = WaddleUi.dp(k, WaddleTokens.SPACE_1)
        "123456789*0#".forEach { tegn ->
            addView(WaddleUi.button(k, tegn.toString()) {
                if (Data.innstilling(k, "vibrer", "ja") == "ja") it.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                trykk(tegn)
            }.apply {
                textSize = WaddleTokens.TEXT_XL
                if (hold != null) setOnLongClickListener { hold(tegn) }
            }, GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply {
                width = 0
                setMargins(mellom, mellom, mellom, mellom)
            })
        }
    }
}
