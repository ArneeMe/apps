package me.arnee.propper

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.TileService

@SuppressLint("MissingPermission")
object Propper {
    private val hoved = Handler(Looper.getMainLooper())
    private lateinit var app: Context
    private var gatt: BluetoothGatt? = null
    private var spor: BluetoothGattCharacteristic? = null
    private val ko = ArrayDeque<() -> Unit>()
    private var opptatt = false
    private val kandidater = mutableListOf<BluetoothDevice>()
    private var soker = false
    private var gammel = false
    private var venter: Modus? = null
    private val lyttere = mutableSetOf<() -> Unit>()

    var status = ""
        private set
    var koblet = false
        private set
    var modus: Modus? = null
        private set
    var batteri: List<Int> = emptyList()
        private set
    var navn = ""
        private set

    private fun prefs() = app.getSharedPreferences("propper", Context.MODE_PRIVATE)

    fun sist(k: Context): Modus? = k.getSharedPreferences("propper", Context.MODE_PRIVATE).getString("modus", null)?.let { n -> Modus.entries.firstOrNull { it.name == n } }

    fun lytt(k: Context, lytter: () -> Unit) {
        app = k.applicationContext
        lyttere.add(lytter)
        hoved.removeCallbacks(slipp)
    }

    fun glem(lytter: () -> Unit) {
        lyttere.remove(lytter)
        if (lyttere.isEmpty()) hoved.postDelayed(slipp, 120_000)
    }

    private val slipp = Runnable { kobleFra() }

    private fun endret() {
        lyttere.toList().forEach { it() }
        listOf(StoyFlis::class.java, LyttFlis::class.java, AvFlis::class.java).forEach {
            runCatching { TileService.requestListeningState(app, ComponentName(app, it)) }
        }
    }

    private fun sett(tekst: String) {
        status = tekst
        endret()
    }

    fun velg(k: Context, m: Modus) {
        app = k.applicationContext
        venter = m
        if (koblet) skriv(Bw.sett(Bw.STOY, 0x02, Bw.verdi(m, gammel))) else koble(k)
        if (lyttere.isEmpty()) {
            hoved.removeCallbacks(slipp)
            hoved.postDelayed(slipp, 60_000)
        }
    }

    fun koble(k: Context) {
        app = k.applicationContext
        if (koblet || soker || gatt != null) return
        val adapter = app.getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null || !adapter.isEnabled) return sett("Bluetooth er av.")
        val lagret = prefs().getString("adresse", null)
        kandidater.clear()
        if (lagret != null) runCatching { adapter.getRemoteDevice(lagret) }.getOrNull()?.let { kandidater.add(it) }
        if (kandidater.isNotEmpty()) neste() else sok()
    }

    private fun sok() {
        val skanner = app.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner ?: return sett("Bluetooth er av.")
        soker = true
        sett("Søker etter øreproppene …")
        val funnet = mutableMapOf<String, Pair<BluetoothDevice, Int>>()
        val callback = object : ScanCallback() {
            override fun onScanResult(type: Int, r: ScanResult) {
                val navn = r.scanRecord?.deviceName ?: r.device.name ?: ""
                val tjenester = r.scanRecord?.serviceUuids?.map { it.uuid }.orEmpty()
                if (Bw.TJENESTE in tjenester || navn.startsWith("Pi") || navn.startsWith("Px") || navn.contains("BW")) funnet[r.device.address] = r.device to r.rssi
            }
        }
        skanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
        hoved.postDelayed({
            runCatching { skanner.stopScan(callback) }
            soker = false
            kandidater.clear()
            kandidater.addAll(funnet.values.sortedByDescending { it.second }.map { it.first })
            if (kandidater.isEmpty()) sett("Fant ikke øreproppene. Ta dem ut av etuiet og trykk Prøv igjen.") else neste()
        }, 8_000)
    }

    private fun neste() {
        val d = kandidater.removeFirstOrNull()
        if (d == null) {
            prefs().edit().remove("adresse").apply()
            return sett("Fant ikke øreproppene. Ta dem ut av etuiet og trykk Prøv igjen.")
        }
        sett("Kobler til …")
        gatt = d.connectGatt(app, false, callback, BluetoothDevice.TRANSPORT_LE)
        hoved.postDelayed(tidsavbrudd, 10_000)
    }

    private val tidsavbrudd = Runnable { if (!koblet) prov() }

    private fun prov() {
        hoved.removeCallbacks(tidsavbrudd)
        gatt?.close()
        gatt = null
        spor = null
        ko.clear()
        opptatt = false
        if (kandidater.isEmpty() && prefs().contains("adresse")) {
            prefs().edit().remove("adresse").apply()
            sok()
        } else neste()
    }

    fun oppdater() {
        if (!koblet) return
        skriv(Bw.be(Bw.STOY, 0x01))
        skriv(Bw.be(Bw.BATTERI, 0x17))
    }

    fun kobleFra() {
        hoved.removeCallbacks(tidsavbrudd)
        gatt?.disconnect()
        gatt?.close()
        gatt = null
        spor = null
        koblet = false
        ko.clear()
        opptatt = false
        status = ""
    }

    private fun kjor(op: () -> Unit) {
        ko.addLast(op)
        if (!opptatt) videre()
    }

    private fun videre() {
        val op = ko.removeFirstOrNull()
        opptatt = op != null
        op?.invoke()
    }

    private fun skriv(data: ByteArray) = kjor {
        val g = gatt
        val c = spor
        if (g == null || c == null) videre() else if (Build.VERSION.SDK_INT >= 33) {
            if (g.writeCharacteristic(c, data, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) != BluetoothGatt.GATT_SUCCESS) videre()
        } else {
            @Suppress("DEPRECATION")
            c.value = data
            @Suppress("DEPRECATION")
            if (!g.writeCharacteristic(c)) videre()
        }
    }

    private fun varsle(c: BluetoothGattCharacteristic) = kjor {
        val g = gatt
        val d = c.getDescriptor(Bw.VARSLER)
        if (g == null || d == null) return@kjor videre()
        g.setCharacteristicNotification(c, true)
        if (Build.VERSION.SDK_INT >= 33) {
            if (g.writeDescriptor(d, android.bluetooth.BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) != BluetoothGatt.GATT_SUCCESS) videre()
        } else {
            @Suppress("DEPRECATION")
            d.value = android.bluetooth.BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            @Suppress("DEPRECATION")
            if (!g.writeDescriptor(d)) videre()
        }
    }

    private fun motta(data: ByteArray) {
        val s = Bw.les(data) ?: return
        when {
            s.ns == Bw.STOY && s.id == 0x01 && s.feil == 0 -> {
                val v = s.verdi as? Int ?: return
                if (v == 3) gammel = true
                modus = Bw.modus(v, gammel)
                modus?.let { prefs().edit().putString("modus", it.name).apply() }
                endret()
            }
            s.ns == Bw.STOY && s.id == 0x02 -> {
                if (s.feil == 6 || s.feil == 8) {
                    if (!gammel) {
                        gammel = true
                        venter?.let { skriv(Bw.sett(Bw.STOY, 0x02, Bw.verdi(it, true))) }
                    } else sett("Øreproppene godtok ikke modusen.")
                } else if (s.feil == 3) {
                    sett("Øreproppene er opptatt. Prøv igjen.")
                } else if (s.feil == 0) venter = null
                skriv(Bw.be(Bw.STOY, 0x01))
            }
            s.ns == Bw.BATTERI && s.id == 0x17 && s.feil == 0 -> {
                batteri = (s.verdi as? List<*>)?.mapNotNull { it as? Int }.orEmpty()
                endret()
            }
            s.ns == Bw.ENHET && s.id == 0x01 && s.feil == 0 -> {
                navn = s.verdi as? String ?: ""
                sett("Koblet til ${navn.ifEmpty { "øreproppene" }}.")
            }
        }
    }

    private fun klar(g: BluetoothGatt) {
        val alle = g.services.flatMap { it.characteristics }
        val c = alle.firstOrNull { it.uuid == Bw.SPOR }
        if (c == null) return prov()
        hoved.removeCallbacks(tidsavbrudd)
        spor = c
        koblet = true
        kandidater.clear()
        prefs().edit().putString("adresse", g.device.address).apply()
        alle.firstOrNull { it.uuid == Bw.SVAR }?.let { varsle(it) }
        alle.firstOrNull { it.uuid == Bw.HENDELSE }?.let { varsle(it) }
        skriv(Bw.be(Bw.ENHET, 0x01))
        skriv(Bw.be(Bw.STOY, 0x01))
        skriv(Bw.be(Bw.BATTERI, 0x17))
        venter?.let { skriv(Bw.sett(Bw.STOY, 0x02, Bw.verdi(it, gammel))) }
        sett("Koblet til.")
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, ny: Int) {
            hoved.post {
                if (g != gatt) return@post
                if (ny == BluetoothProfile.STATE_CONNECTED) g.discoverServices()
                else if (koblet) {
                    kobleFra()
                    sett("Mistet kontakten med øreproppene.")
                } else prov()
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            hoved.post { if (g == gatt) klar(g) }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            hoved.post { if (g == gatt) videre() }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: android.bluetooth.BluetoothGattDescriptor, status: Int) {
            hoved.post { if (g == gatt) videre() }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            hoved.post { if (g == gatt) motta(value) }
        }

        @Deprecated("Android 12")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT >= 33) return
            @Suppress("DEPRECATION")
            val v = c.value ?: return
            hoved.post { if (g == gatt) motta(v) }
        }
    }
}
