package me.arnee.pass

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import android.view.Surface
import android.view.TextureView
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import me.arnee.design.WaddleTokens
import me.arnee.design.WaddleUi
import me.arnee.felles.Deler

class SkannActivity : Activity() {
    private lateinit var bilde: TextureView
    private lateinit var info: TextView
    private var traad: HandlerThread? = null
    private var kamera: CameraDevice? = null
    private var okt: CameraCaptureSession? = null
    private var leser: ImageReader? = null
    @Volatile private var ferdig = false
    @Volatile private var opptatt = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = WaddleUi
        val k = this
        bilde = TextureView(k)
        info = ui.text(k, "Hold QR-koden fra nettsiden inne i ruta.", muted = true)
        ui.screen(k, ui.column(k, WaddleTokens.SPACE_4).apply {
            addView(Deler.tittel(k, "Skann"))
            addView(FrameLayout(k).apply {
                background = ui.outline(k, ui.palette(k).surface, ui.palette(k).border)
                val kant = ui.dp(k, WaddleTokens.BORDER_WIDTH)
                setPadding(kant, kant, kant, kant)
                addView(bilde)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (resources.displayMetrics.widthPixels - ui.dp(k, WaddleTokens.SPACE_8)) * 4 / 3))
            addView(info)
        })
    }

    override fun onResume() {
        super.onResume()
        ferdig = false
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
            return
        }
        start()
    }

    override fun onPause() {
        super.onPause()
        stopp()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) start()
        else info.text = "Pass trenger kameraet for å skanne. Gi tillatelse under appinnstillinger."
    }

    private fun start() {
        if (kamera != null) return
        if (!bilde.isAvailable) {
            bilde.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) = start()
                override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) {}
                override fun onSurfaceTextureDestroyed(s: SurfaceTexture) = true
                override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
            }
            return
        }
        val t = HandlerThread("skann").also { it.start() }
        traad = t
        val h = Handler(t.looper)
        val km = getSystemService(CameraManager::class.java)
        val id = km.cameraIdList.firstOrNull { km.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK } ?: km.cameraIdList.firstOrNull()
        if (id == null) {
            info.text = "Fant ikke noe kamera."
            return
        }
        val kart = km.getCameraCharacteristics(id).get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)!!
        val fire = { z: Size -> z.width <= 1920 && z.width * 3 == z.height * 4 }
        val storrelse = kart.getOutputSizes(ImageFormat.YUV_420_888).filter(fire).minByOrNull { kotlin.math.abs(it.width * it.height - 1280 * 960) } ?: Size(1280, 960)
        val forhandsvisning = kart.getOutputSizes(SurfaceTexture::class.java).filter(fire).maxByOrNull { it.width } ?: storrelse
        val r = ImageReader.newInstance(storrelse.width, storrelse.height, ImageFormat.YUV_420_888, 2)
        leser = r
        r.setOnImageAvailableListener({ lr ->
            val img = lr.acquireLatestImage() ?: return@setOnImageAvailableListener
            if (ferdig || opptatt) {
                img.close()
                return@setOnImageAvailableListener
            }
            opptatt = true
            val plan = img.planes[0]
            val rad = plan.rowStride
            val buf = plan.buffer
            val lys = ByteArray(buf.remaining()).also { buf.get(it) }
            val b = img.width
            val hh = img.height
            img.close()
            val tekst = runCatching { Qr.les(lys, b, hh, rad) }.getOrNull()
            opptatt = false
            if (tekst != null) runOnUiThread { funnet(tekst) }
        }, h)
        try {
            km.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(c: CameraDevice) {
                    kamera = c
                    val tex = bilde.surfaceTexture ?: return
                    tex.setDefaultBufferSize(forhandsvisning.width, forhandsvisning.height)
                    val vis = Surface(tex)
                    @Suppress("DEPRECATION")
                    c.createCaptureSession(listOf(vis, r.surface), object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(s: CameraCaptureSession) {
                            okt = s
                            val req = c.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                addTarget(vis)
                                addTarget(r.surface)
                                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                            }
                            runCatching { s.setRepeatingRequest(req.build(), null, h) }
                        }

                        override fun onConfigureFailed(s: CameraCaptureSession) {
                            runOnUiThread { info.text = "Fikk ikke startet kameraet." }
                        }
                    }, h)
                }

                override fun onDisconnected(c: CameraDevice) = c.close()

                override fun onError(c: CameraDevice, e: Int) {
                    c.close()
                    runOnUiThread { info.text = "Fikk ikke startet kameraet." }
                }
            }, h)
        } catch (e: SecurityException) {
            info.text = "Pass trenger kameraet for å skanne."
        }
    }

    private fun stopp() {
        runCatching { okt?.close() }
        runCatching { kamera?.close() }
        runCatching { leser?.close() }
        okt = null
        kamera = null
        leser = null
        traad?.quitSafely()
        traad = null
    }

    private fun funnet(tekst: String) {
        if (ferdig) return
        if (!(tekst.startsWith("https://zkpassport.id/r?") || tekst.startsWith("zkpassport:"))) {
            info.text = "Det er ikke en forespørsel om bevis. Skann QR-koden på nettsiden."
            return
        }
        ferdig = true
        startActivity(Intent(this, ForesporselActivity::class.java).putExtra("lenke", tekst))
        finish()
    }
}
