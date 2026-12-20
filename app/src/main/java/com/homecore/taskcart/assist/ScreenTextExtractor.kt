package com.homecore.taskcart.assist

import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Base64
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class RegionBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val isEmpty: Boolean
        get() = left >= right || top >= bottom

    fun normalized(): RegionBounds = RegionBounds(
        left = minOf(left, right),
        top = minOf(top, bottom),
        right = maxOf(left, right),
        bottom = maxOf(top, bottom)
    )

    fun intersects(other: RegionBounds): Boolean =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom
}

data class TextNodeSnapshot(
    val text: String,
    val bounds: RegionBounds,
    val topOrder: Int = bounds.top
)

data class OcrTextBlock(
    val text: String,
    val bounds: RegionBounds
)

data class OcrExtractionResult(
    val fullText: String,
    val blocks: List<OcrTextBlock>,
    val imageWidth: Int,
    val imageHeight: Int
)

object ScreenTextExtractor {

    private const val OWN_PACKAGE = "com.homecore.taskcart"

    fun extractFromAccessibilityTree(
        rootNode: AccessibilityNodeInfo?,
        windows: List<AccessibilityWindowInfo>?,
        region: Rect? = null
    ): String {
        val snapshots = extractNodeSnapshotsFromAccessibilityTree(rootNode, windows)
        val regionBounds = region?.let { RegionBounds(it.left, it.top, it.right, it.bottom) }
        return filterNodesByRegion(snapshots, regionBounds)
    }

    fun extractNodeSnapshotsFromAccessibilityTree(
        rootNode: AccessibilityNodeInfo?,
        windows: List<AccessibilityWindowInfo>?,
        region: Rect? = null
    ): List<TextNodeSnapshot> {
        val snapshots = mutableListOf<TextNodeSnapshot>()

        val windowRoots = windows
            .orEmpty()
            .filter { window ->
                val root = window.root
                val isOwn = root?.packageName?.toString() == OWN_PACKAGE
                !isOwn && root != null
            }
            .mapNotNull { it.root }

        val rootsToScan = when {
            windowRoots.isNotEmpty() -> windowRoots
            rootNode != null && rootNode.packageName?.toString() != OWN_PACKAGE -> listOf(rootNode)
            else -> emptyList()
        }

        for (root in rootsToScan) {
            collectNodeSnapshots(root, snapshots, depth = 0)
        }

        val normalizedRegion = region?.let { RegionBounds(it.left, it.top, it.right, it.bottom).normalized() }
        return if (normalizedRegion == null) {
            snapshots
        } else {
            snapshots.filter { it.bounds.intersects(normalizedRegion) }
        }
    }

    private fun collectNodeSnapshots(
        node: AccessibilityNodeInfo,
        out: MutableList<TextNodeSnapshot>,
        depth: Int
    ) {
        if (depth > 48) return
        if (node.packageName?.toString() == OWN_PACKAGE) return
        if (!node.isVisibleToUser) return

        val bounds = Rect()
        node.getBoundsInScreen(bounds)

        val rawText = node.text?.toString()?.trim().orEmpty()
        val rawDesc = node.contentDescription?.toString()?.trim().orEmpty()
        val chosen = when {
            rawText.isNotBlank() -> rawText
            rawDesc.isNotBlank() -> rawDesc
            else -> ""
        }
        if (chosen.isNotBlank() && !bounds.isEmpty) {
            out.add(
                TextNodeSnapshot(
                    text = chosen,
                    bounds = RegionBounds(bounds.left, bounds.top, bounds.right, bounds.bottom),
                    topOrder = bounds.top
                )
            )
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectNodeSnapshots(child, out, depth + 1)
        }
    }

    fun filterNodesByRegion(
        nodes: List<TextNodeSnapshot>,
        region: RegionBounds?
    ): String {
        val normalizedRegion = region?.normalized()

        val seen = LinkedHashSet<String>()
        nodes
            .asSequence()
            .filter { snap ->
                normalizedRegion == null || snap.bounds.intersects(normalizedRegion)
            }
            .sortedWith(compareBy({ it.bounds.top / 24 }, { it.bounds.left }))
            .forEach { snap ->
                val clean = snap.text.replace(Regex("\\s+"), " ").trim()
                if (clean.isNotBlank()) {
                    seen.add(clean)
                }
            }

        return seen.joinToString(separator = "\n").trim()
    }

    suspend fun extractWithOcrFallback(
        bitmap: Bitmap,
        region: Rect? = null
    ): String = extractOcrBlocks(bitmap, region).fullText

    suspend fun extractOcrBlocks(
        bitmap: Bitmap,
        region: Rect? = null
    ): OcrExtractionResult {
        val cropped = cropBitmapToRegion(bitmap, region)
        return try {
            val image = InputImage.fromBitmap(cropped, 0)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                suspendCancellableCoroutine { cont ->
                    recognizer.process(image)
                        .addOnSuccessListener { visionText ->
                            val blocks = visionText.textBlocks
                                .mapNotNull { block ->
                                    val box = block.boundingBox ?: return@mapNotNull null
                                    val cleanText = block.text.trim()
                                    if (cleanText.isBlank()) return@mapNotNull null
                                    OcrTextBlock(
                                        text = cleanText,
                                        bounds = RegionBounds(box.left, box.top, box.right, box.bottom)
                                    )
                                }
                                .sortedWith(compareBy({ it.bounds.top / 24 }, { it.bounds.left }))
                            cont.resume(
                                OcrExtractionResult(
                                    fullText = visionText.text.trim(),
                                    blocks = blocks,
                                    imageWidth = cropped.width,
                                    imageHeight = cropped.height
                                )
                            )
                        }
                        .addOnFailureListener { exc ->
                            cont.resumeWithException(exc)
                        }
                }
            } finally {
                recognizer.close()
            }
        } finally {
            if (cropped !== bitmap && !cropped.isRecycled) {
                cropped.recycle()
            }
        }
    }

    fun filterOcrBlocksExcludingChrome(
        ocr: OcrExtractionResult,
        chromeNodes: List<TextNodeSnapshot>,
        excludeSystemBars: Boolean
    ): String {
        if (ocr.blocks.isEmpty()) {
            return ocr.fullText.trim()
        }

        val imgHeight = ocr.imageHeight
        val topBarCutoff = (imgHeight * 0.045f).toInt()
        val bottomBarCutoff = (imgHeight * 0.94f).toInt()
        val topChromeMaxY = (imgHeight * 0.16f).toInt()
        val bottomChromeMinY = (imgHeight * 0.86f).toInt()
        val maxChromeHeight = (imgHeight * 0.12f).toInt()

        val smallChromeBounds = if (excludeSystemBars && imgHeight > 0) {
            chromeNodes.mapNotNull { node ->
                val b = node.bounds.normalized()
                val height = b.bottom - b.top
                if (height in 1 until maxChromeHeight && (b.top < topChromeMaxY || b.bottom > bottomChromeMinY)) {
                    b
                } else {
                    null
                }
            }
        } else {
            emptyList()
        }

        return ocr.blocks
            .asSequence()
            .filter { block ->
                if (!excludeSystemBars || imgHeight <= 0) return@filter true
                val b = block.bounds.normalized()
                if (b.bottom <= topBarCutoff || b.top >= bottomBarCutoff) {
                    return@filter false
                }
                val centerX = (b.left + b.right) / 2
                val centerY = (b.top + b.bottom) / 2
                val blockArea = ((b.right - b.left).coerceAtLeast(1).toLong() * (b.bottom - b.top).coerceAtLeast(1).toLong())
                val overlapsChrome = smallChromeBounds.any { chrome ->
                    val centerInside = centerX in chrome.left..chrome.right && centerY in chrome.top..chrome.bottom
                    if (centerInside) return@any true
                    val interLeft = maxOf(b.left, chrome.left)
                    val interRight = minOf(b.right, chrome.right)
                    val interTop = maxOf(b.top, chrome.top)
                    val interBottom = minOf(b.bottom, chrome.bottom)
                    if (interLeft < interRight && interTop < interBottom) {
                        val interArea = (interRight - interLeft).toLong() * (interBottom - interTop).toLong()
                        interArea * 2L >= blockArea
                    } else {
                        false
                    }
                }
                !overlapsChrome
            }
            .map { it.text.trim() }
            .filter { it.isNotBlank() }
            .joinToString("\n")
            .trim()
    }

    fun compressBitmapToJpegBase64(
        bitmap: Bitmap,
        maxDim: Int = 1600,
        quality: Int = 84
    ): String {
        val largest = maxOf(bitmap.width, bitmap.height).coerceAtLeast(1)
        val scale = minOf(1f, maxDim.toFloat() / largest)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        return try {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } finally {
            if (scaled !== bitmap && !scaled.isRecycled) {
                scaled.recycle()
            }
        }
    }

    internal fun cropBitmapToRegion(bitmap: Bitmap, region: Rect?): Bitmap {
        if (region == null) return bitmap
        val left = minOf(region.left, region.right).coerceIn(0, (bitmap.width - 1).coerceAtLeast(0))
        val top = minOf(region.top, region.bottom).coerceIn(0, (bitmap.height - 1).coerceAtLeast(0))
        val right = maxOf(region.left, region.right).coerceIn(left + 1, bitmap.width)
        val bottom = maxOf(region.top, region.bottom).coerceIn(top + 1, bitmap.height)
        val width = (right - left).coerceAtLeast(1)
        val height = (bottom - top).coerceAtLeast(1)
        if (left == 0 && top == 0 && width == bitmap.width && height == bitmap.height) {
            return bitmap
        }
        return Bitmap.createBitmap(bitmap, left, top, width, height)
    }
}
