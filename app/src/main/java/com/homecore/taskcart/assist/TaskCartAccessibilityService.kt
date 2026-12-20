package com.homecore.taskcart.assist

import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.provider.Settings
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

class TaskCartAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var overlayController: CaptureOverlayController
    private var buttonCallback: AccessibilityButtonController.AccessibilityButtonCallback? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlayController = CaptureOverlayController(this)

        val callback = object : AccessibilityButtonController.AccessibilityButtonCallback() {
            override fun onClicked(controller: AccessibilityButtonController) {
                triggerCaptureOverlay()
            }
        }
        buttonCallback = callback
        runCatching {
            accessibilityButtonController.registerAccessibilityButtonCallback(callback)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // On-demand capture only; triggered explicitly via Accessibility Button.
    }

    override fun onInterrupt() {
        if (::overlayController.isInitialized) {
            overlayController.dismissSelectionOverlay()
        }
    }

    override fun onDestroy() {
        buttonCallback?.let { cb ->
            runCatching { accessibilityButtonController.unregisterAccessibilityButtonCallback(cb) }
        }
        if (::overlayController.isInitialized) {
            overlayController.release()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun triggerCaptureOverlay() {
        if (overlayController.isOverlayShowing) {
            overlayController.dismissSelectionOverlay()
            return
        }
        overlayController.showSelectionOverlay(
            onFullScreen = { captureAndProcess(region = null) },
            onRegionSelected = { rect -> captureAndProcess(region = rect) },
            onCancelled = { }
        )
    }

    private fun captureAndProcess(region: Rect?) {
        serviceScope.launch {
            overlayController.hideStatusBanner()
            val rawScreenshot = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                takeAccessibilityScreenshot()
            } else {
                null
            }
            val croppedBitmap = rawScreenshot?.let { bmp ->
                val cropped = ScreenTextExtractor.cropBitmapToRegion(bmp, region)
                if (cropped !== bmp && !bmp.isRecycled) {
                    bmp.recycle()
                }
                cropped
            }

            try {
                overlayController.showStatusBanner("Lendo conteúdo da tela...", autoDismissMs = 10_000L)

                val regionBounds = region?.let { RegionBounds(it.left, it.top, it.right, it.bottom) }
                val treeSnapshots = withContext(Dispatchers.Default) {
                    ScreenTextExtractor.extractNodeSnapshotsFromAccessibilityTree(
                        rootNode = rootInActiveWindow,
                        windows = windows
                    )
                }
                val treeText = ScreenTextExtractor.filterNodesByRegion(treeSnapshots, regionBounds)

                val ocrResult = if (croppedBitmap != null) {
                    runCatching { ScreenTextExtractor.extractOcrBlocks(croppedBitmap, null) }.getOrNull()
                } else {
                    null
                }
                val treeLooksLikeReceipt = LocalIntentClassifier.looksLikeReceipt(treeText)
                val ocrTextClean = ocrResult?.let { ocr ->
                    ScreenTextExtractor.filterOcrBlocksExcludingChrome(
                        ocr = ocr,
                        chromeNodes = if (treeLooksLikeReceipt) emptyList() else treeSnapshots,
                        excludeSystemBars = (region == null)
                    )
                }.orEmpty()
                val ocrTextFull = ocrResult?.fullText.orEmpty()

                val (finalText, fromOcr) = when {
                    LocalIntentClassifier.looksLikeReceipt(ocrTextClean) -> ocrTextClean to true
                    treeLooksLikeReceipt -> {
                        if (ocrTextClean.length > treeText.length) {
                            ocrTextClean to true
                        } else {
                            treeText to false
                        }
                    }
                    LocalIntentClassifier.extractCleanEvidence(treeText).length >= 8 -> treeText to false
                    ocrTextClean.isNotBlank() -> ocrTextClean to true
                    ocrTextFull.isNotBlank() -> ocrTextFull to true
                    else -> treeText to false
                }

                if (finalText.isBlank()) {
                    overlayController.showStatusBanner("Nenhum texto encontrado na área capturada.")
                    return@launch
                }

                overlayController.showStatusBanner("Classificando intenção localmente...", autoDismissMs = 12_000L)
                val classification = LocalIntentClassifier.classify(
                    context = applicationContext,
                    capturedText = finalText,
                    fromOcr = fromOcr
                )

                val capturedReceipt = if (
                    classification.intent == AssistIntent.REEMBOLSO &&
                    classification.isReceiptDocument &&
                    croppedBitmap != null
                ) {
                    val base64 = withContext(Dispatchers.Default) {
                        ScreenTextExtractor.compressBitmapToJpegBase64(croppedBitmap)
                    }
                    CapturedReceiptImage(
                        filename = "recibo_${System.currentTimeMillis()}.jpg",
                        mime = "image/jpeg",
                        base64 = base64
                    )
                } else {
                    null
                }

                AssistFlowRouter.route(
                    context = applicationContext,
                    result = classification,
                    overlayController = overlayController,
                    capturedReceipt = capturedReceipt
                )
            } finally {
                if (croppedBitmap != null && !croppedBitmap.isRecycled) {
                    croppedBitmap.recycle()
                }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun takeAccessibilityScreenshot(): Bitmap? = suspendCancellableCoroutine { cont ->
        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val hardwareBuffer = screenshot.hardwareBuffer
                    val colorSpace = screenshot.colorSpace
                    val softwareBitmap = try {
                        Bitmap.wrapHardwareBuffer(hardwareBuffer, colorSpace)?.let { hw ->
                            val copy = hw.copy(Bitmap.Config.ARGB_8888, false)
                            hw.recycle()
                            copy
                        }
                    } finally {
                        hardwareBuffer.close()
                    }
                    cont.resume(softwareBitmap)
                }

                override fun onFailure(errorCode: Int) {
                    cont.resume(null)
                }
            }
        )
    }

    companion object {
        fun isServiceEnabled(context: Context): Boolean {
            val expected = ComponentName(context, TaskCartAccessibilityService::class.java)
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabledServices
                .split(':')
                .mapNotNull { ComponentName.unflattenFromString(it) }
                .any { it == expected }
        }
    }
}
