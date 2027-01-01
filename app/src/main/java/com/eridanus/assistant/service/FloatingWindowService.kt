package com.eridanus.assistant.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.Base64
import android.util.DisplayMetrics
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.eridanus.assistant.R
import com.eridanus.assistant.data.ConfigManager
import com.eridanus.assistant.net.EridanusApiClient
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.abs

class FloatingWindowService : Service() {

    private val tag = "FloatingWindowService"

    companion object {
        const val ACTION_START = "ACTION_START"
        const val ACTION_STOP = "ACTION_STOP"
        const val EXTRA_RESULT_CODE = "EXTRA_RESULT_CODE"
        const val EXTRA_RESULT_DATA = "EXTRA_RESULT_DATA"
        private const val NOTIFICATION_ID = 2001
        private const val CHANNEL_ID = "eridanus_floating_service"
    }

    private lateinit var windowManager: WindowManager
    private lateinit var configManager: ConfigManager
    private lateinit var apiClient: EridanusApiClient

    private var floatingBallView: View? = null
    private var dialogCardView: View? = null

    private var ballLayoutParams: WindowManager.LayoutParams? = null
    private var dialogLayoutParams: WindowManager.LayoutParams? = null

    private var mediaProjectionManager: MediaProjectionManager? = null
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private var screenWidth = 1080
    private var screenHeight = 1920
    private var screenDensity = 320

    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())
    private var isAnalyzing = false
    private var isAutoPilotEnabled = false
    private var autoPilotJob: Job? = null
    private var lastRecognizedHash = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        configManager = ConfigManager(this)
        apiClient = EridanusApiClient(
            serverBaseUrl = configManager.serverUrl,
            sessionToken = configManager.sessionToken,
            staticAuthToken = configManager.authToken,
            allowInsecureSsl = configManager.allowInsecureSsl
        )
        mediaProjectionManager =
            getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        screenWidth = metrics.widthPixels
        screenHeight = metrics.heightPixels
        screenDensity = metrics.densityDpi

        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        if (action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        @Suppress("DEPRECATION")
        val resultData = intent?.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)

        if (resultCode != 0 && resultData != null && mediaProjection == null) {
            try {
                mediaProjection = mediaProjectionManager?.getMediaProjection(resultCode, resultData)
                setupVirtualDisplay()
            } catch (e: Exception) {
                Log.e(tag, "Failed to get MediaProjection", e)
            }
        }

        apiClient.updateConfig(
            newUrl = configManager.serverUrl,
            newSessionToken = configManager.sessionToken,
            newStaticAuthToken = configManager.authToken
        )
        initFloatingViews()
        configManager.isFloatingRunning = true
        return START_STICKY
    }

    private fun setupVirtualDisplay() {
        try {
            imageReader?.close()
            virtualDisplay?.release()
            imageReader = ImageReader.newInstance(screenWidth, screenHeight, PixelFormat.RGBA_8888, 2)
            virtualDisplay = mediaProjection?.createVirtualDisplay(
                "ScreenCapture",
                screenWidth,
                screenHeight,
                screenDensity,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader?.surface,
                null,
                null
            )
        } catch (e: Exception) {
            Log.e(tag, "setupVirtualDisplay error", e)
        }
    }

    private fun getLayoutType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    @SuppressLint("ClickableViewAccessibility", "InflateParams")
    private fun initFloatingViews() {
        val themedContext = ContextThemeWrapper(this, R.style.Theme_EridanusAssistant)
        val layoutInflater = LayoutInflater.from(themedContext)

        if (floatingBallView == null) {
            floatingBallView = layoutInflater.inflate(R.layout.layout_floating_ball, null)
            val ballSize = (56 * resources.displayMetrics.density).toInt()
            ballLayoutParams = WindowManager.LayoutParams(
                ballSize,
                ballSize,
                getLayoutType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = screenWidth - ballSize - 24
                y = screenHeight / 3
            }

            var initialX = 0
            var initialY = 0
            var initialTouchX = 0f
            var initialTouchY = 0f
            var isMoving = false

            floatingBallView?.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = ballLayoutParams?.x ?: 0
                        initialY = ballLayoutParams?.y ?: 0
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        isMoving = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - initialTouchX).toInt()
                        val dy = (event.rawY - initialTouchY).toInt()
                        if (abs(dx) > 10 || abs(dy) > 10) isMoving = true
                        ballLayoutParams?.x = initialX + dx
                        ballLayoutParams?.y = initialY + dy
                        try {
                            windowManager.updateViewLayout(floatingBallView, ballLayoutParams)
                        } catch (_: Exception) {}
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!isMoving) toggleDialogCard()
                        true
                    }
                    else -> false
                }
            }

            try {
                windowManager.addView(floatingBallView, ballLayoutParams)
            } catch (e: Exception) {
                Log.e(tag, "addView floatingBallView failed", e)
            }
        }

        if (dialogCardView == null) {
            dialogCardView = layoutInflater.inflate(R.layout.layout_floating_dialog, null)
            dialogLayoutParams = WindowManager.LayoutParams(
                (320 * resources.displayMetrics.density).toInt(),
                WindowManager.LayoutParams.WRAP_CONTENT,
                getLayoutType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }

            val tvTitle = dialogCardView?.findViewById<TextView>(R.id.tvTitle)
            tvTitle?.text = "${configManager.botName} 屏幕助理"

            dialogCardView?.findViewById<ImageView>(R.id.ivClose)?.setOnClickListener {
                hideDialogCard()
            }

            dialogCardView?.findViewById<Button>(R.id.btnReCapture)?.setOnClickListener {
                captureAndAnalyze(isAuto = false)
            }

            val switchAuto = dialogCardView?.findViewById<SwitchMaterial>(R.id.switchAutoPilot)
            switchAuto?.setOnCheckedChangeListener { _, isChecked ->
                isAutoPilotEnabled = isChecked
                if (isChecked) {
                    Toast.makeText(this, "已开启主动感知，每 4 秒自动识别屏幕变化", Toast.LENGTH_SHORT).show()
                    startAutoPilotMode()
                } else {
                    stopAutoPilotMode()
                }
            }

            dialogCardView?.visibility = View.GONE
            try {
                windowManager.addView(dialogCardView, dialogLayoutParams)
            } catch (e: Exception) {
                Log.e(tag, "addView dialogCardView failed", e)
            }
        }
    }

    private fun toggleDialogCard() {
        dialogCardView?.let { card ->
            if (card.visibility == View.VISIBLE) {
                hideDialogCard()
            } else {
                showDialogCard()
                captureAndAnalyze(isAuto = false)
            }
        }
    }

    private fun showDialogCard() {
        dialogCardView?.let { card ->
            card.visibility = View.VISIBLE
            try {
                windowManager.updateViewLayout(card, dialogLayoutParams)
            } catch (_: Exception) {}
        }
    }

    private fun hideDialogCard() {
        dialogCardView?.visibility = View.GONE
    }

    private fun startAutoPilotMode() {
        autoPilotJob?.cancel()
        autoPilotJob = serviceScope.launch {
            while (isActive && isAutoPilotEnabled) {
                delay(4000)
                if (!isAnalyzing && dialogCardView?.visibility != View.VISIBLE) {
                    captureAndAnalyze(isAuto = true)
                }
            }
        }
    }

    private fun stopAutoPilotMode() {
        autoPilotJob?.cancel()
        autoPilotJob = null
    }

    private suspend fun captureCurrentBitmap(): Bitmap? = withContext(Dispatchers.IO) {
        val reader = imageReader ?: return@withContext null
        var image: Image? = null
        try {
            image = reader.acquireLatestImage() ?: return@withContext null
            val planes = image.planes
            val buffer: ByteBuffer = planes[0].buffer
            val pixelStride = planes[0].pixelStride
            val rowStride = planes[0].rowStride
            val rowPadding = rowStride - pixelStride * screenWidth

            val bitmap = Bitmap.createBitmap(
                screenWidth + rowPadding / pixelStride,
                screenHeight,
                Bitmap.Config.ARGB_8888
            )
            bitmap.copyPixelsFromBuffer(buffer)

            val cropped = Bitmap.createBitmap(bitmap, 0, 0, screenWidth, screenHeight)
            bitmap.recycle()
            cropped
        } catch (e: Exception) {
            Log.e(tag, "captureCurrentBitmap error", e)
            null
        } finally {
            image?.close()
        }
    }

    private fun captureAndAnalyze(isAuto: Boolean) {
        if (isAnalyzing) return
        isAnalyzing = true

        serviceScope.launch {
            val tvResult = dialogCardView?.findViewById<TextView>(R.id.tvResult)
            val pbLoading = dialogCardView?.findViewById<ProgressBar>(R.id.pbLoading)
            val ivReplyImage = dialogCardView?.findViewById<ImageView>(R.id.ivReplyImage)

            ivReplyImage?.visibility = View.GONE

            if (!isAuto) {
                showDialogCard()
                tvResult?.text = "正在感知屏幕内容，助理分析中..."
                pbLoading?.visibility = View.VISIBLE
            }

            try {
                val bitmap = captureCurrentBitmap()
                if (bitmap == null) {
                    if (!isAuto) {
                        tvResult?.text = "未获取到屏幕画面，请确认录屏截屏权限是否已授予"
                        pbLoading?.visibility = View.GONE
                    }
                    isAnalyzing = false
                    return@launch
                }

                // Offline Chinese + Latin ML Kit OCR pre-scan
                val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
                val inputImage = InputImage.fromBitmap(bitmap, 0)

                val recognizedText = withTimeoutOrNull(5000) {
                    val deferred = CompletableDeferred<String>()
                    recognizer.process(inputImage)
                        .addOnSuccessListener { visionText -> deferred.complete(visionText.text) }
                        .addOnFailureListener { deferred.complete("") }
                    deferred.await()
                } ?: ""

                val textHash = recognizedText.trim().hashCode()
                if (isAuto && textHash == lastRecognizedHash && recognizedText.isNotBlank()) {
                    bitmap.recycle()
                    isAnalyzing = false
                    return@launch
                }
                lastRecognizedHash = textHash

                if (isAuto) {
                    showDialogCard()
                    tvResult?.text = "检测到屏幕变化，助理分析中..."
                    pbLoading?.visibility = View.VISIBLE
                }

                val base64Image = withContext(Dispatchers.IO) {
                    val scaled = Bitmap.createScaledBitmap(
                        bitmap,
                        (bitmap.width * 0.6).toInt().coerceAtLeast(1),
                        (bitmap.height * 0.6).toInt().coerceAtLeast(1),
                        true
                    )
                    bitmap.recycle()
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 75, out)
                    val bytes = out.toByteArray()
                    scaled.recycle()
                    Base64.encodeToString(bytes, Base64.NO_WRAP)
                }

                val promptBuilder = StringBuilder()
                promptBuilder.append("【智能助理 · 屏幕理解及分析指导】\n")
                if (recognizedText.isNotBlank()) {
                    promptBuilder.append("【屏幕 OCR 文本】: ").append(recognizedText).append("\n\n")
                }
                promptBuilder.append("请作为我的贴身智能助理，仔细查看当前屏幕画面：\n")
                promptBuilder.append("1. 若画面中出现外文界面，精准翻译核心文本和功能按钮；\n")
                promptBuilder.append("2. 结合上下文清晰指出当前界面操作状态，给出下一步简明建议。")

                apiClient.updateConfig(
                    newUrl = configManager.serverUrl,
                    newSessionToken = configManager.sessionToken,
                    newStaticAuthToken = configManager.authToken
                )
                val result = apiClient.askAssistant(
                    prompt = promptBuilder.toString(),
                    imageBase64 = base64Image,
                    bindQqId = configManager.bindQqId,
                    atBot = false,
                    chatMode = "private"
                )

                pbLoading?.visibility = View.GONE
                if (result.isSuccess) {
                    val resp = result.getOrNull()
                    tvResult?.text = resp?.reply ?: resp?.message ?: "（无回复内容）"
                    ivReplyImage?.visibility = View.GONE
                } else {
                    val errMsg = result.exceptionOrNull()?.message ?: "连接失败"
                    tvResult?.text = "助理分析失败: $errMsg"
                }
            } catch (e: Exception) {
                pbLoading?.visibility = View.GONE
                tvResult?.text = "发生异常: ${e.message ?: ""}"
            } finally {
                isAnalyzing = false
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Eridanus 悬浮助理服务",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "保持悬浮球前台运行，捕获屏幕并提供智能建议"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("${configManager.botName} 悬浮助理已运行")
            .setContentText("悬浮球已常驻屏幕边缘，点击即可捕获分析")
            .setSmallIcon(R.drawable.ic_notification_starwing)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopAutoPilotMode()
        serviceScope.cancel()
        floatingBallView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
        }
        dialogCardView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
        }
        virtualDisplay?.release()
        imageReader?.close()
        mediaProjection?.stop()
        configManager.isFloatingRunning = false
    }
}
