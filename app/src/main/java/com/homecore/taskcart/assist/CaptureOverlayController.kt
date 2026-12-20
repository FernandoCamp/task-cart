package com.homecore.taskcart.assist

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class CaptureOverlayController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var activeOverlayView: View? = null
    private var statusBannerView: View? = null
    private val dismissBannerRunnable = Runnable { hideStatusBanner() }

    val isOverlayShowing: Boolean
        get() = activeOverlayView != null

    fun showSelectionOverlay(
        onFullScreen: () -> Unit,
        onRegionSelected: (Rect) -> Unit,
        onCancelled: () -> Unit
    ) {
        mainHandler.post {
            dismissSelectionOverlay()

            val density = context.resources.displayMetrics.density
            val root = FrameLayout(context)
            val canvasView = SelectionCanvasView(
                context = context,
                onTapFullScreen = {
                    dismissSelectionOverlay()
                    mainHandler.postDelayed({ onFullScreen() }, 110L)
                },
                onRegionDragged = { rect ->
                    dismissSelectionOverlay()
                    mainHandler.postDelayed({ onRegionSelected(rect) }, 110L)
                }
            )
            root.addView(
                canvasView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )

            val controlsRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding((14 * density).toInt(), (10 * density).toInt(), (14 * density).toInt(), (10 * density).toInt())
                setBackgroundColor(Color.argb(220, 24, 24, 28))
            }

            val hintText = TextView(context).apply {
                text = "Toque p/ tela toda ou arraste p/ área"
                setTextColor(Color.WHITE)
                textSize = 13f
                setPadding(0, 0, (12 * density).toInt(), 0)
            }

            val fullScreenBtn = TextView(context).apply {
                text = "Tela"
                setTextColor(Color.WHITE)
                textSize = 13f
                setBackgroundColor(Color.argb(255, 200, 90, 50))
                setPadding((12 * density).toInt(), (6 * density).toInt(), (12 * density).toInt(), (6 * density).toInt())
                setOnClickListener {
                    dismissSelectionOverlay()
                    mainHandler.postDelayed({ onFullScreen() }, 110L)
                }
            }

            val spacer = View(context).apply {
                layoutParams = LinearLayout.LayoutParams((8 * density).toInt(), 1)
            }

            val cancelBtn = TextView(context).apply {
                text = "Cancelar"
                setTextColor(Color.LTGRAY)
                textSize = 13f
                setBackgroundColor(Color.argb(220, 56, 56, 62))
                setPadding((12 * density).toInt(), (6 * density).toInt(), (12 * density).toInt(), (6 * density).toInt())
                setOnClickListener {
                    dismissSelectionOverlay()
                    onCancelled()
                }
            }

            controlsRow.addView(hintText)
            controlsRow.addView(fullScreenBtn)
            controlsRow.addView(spacer)
            controlsRow.addView(cancelBtn)

            val controlsParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply {
                topMargin = (48 * density).toInt()
            }
            root.addView(controlsRow, controlsParams)

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            )

            runCatching {
                windowManager.addView(root, params)
                activeOverlayView = root
            }
        }
    }

    fun dismissSelectionOverlay() {
        val current = activeOverlayView ?: return
        activeOverlayView = null
        runCatching { windowManager.removeViewImmediate(current) }
    }

    fun showStatusBanner(message: String, autoDismissMs: Long = 2800L) {
        mainHandler.post {
            hideStatusBanner()
            val density = context.resources.displayMetrics.density
            val banner = TextView(context).apply {
                text = message
                setTextColor(Color.WHITE)
                textSize = 13.5f
                setBackgroundColor(Color.argb(235, 28, 28, 34))
                setPadding((18 * density).toInt(), (12 * density).toInt(), (18 * density).toInt(), (12 * density).toInt())
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = (42 * density).toInt()
            }
            runCatching {
                windowManager.addView(banner, params)
                statusBannerView = banner
                if (autoDismissMs > 0L) {
                    mainHandler.postDelayed(dismissBannerRunnable, autoDismissMs)
                }
            }
        }
    }

    fun hideStatusBanner() {
        mainHandler.removeCallbacks(dismissBannerRunnable)
        val current = statusBannerView ?: return
        statusBannerView = null
        runCatching { windowManager.removeViewImmediate(current) }
    }

    fun release() {
        mainHandler.post {
            dismissSelectionOverlay()
            hideStatusBanner()
        }
    }

    private class SelectionCanvasView(
        context: Context,
        private val onTapFullScreen: () -> Unit,
        private val onRegionDragged: (Rect) -> Unit
    ) : View(context) {

        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop * 2f
        private val scrimPaint = Paint().apply {
            color = Color.argb(105, 0, 0, 0)
            style = Paint.Style.FILL
        }
        private val highlightFillPaint = Paint().apply {
            color = Color.argb(40, 255, 160, 100)
            style = Paint.Style.FILL
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(235, 110, 65)
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }

        private var startX = 0f
        private var startY = 0f
        private var currentX = 0f
        private var currentY = 0f
        private var isDragging = false

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)
            if (isDragging) {
                val rect = RectF(
                    min(startX, currentX),
                    min(startY, currentY),
                    max(startX, currentX),
                    max(startY, currentY)
                )
                canvas.drawRect(rect, highlightFillPaint)
                canvas.drawRoundRect(rect, 18f, 18f, borderPaint)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.x
                    startY = event.y
                    currentX = event.x
                    currentY = event.y
                    isDragging = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    currentX = event.x
                    currentY = event.y
                    if (!isDragging && (abs(currentX - startX) > touchSlop || abs(currentY - startY) > touchSlop)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        invalidate()
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    currentX = event.x
                    currentY = event.y
                    val widthPx = abs(currentX - startX)
                    val heightPx = abs(currentY - startY)
                    if (!isDragging || (widthPx < touchSlop && heightPx < touchSlop)) {
                        onTapFullScreen()
                    } else {
                        val loc = IntArray(2)
                        getLocationOnScreen(loc)
                        val screenRect = Rect(
                            (min(startX, currentX) + loc[0]).toInt(),
                            (min(startY, currentY) + loc[1]).toInt(),
                            (max(startX, currentX) + loc[0]).toInt(),
                            (max(startY, currentY) + loc[1]).toInt()
                        )
                        onRegionDragged(screenRect)
                    }
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }
}
