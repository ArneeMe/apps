package me.arnee.propper

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.TileService
import java.util.UUID
import java.util.concurrent.Executors

class Paret(val adresse: String, val navn: String, val driver: Driver)

class Koblet(val adresse: String, val navn: String, val driver: Driver?, val tjenester: List<String>)

@SuppressLint("MissingPermission")
object Propper {
    private val hoved = Handler(Looper.getMainLooper())
    private val skriver = Executors.newSingleThreadExecutor()
    private lateinit var app: Context
    private val lyttere = mutableSetOf<() -> Unit>()
    private var gatt: BluetoothGatt? = null
    private var kar: BluetoothGattCharacteristic? = null
    private var sokkel: BluetoothSocket? = null
    private val ko = ArrayDeque<() -> Unit>()
    private var opptatt = false
    private val kandidater = mutableListOf<BluetoothDevice>()
    private var soker = false
    private var forsok = 0
    private var venter: Modus? = null
    private var utenSvar = false
    private val avvist = mutableListOf<BluetoothDevice>()
    private var godta = false
    private var igjen = 0
    private val rko = ArrayDeque<ByteArray>()
    private var underveis = false

    var tilstand = Tilstand()
        private set
    var status = ""
        private set
    var koblet = false
        private set
    var driver: Driver? = null
        private set

    private val VARSLER: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    private fun prefs(k: Context = app) = k.getSharedPreferences("propper", Context.MODE_PRIVATE)

    private fun adapter() = app.getSystemService(BluetoothManager::class.java)?.adapter

    var koblede: List<Koblet> = emptyList()
        private set

    private fun driverFor(adresse: String, navn: String, tjenester: List<String>) =
        Drivere.finn(prefs().getString("merke_$adresse", null)) ?: Drivere.forNavn(navn) ?: Drivere.alle.firstOrNull { it.passerTjenester(tjenester) }

    private const val BO = "931c7e8a-540f-4686-b798-e8df0a2ad9f7"

    private fun velgKjent() {
        val valgt = valgt(app)
        if (valgt == null || koblede.none { it.adresse == valgt.adresse }) {
            koblede.firstOrNull { it.driver != null }?.let { kb -> velgEnhet(app, Paret(kb.adresse, kb.navn, kb.driver!!)) }
        }
        endret()
    }

    private fun snus() {
        val ukjente = koblede.filter { it.driver == null && BO !in it.tjenester }
        if (ukjente.size != 1 || soker) return
        val skanner = adapter()?.bluetoothLeScanner ?: return
        val bw = Drivere.finn("bw") ?: return
        logg("ser etter B&W for «${ukjente[0].navn}»")
        var funnet = false
        val callback = object : ScanCallback() {
            override fun onScanResult(type: Int, r: ScanResult) {
                val rec = r.scanRecord ?: return
                val produsent = (0 until (rec.manufacturerSpecificData?.size() ?: 0)).mapNotNull { rec.manufacturerSpecificData?.valueAt(it) }
                    .any { String(it, Charsets.ISO_8859_1).contains(Regex("FP\\d{4}")) }
                if (Bw.TJENESTE in rec.serviceUuids.orEmpty().map { it.uuid } || rec.deviceName == "LE_BWHP" || produsent) funnet = true
            }
        }
        runCatching { skanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback) }.onFailure { return }
        hoved.postDelayed({
            runCatching { skanner.stopScan(callback) }
            if (!funnet) return@postDelayed logg("fant ikke B&W")
            val kb = koblede.firstOrNull { it.adresse == ukjente[0].adresse && it.driver == null } ?: return@postDelayed
            logg("«${kb.navn}» er B&W")
            prefs().edit().putString("merke_${kb.adresse}", bw.id).apply()
            koblede = koblede.map { if (it.adresse == kb.adresse) Koblet(it.adresse, it.navn, bw, it.tjenester) else it }
            velgKjent()
        }, 6_000)
    }

    fun finnKoblede(k: Context) {
        app = k.applicationContext
        val a = adapter() ?: return
        val funnet = mutableMapOf<String, BluetoothDevice>()
        val profiler = listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET)
        var igjen = profiler.size
        fun ferdig() {
            if (--igjen > 0) return
            koblede = funnet.values.map { d ->
                val navn = d.name ?: d.address
                val tjenester = d.uuids.orEmpty().map { it.uuid.toString() }
                Koblet(d.address, navn, driverFor(d.address, navn, tjenester), tjenester)
            }.sortedBy { it.navn }
            velgKjent()
            snus()
        }
        profiler.forEach { profil ->
            val ok = a.getProfileProxy(app, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(p: Int, proxy: BluetoothProfile) {
                    proxy.connectedDevices.forEach { funnet[it.address] = it }
                    a.closeProfileProxy(p, proxy)
                    hoved.post { ferdig() }
                }

                override fun onServiceDisconnected(p: Int) {}
            }, profil)
            if (!ok) ferdig()
        }
    }

    fun settMerke(k: Context, kb: Koblet, d: Driver) {
        app = k.applicationContext
        prefs().edit().putString("merke_${kb.adresse}", d.id).apply()
        koblede = koblede.map { if (it.adresse == kb.adresse) Koblet(it.adresse, it.navn, d, it.tjenester) else it }
        velgEnhet(k, Paret(kb.adresse, kb.navn, d))
    }

    fun valgt(k: Context): Paret? {
        val p = prefs(k)
        val adresse = p.getString("enhet", null) ?: return null
        val d = Drivere.finn(p.getString("driver", null)) ?: return null
        return Paret(adresse, p.getString("navn", "") ?: "", d)
    }

    fun velgEnhet(k: Context, e: Paret) {
        app = k.applicationContext
        kobleFra()
        prefs().edit().putString("enhet", e.adresse).putString("driver", e.driver.id).putString("navn", e.navn).remove("ble").apply()
        tilstand = Tilstand()
        koble(k)
    }

    fun sist(k: Context): Modus? = prefs(k).getString("modus", null)?.let { n -> Modus.entries.firstOrNull { it.name == n } }

    fun lytt(k: Context, lytter: () -> Unit) {
        app = k.applicationContext
        lyttere.add(lytter)
        hoved.removeCallbacks(slipp)
    }

    fun glem(lytter: () -> Unit) {
        lyttere.remove(lytter)
        if (lyttere.isEmpty()) hoved.postDelayed(slipp, if (kartlegger) 200_000 else 120_000)
    }

    private val slipp = Runnable { kobleFra() }

    private fun endret() {
        tilstand.modus?.let { prefs().edit().putString("modus", it.name).apply() }
        lyttere.toList().forEach { it() }
        listOf(StoyFlis::class.java, LyttFlis::class.java, AvFlis::class.java).forEach {
            runCatching { TileService.requestListeningState(app, ComponentName(app, it)) }
        }
    }

    val logg = ArrayDeque<String>()

    fun logg(linje: String) {
        val tid = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT).format(java.util.Date())
        synchronized(logg) {
            logg.addLast("$tid $linje")
            while (logg.size > 300) logg.removeFirst()
        }
    }

    private fun hex(b: ByteArray) = b.joinToString(" ") { "%02X".format(it) }

    private fun sett(tekst: String) {
        logg("status: $tekst")
        status = tekst
        endret()
    }

    fun velg(k: Context, m: Modus) {
        app = k.applicationContext
        venter = m
        logg("velg ${m.name}, koblet $koblet")
        val d = driver
        if (koblet && d != null) {
            send(d.settModus(tilstand, m))
            endret()
        } else koble(k)
        if (lyttere.isEmpty()) {
            hoved.removeCallbacks(slipp)
            hoved.postDelayed(slipp, 60_000)
        }
    }

    fun settKnapp(k: Knapp, verdi: Int) {
        val d = driver ?: return
        if (koblet) send(d.settKnapp(tilstand, k, verdi))
    }

    var kartlegger = false
        private set
    private val lest = mutableMapOf<String, String>()
    private val STANDARD = "-0000-1000-8000-00805f9b34fb"

    private fun egne() = gatt?.services.orEmpty().filter { !it.uuid.toString().endsWith(STANDARD) || it.uuid.toString().startsWith("0000fe") }.flatMap { it.characteristics }

    fun kartlegg(pa: Boolean) {
        kartlegger = pa && gatt != null && koblet
        hoved.removeCallbacks(runde)
        if (!kartlegger) {
            logg("kartlegging av")
            return endret()
        }
        logg("kartlegging på: gjør endringer i produsentens app nå")
        lest.clear()
        egne().filter { it.properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0 }.forEach { varsle(it) }
        hoved.post(runde)
        hoved.postDelayed({ if (kartlegger) kartlegg(false) }, 180_000)
        endret()
    }

    private val runde = object : Runnable {
        override fun run() {
            if (!kartlegger || gatt == null) return
            egne().filter { it.properties and BluetoothGattCharacteristic.PROPERTY_READ != 0 }.forEach { c -> kjor { if (gatt?.readCharacteristic(c) != true) videre() } }
            hoved.postDelayed(this, 2_000)
        }
    }

    private fun lestVerdi(c: BluetoothGattCharacteristic, v: ByteArray) {
        val navn = "${c.uuid.toString().take(8)}#${"%02x".format(c.instanceId)}"
        val h = hex(v)
        if (lest[navn] != h) logg("les $navn = $h")
        lest[navn] = h
    }

    fun oppdater() {
        val d = driver ?: return
        if (koblet) send(d.oppdater(tilstand))
    }

    fun koble(k: Context) {
        app = k.applicationContext
        if (koblet || soker || gatt != null || sokkel != null) return
        val e = valgt(k) ?: return
        val a = adapter()
        if (a == null || !a.isEnabled) return sett("Bluetooth er av.")
        driver = e.driver
        tilstand.melding = null
        forsok = 0
        avvist.clear()
        godta = false
        when (val t = e.driver.transport) {
            is Transport.Rfcomm -> rfcomm(a.getRemoteDevice(e.adresse), t.tjeneste)
            is Transport.Ble -> {
                kandidater.clear()
                val husket = if (t.sok) prefs().getString("ble", null) ?: e.adresse else e.adresse
                listOfNotNull(husket, e.adresse, e.adresse).forEach { adr -> runCatching { a.getRemoteDevice(adr) }.getOrNull()?.let { d -> kandidater.add(d) } }
                if (kandidater.isNotEmpty()) neste() else if (t.sok) sok(e.driver) else sett("Fant ikke øreproppene.")
            }
        }
    }

    private fun rfcomm(d: BluetoothDevice, tjeneste: UUID) {
        sett("Kobler til …")
        Thread {
            adapter()?.cancelDiscovery()
            val s = runCatching { d.createRfcommSocketToServiceRecord(tjeneste).also { it.connect() } }.getOrNull()
                ?: runCatching { d.createInsecureRfcommSocketToServiceRecord(tjeneste).also { it.connect() } }.getOrNull()
            hoved.post {
                if (s == null) return@post sett("Fikk ikke kontakt. Ha øreproppene i ørene, lukk produsentens app og trykk Prøv igjen.")
                sokkel = s
                koblet = true
                sett("Koblet til.")
                driver?.let { dr ->
                    send(dr.start(tilstand))
                    venter?.let { send(dr.settModus(tilstand, it)) }
                }
            }
            val buffer = java.io.ByteArrayOutputStream()
            val bit = ByteArray(1024)
            runCatching {
                val inn = s?.inputStream ?: return@runCatching
                while (true) {
                    val n = inn.read(bit)
                    if (n < 0) break
                    buffer.write(bit, 0, n)
                    val rammer = driver?.rammer(buffer).orEmpty()
                    if (rammer.isNotEmpty()) hoved.post { rammer.forEach { motta(it) } }
                }
            }
            hoved.post {
                if (sokkel === s && s != null) {
                    kobleFra()
                    sett("Mistet kontakten med øreproppene.")
                }
            }
        }.start()
    }

    private fun sok(d: Driver) {
        val skanner = adapter()?.bluetoothLeScanner ?: return sett("Bluetooth er av.")
        soker = true
        sett("Søker etter øreproppene …")
        val funnet = mutableMapOf<String, Pair<BluetoothDevice, Int>>()
        val callback = object : ScanCallback() {
            override fun onScanResult(type: Int, r: ScanResult) {
                val navn = r.scanRecord?.deviceName ?: r.device.name ?: ""
                val tjenester = r.scanRecord?.serviceUuids?.map { it.uuid }.orEmpty()
                if (d.passerAnnonse(navn, tjenester) && r.device.address !in funnet) logg("fant «$navn» ${r.rssi} dBm ${tjenester.joinToString()}")
                if (d.passerAnnonse(navn, tjenester)) funnet[r.device.address] = r.device to r.rssi
            }
        }
        skanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
        hoved.postDelayed({
            runCatching { skanner.stopScan(callback) }
            soker = false
            kandidater.clear()
            kandidater.addAll(funnet.values.sortedByDescending { it.second }.map { it.first }.filter { f -> avvist.none { it.address == f.address } })
            if (kandidater.isEmpty()) sett("Fant ikke øreproppene. Ta dem ut av etuiet og trykk Prøv igjen.") else neste()
        }, 8_000)
    }

    private fun neste() {
        val d = kandidater.removeFirstOrNull()
        val t = driver?.transport as? Transport.Ble
        if (d == null || t == null) {
            if (t?.sok == true && forsok++ == 0) {
                prefs().edit().remove("ble").apply()
                return driver?.let { sok(it) } ?: Unit
            }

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
        kar = null
        ko.clear()
        opptatt = false
        neste()
    }

    fun kobleFra() {
        hoved.removeCallbacks(tidsavbrudd)
        gatt?.disconnect()
        gatt?.close()
        gatt = null
        kar = null
        val s = sokkel
        sokkel = null
        runCatching { s?.close() }
        koblet = false
        ko.clear()
        opptatt = false
        rko.clear()
        underveis = false
        hoved.removeCallbacks(svarTid)
        status = ""
        kartlegger = false
        hoved.removeCallbacks(runde)
    }

    private fun send(rammer: List<ByteArray>) {
        if (sokkel != null) {
            rko.addAll(rammer)
            sendNeste()
            return
        }
        rammer.forEach { r -> kjor { skrivBle(r) } }
    }

    private fun sendNeste() {
        val s = sokkel ?: return
        if (driver?.enOmGangen == true && underveis) return
        val r = rko.removeFirstOrNull() ?: return
        logg("→ ${hex(r)}")
        skriver.execute { runCatching { s.outputStream.write(r); s.outputStream.flush() }.onFailure { logg("skrivefeil: ${it.message}") } }
        if (driver?.enOmGangen == true) {
            underveis = true
            hoved.removeCallbacks(svarTid)
            hoved.postDelayed(svarTid, 3_000)
        } else sendNeste()
    }

    private val svarTid = Runnable {
        underveis = false
        sendNeste()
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

    private fun skrivBle(data: ByteArray) {
        logg("→ ${hex(data)}")
        val g = gatt
        val c = kar
        if (g == null || c == null) return videre()
        val type = if (c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        utenSvar = type == BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        if (Build.VERSION.SDK_INT >= 33) {
            if (g.writeCharacteristic(c, data, type) != BluetoothGatt.GATT_SUCCESS) videre()
        } else {
            @Suppress("DEPRECATION")
            c.writeType = type
            @Suppress("DEPRECATION")
            c.value = data
            @Suppress("DEPRECATION")
            if (!g.writeCharacteristic(c)) videre()
        }
        if (utenSvar) hoved.postDelayed({ videre() }, 30)
    }

    private fun varsle(c: BluetoothGattCharacteristic) = kjor {
        val g = gatt
        val d = c.getDescriptor(VARSLER)
        if (g == null || d == null) return@kjor videre()
        g.setCharacteristicNotification(c, true)
        if (Build.VERSION.SDK_INT >= 33) {
            if (g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) != BluetoothGatt.GATT_SUCCESS) videre()
        } else {
            @Suppress("DEPRECATION")
            d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            @Suppress("DEPRECATION")
            if (!g.writeDescriptor(d)) videre()
        }
    }

    private fun motta(ramme: ByteArray) {
        logg("← ${hex(ramme)}")
        val d = driver ?: return
        if (sokkel != null && d.erSvar(ramme)) {
            underveis = false
            hoved.removeCallbacks(svarTid)
        }
        val svar = d.motta(tilstand, ramme)
        if (tilstand.annenEnhet) {
            tilstand.annenEnhet = false
            val g = gatt
            if (!godta && g != null) {
                logg("${g.device.address} er ikke øreproppene, kanskje etuiet. Prøver neste.")
                avvist.add(g.device)
                prefs().edit().remove("ble").apply()
                koblet = false
                tilstand = Tilstand()
                prov()
                return
            }
        }
        if (tilstand.modus == venter) venter = null
        send(svar)
        sendNeste()
        if (tilstand.navn.isNotEmpty() && koblet) status = "Koblet til ${tilstand.navn}."
        endret()
    }

    private fun klar(g: BluetoothGatt) {
        g.services.forEach { sv -> logg("tjeneste ${sv.uuid}: ${sv.characteristics.joinToString { "${it.uuid}#${"%02x".format(it.instanceId)}(${it.properties})" }}") }
        val t = driver?.transport as? Transport.Ble ?: return prov()
        val alle = g.services.flatMap { it.characteristics }
        val c = alle.firstOrNull { it.uuid == t.skriv } ?: t.skrivHandle?.let { h -> alle.firstOrNull { it.instanceId == h } } ?: return prov()
        hoved.removeCallbacks(tidsavbrudd)
        kar = c
        koblet = true
        kandidater.clear()
        if (t.sok) prefs().edit().putString("ble", g.device.address).apply()
        tilstand.adresse = valgt(app)?.adresse ?: ""
        hoved.postDelayed({ if (koblet) igjen = 0 }, 10_000)
        t.les.forEach { u -> alle.firstOrNull { it.uuid == u }?.let { varsle(it) } }
        t.lesHandles.forEach { h -> alle.firstOrNull { it.instanceId == h && it.properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0 }?.let { varsle(it) } }
        driver?.let { dr ->
            send(dr.start(tilstand))
            venter?.let { send(dr.settModus(tilstand, it)) }
        }
        sett("Koblet til.")
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, ny: Int) {
            logg("gatt ${g.device.address.takeLast(5)} status $status tilstand $ny")
            hoved.post {
                if (g != gatt) return@post
                if (ny == BluetoothProfile.STATE_CONNECTED) g.discoverServices()
                else if (koblet) {
                    kobleFra()
                    if (igjen++ < 3) {
                        sett("Kobler til igjen …")
                        hoved.postDelayed({ koble(app) }, 1_500)
                    } else sett("Mistet kontakten med øreproppene.")
                } else prov()
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            hoved.post { if (g == gatt) klar(g) }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) logg("skrivefeil gatt $status")
            hoved.post { if (g == gatt && !utenSvar) videre() }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            logg("varsler ${d.characteristic.uuid.toString().take(8)} status $status")
            hoved.post { if (g == gatt) videre() }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            hoved.post {
                if (g != gatt) return@post
                if (kartlegger) logg("varsel ${c.uuid.toString().take(8)}#${"%02x".format(c.instanceId)}")
                motta(value)
            }
        }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            hoved.post {
                if (g != gatt) return@post
                if (status == BluetoothGatt.GATT_SUCCESS) lestVerdi(c, value)
                videre()
            }
        }

        @Deprecated("Android 12")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (Build.VERSION.SDK_INT >= 33) return
            @Suppress("DEPRECATION")
            val v = c.value ?: ByteArray(0)
            hoved.post {
                if (g != gatt) return@post
                if (status == BluetoothGatt.GATT_SUCCESS) lestVerdi(c, v)
                videre()
            }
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
