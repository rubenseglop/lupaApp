package es.rsegura.lupa

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.os.Handler
import android.os.Looper
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import android.widget.ImageView
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.MeteringPointFactory
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

class MainActivity : AppCompatActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var frozenImage: ImageView
    private lateinit var zoomBar: SeekBar
    private lateinit var zoomLabel: TextView
    private lateinit var flashButton: TextView
    private lateinit var freezeButton: TextView
    private lateinit var captureButton: TextView
    private lateinit var cameraExecutor: ExecutorService
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var frozenFile: File? = null
    private var isFrozen = false
    private var torchOn = false
    private var maxZoom = 1f
    private var currentZoom = 1f
    private var updateDownloadId = -1L
    private var receiverRegistered = false
    private val updateProgressHandler = Handler(Looper.getMainLooper())
    private var updateProgressDialog: AlertDialog? = null
    private var updateProgressBar: ProgressBar? = null
    private var updateProgressText: TextView? = null
    private var updateProgressRunnable: Runnable? = null

    private val updateDownloadReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
            val completedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
            if (completedId != updateDownloadId) return
            val uri = (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).getUriForDownloadedFile(completedId)
            stopUpdateProgress()
            if (uri != null) {
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(installIntent)
            } else {
                showMessage("No se pudo abrir el instalador. Revisa las descargas.")
            }
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startCamera() else showMessage("Necesitas permitir el acceso a la cámara para usar la lupa")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        cameraExecutor = Executors.newSingleThreadExecutor()
        buildInterface()
        if (hasCameraPermission()) startCamera() else permissionLauncher.launch(Manifest.permission.CAMERA)
        ContextCompat.registerReceiver(this, updateDownloadReceiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true
        checkForUpdates()
    }

    private fun checkForUpdates() {
        AppUpdateManager.checkForUpdate(this) { update ->
            if (update != null && !isFinishing && !isDestroyed) {
                AlertDialog.Builder(this)
                    .setTitle("Nueva versión disponible")
                    .setMessage("Lupa ${update.versionName} está disponible. ¿Quieres descargarla?")
                    .setPositiveButton("Descargar") { _, _ ->
                        updateDownloadId = AppUpdateManager.download(this, update)
                        showUpdateProgress()
                    }
                    .setNegativeButton("Más tarde", null)
                    .show()
            }
        }
    }

    private fun showUpdateProgress() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(12), dp(24), dp(8))
        }
        updateProgressText = TextView(this).apply {
            text = "Conectando con GitHub…"
            textSize = 14f
            setTextColor(0xFF20242A.toInt())
        }
        updateProgressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            isIndeterminate = true
        }
        content.addView(updateProgressText)
        content.addView(updateProgressBar, LinearLayout.LayoutParams(-1, dp(18)).apply { topMargin = dp(12) })
        updateProgressDialog = AlertDialog.Builder(this)
            .setTitle("Descargando actualización")
            .setView(content)
            .setNegativeButton("Ocultar", null)
            .create()
        updateProgressDialog?.show()

        val poll = object : Runnable {
            override fun run() {
                if (updateDownloadId < 0L || isFinishing || isDestroyed) return
                val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
                val cursor = manager.query(DownloadManager.Query().setFilterById(updateDownloadId))
                cursor.use {
                    if (it.moveToFirst()) {
                        val downloaded = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        val total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        if (total > 0L) {
                            updateProgressBar?.isIndeterminate = false
                            updateProgressBar?.progress = (downloaded * 100L / total).toInt().coerceIn(0, 100)
                            updateProgressText?.text = "${(downloaded * 100L / total).toInt()} % · ${"%.1f".format(downloaded / 1048576f)} / ${"%.1f".format(total / 1048576f)} MB"
                        } else {
                            updateProgressText?.text = "Descargando APK…"
                        }
                        if (status == DownloadManager.STATUS_FAILED) {
                            stopUpdateProgress()
                            showMessage("No se pudo descargar la actualización.")
                            return
                        }
                    }
                }
                updateProgressHandler.postDelayed(this, 300)
            }
        }
        updateProgressRunnable = poll
        updateProgressHandler.post(poll)
    }

    private fun stopUpdateProgress() {
        updateProgressRunnable?.let { updateProgressHandler.removeCallbacks(it) }
        updateProgressRunnable = null
        updateProgressDialog?.dismiss()
        updateProgressDialog = null
        updateProgressBar = null
        updateProgressText = null
    }

    private fun buildInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF101216.toInt())
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        val title = TextView(this).apply {
            text = "Lupa"
            textSize = 23f
            setTextColor(0xFFFFFFFF.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val subtitle = TextView(this).apply {
            text = "  ·  Cámara de aumento"
            textSize = 12f
            setTextColor(0xFF9AA4B2.toInt())
        }
        header.addView(title)
        header.addView(subtitle)
        val shareButton = TextView(this).apply {
            text = "▦ QR"
            textSize = 13f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF252B34.toInt())
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener { showShareAppDialog() }
        }
        header.addView(shareButton)
        root.addView(header)

        val previewFrame = FrameLayout(this).apply {
            setBackgroundColor(0xFF050607.toInt())
        }
        previewView = PreviewView(this).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
        previewFrame.addView(previewView, FrameLayout.LayoutParams(-1, -1))
        frozenImage = ImageView(this).apply {
            visibility = View.GONE
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(0xFF050607.toInt())
            contentDescription = "Imagen congelada"
        }
        previewFrame.addView(frozenImage, FrameLayout.LayoutParams(-1, -1))
        root.addView(previewFrame, LinearLayout.LayoutParams(-1, 0, 1f))

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(18))
            setBackgroundColor(0xFF171B21.toInt())
        }
        val zoomRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        zoomLabel = TextView(this).apply {
            text = "1.0×"
            textSize = 18f
            setTextColor(0xFFFFFFFF.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            minWidth = dp(58)
        }
        zoomBar = SeekBar(this).apply {
            max = 1000
            progress = 0
            progressTintList = android.content.res.ColorStateList.valueOf(0xFF70B7FF.toInt())
            thumbTintList = android.content.res.ColorStateList.valueOf(0xFF70B7FF.toInt())
        }
        zoomBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser && !isFrozen) setZoom(1f + (maxZoom - 1f) * progress / 1000f)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        zoomRow.addView(zoomLabel)
        zoomRow.addView(zoomBar, LinearLayout.LayoutParams(0, dp(42), 1f))
        controls.addView(zoomRow)

        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, 0)
        }
        flashButton = makeButton("ϟ", "Luz")
        freezeButton = makeButton("Ⅱ", "Congelar")
        captureButton = makeButton("◎", "Guardar")
        flashButton.setOnClickListener { toggleTorch() }
        freezeButton.setOnClickListener { toggleFreeze() }
        captureButton.setOnClickListener { saveImage() }
        buttons.addView(flashButton, buttonParams())
        buttons.addView(freezeButton, buttonParams())
        buttons.addView(captureButton, buttonParams())
        controls.addView(buttons)

        val hint = TextView(this).apply {
            text = "Pellizca para ampliar · Toca para enfocar"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(0xFF7F8997.toInt())
            setPadding(0, dp(12), 0, 0)
        }
        controls.addView(hint)
        root.addView(controls)
        setContentView(root)
        setupGestures()
    }

    private fun showShareAppDialog() {
        val downloadUrl = "https://github.com/rubenseglop/lupaApp/releases/latest/download/lupaApp-latest.apk"
        try {
            val hints = mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 1)
            val matrix = MultiFormatWriter().encode(downloadUrl, BarcodeFormat.QR_CODE, 720, 720, hints)
            val bitmap = android.graphics.Bitmap.createBitmap(matrix.width, matrix.height, android.graphics.Bitmap.Config.ARGB_8888)
            val pixels = IntArray(matrix.width * matrix.height) { index ->
                if (matrix.get(index % matrix.width, index / matrix.width)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            }
            bitmap.setPixels(pixels, 0, matrix.width, 0, 0, matrix.width, matrix.height)
            val content = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(20), dp(12), dp(20), dp(8))
                addView(ImageView(this@MainActivity).apply {
                    setImageBitmap(bitmap)
                    contentDescription = "Código QR para descargar Lupa"
                }, LinearLayout.LayoutParams(dp(230), dp(230)))
                addView(TextView(this@MainActivity).apply {
                    text = "Escanea el código para descargar la última versión estable de Lupa."
                    textSize = 14f
                    setPadding(0, dp(12), 0, 0)
                })
            }
            AlertDialog.Builder(this)
                .setTitle("Compartir Lupa")
                .setView(content)
                .setPositiveButton("Compartir enlace") { _, _ ->
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, downloadUrl)
                    }
                    startActivity(Intent.createChooser(intent, "Compartir Lupa"))
                }
                .setNegativeButton("Cerrar", null)
                .show()
        } catch (_: Exception) {
            showMessage("No se pudo generar el código QR.")
        }
    }

    private fun setupGestures() {
        val scaleDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (!isFrozen) setZoom((currentZoom * detector.scaleFactor).coerceIn(1f, maxZoom))
                return true
            }
        })
        previewView.setOnTouchListener { _, event ->
            scaleDetector.onTouchEvent(event)
            if (event.action == MotionEvent.ACTION_UP && !scaleDetector.isInProgress && !isFrozen) {
                val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                val action = FocusMeteringAction.Builder(point).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
                camera?.cameraControl?.startFocusAndMetering(action)
            }
            true
        }
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                provider.unbindAll()
                camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                camera?.cameraInfo?.zoomState?.observe(this) { state ->
                    maxZoom = max(1f, state.maxZoomRatio)
                    if (currentZoom > maxZoom) currentZoom = maxZoom
                    updateZoomLabel()
                    if (!isFrozen) zoomBar.progress = (((currentZoom - 1f) / (maxZoom - 1f).coerceAtLeast(0.01f)) * 1000).toInt().coerceIn(0, 1000)
                }
                flashButton.isEnabled = camera?.cameraInfo?.hasFlashUnit() == true
                flashButton.alpha = if (flashButton.isEnabled) 1f else 0.35f
            } catch (e: Exception) {
                showMessage("No se pudo iniciar la cámara")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun setZoom(value: Float) {
        currentZoom = value.coerceIn(1f, maxZoom)
        camera?.cameraControl?.setZoomRatio(currentZoom)
        updateZoomLabel()
        zoomBar.progress = (((currentZoom - 1f) / (maxZoom - 1f).coerceAtLeast(0.01f)) * 1000).toInt().coerceIn(0, 1000)
    }

    private fun updateZoomLabel() { zoomLabel.text = String.format(Locale.getDefault(), "%.1f×", currentZoom) }

    private fun toggleTorch() {
        val cam = camera ?: return
        if (!cam.cameraInfo.hasFlashUnit()) { showMessage("Este dispositivo no tiene flash") ; return }
        torchOn = !torchOn
        cam.cameraControl.enableTorch(torchOn)
        flashButton.text = if (torchOn) "ϟ\nLuz ON" else "ϟ\nLuz"
        flashButton.setTextColor(if (torchOn) 0xFF70B7FF.toInt() else 0xFFFFFFFF.toInt())
    }

    private fun toggleFreeze() {
        if (isFrozen) {
            isFrozen = false
            frozenImage.setImageDrawable(null)
            frozenImage.visibility = View.GONE
            freezeButton.text = "Ⅱ\nCongelar"
            zoomBar.isEnabled = true
            if (torchOn) camera?.cameraControl?.enableTorch(true)
            return
        }
        val capture = imageCapture ?: return
        val file = File(cacheDir, "lupa_congelada.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        capture.takePicture(options, cameraExecutor, object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                runOnUiThread {
                    if (file.exists()) {
                        frozenFile = file
                        frozenImage.setImageBitmap(BitmapFactory.decodeFile(file.absolutePath))
                        frozenImage.visibility = View.VISIBLE
                        isFrozen = true
                        freezeButton.text = "▶\nContinuar"
                        zoomBar.isEnabled = false
                        if (torchOn) camera?.cameraControl?.enableTorch(false)
                    }
                }
            }
            override fun onError(exception: ImageCaptureException) { runOnUiThread { showMessage("No se pudo congelar la imagen") } }
        })
    }

    private fun saveImage() {
        if (isFrozen) {
            val file = frozenFile
            if (file == null || !file.exists()) { showMessage("No hay imagen para guardar"); return }
            try {
                val uri = createImageUri()
                if (uri == null) { showMessage("No se pudo guardar la imagen"); return }
                contentResolver.openOutputStream(uri)?.use { output -> file.inputStream().use { it.copyTo(output) } }
                showMessage("Imagen guardada en Imágenes/Lupa")
            } catch (e: Exception) { showMessage("Error al guardar la imagen") }
            return
        }
        val capture = imageCapture ?: return
        val name = "Lupa_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Lupa")
        }
        val outputOptions = ImageCapture.OutputFileOptions.Builder(
            contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        ).build()
        capture.takePicture(outputOptions, ContextCompat.getMainExecutor(this), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) { showMessage("Imagen guardada en Imágenes/Lupa") }
            override fun onError(exception: ImageCaptureException) { showMessage("No se pudo guardar la imagen") }
        })
    }

    private fun createImageUri(): Uri? {
        val name = "Lupa_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Lupa")
        }
        return contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
    }

    private fun hasCameraPermission() = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun makeButton(symbol: String, label: String): TextView = TextView(this).apply {
        text = "$symbol\n$label"
        gravity = Gravity.CENTER
        textSize = 14f
        setTextColor(0xFFFFFFFF.toInt())
        setPadding(dp(8), dp(10), dp(8), dp(10))
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(0xFF252B34.toInt())
            cornerRadius = dp(14).toFloat()
        }
        isClickable = true
        isFocusable = true
    }

    private fun buttonParams() = LinearLayout.LayoutParams(0, dp(66), 1f).apply {
        marginStart = dp(5); marginEnd = dp(5)
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun showMessage(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        super.onDestroy()
        if (receiverRegistered) unregisterReceiver(updateDownloadReceiver)
        stopUpdateProgress()
        cameraExecutor.shutdown()
    }
}
