package com.homecore.taskcart.media.clip

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * Offline local clip exporter using Android's `MediaExtractor` + `MediaMuxer`.
 * Writes a temporary MP4 under `cacheDir/clips/` and publishes it to `Movies/HomeCore Clips`.
 */
object LocalClipExporter {

    private const val DEFAULT_BUFFER_SIZE = 1024 * 1024

    suspend fun exportToGallery(
        context: Context,
        sourcePath: String,
        startMs: Long,
        endMs: Long,
        fileName: String,
        onProgress: (Float) -> Unit
    ): SavedClipResult = withContext(Dispatchers.IO) {
        val sourceFile = File(sourcePath)
        require(sourceFile.exists() && sourceFile.isFile) { "Arquivo offline não encontrado" }
        require(endMs > startMs) { "Intervalo inválido" }

        val tempDir = File(context.cacheDir, "clips").apply { mkdirs() }
        val tempFile = File(tempDir, "clip_${System.currentTimeMillis()}.mp4")

        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(sourceFile.absolutePath)
            val videoTrackIdx = findTrackIndex(extractor, "video/")
            if (videoTrackIdx < 0) {
                throw IllegalStateException("Faixa de vídeo não encontrada no arquivo local")
            }
            val audioTrackIdx = findTrackIndex(extractor, "audio/")

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val videoFormat = extractor.getTrackFormat(videoTrackIdx)
            val muxVideoTrack = muxer.addTrack(videoFormat)
            var muxAudioTrack = -1
            if (audioTrackIdx >= 0) {
                val audioFormat = extractor.getTrackFormat(audioTrackIdx)
                muxAudioTrack = runCatching { muxer.addTrack(audioFormat) }.getOrDefault(-1)
            }
            muxer.start()

            extractor.selectTrack(videoTrackIdx)
            if (muxAudioTrack >= 0) extractor.selectTrack(audioTrackIdx)

            val startUs = startMs * 1_000L
            val endUs = endMs * 1_000L
            val durUs = (endUs - startUs).coerceAtLeast(1_000L)

            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val maxInput = maxOf(
                DEFAULT_BUFFER_SIZE,
                videoFormat.getIntegerOrDefault(MediaFormat.KEY_MAX_INPUT_SIZE, DEFAULT_BUFFER_SIZE)
            )
            val buffer = ByteBuffer.allocate(maxInput)
            val info = MediaCodec.BufferInfo()

            var basePtsUs: Long? = null
            var wroteVideoSample = false
            var lastReported = -1f
            val coroutineCtx = currentCoroutineContext()

            while (coroutineCtx.isActive) {
                coroutineCtx.ensureActive()
                val trackIndex = extractor.sampleTrackIndex
                if (trackIndex < 0) break

                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs < 0L) break
                if (sampleTimeUs > endUs) {
                    if (trackIndex == videoTrackIdx) break
                    extractor.advance()
                    continue
                }

                val isVideo = trackIndex == videoTrackIdx
                val isAudio = muxAudioTrack >= 0 && trackIndex == audioTrackIdx
                if (!isVideo && !isAudio) {
                    extractor.advance()
                    continue
                }

                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                if (basePtsUs == null) {
                    if (isVideo) {
                        basePtsUs = sampleTimeUs
                    } else {
                        extractor.advance()
                        continue
                    }
                }

                val shiftedUs = (sampleTimeUs - basePtsUs).coerceAtLeast(0L)
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = shiftedUs
                info.flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0

                val targetTrack = if (isVideo) muxVideoTrack else muxAudioTrack
                muxer.writeSampleData(targetTrack, buffer, info)
                if (isVideo) {
                    wroteVideoSample = true
                    val frac = ((sampleTimeUs - startUs).toFloat() / durUs.toFloat()).coerceIn(0f, 0.9f)
                    if (frac - lastReported >= 0.03f) {
                        lastReported = frac
                        onProgress(frac)
                    }
                }
                extractor.advance()
            }

            if (!wroteVideoSample) {
                throw IllegalStateException("Não foi possível extrair quadros deste intervalo")
            }

            runCatching { muxer.stop() }
            runCatching { muxer.release() }
            muxer = null

            onProgress(0.92f)
            val saved = ClipStorageHelper.saveFileToGallery(
                context = context,
                fileName = fileName,
                sourceFile = tempFile,
                onProgress = { written, total ->
                    if (total > 0L) {
                        onProgress(0.92f + (written.toFloat() / total.toFloat()) * 0.08f)
                    }
                },
                isCancelled = { !coroutineCtx.isActive }
            )
            onProgress(1f)
            saved
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
            runCatching { if (tempFile.exists()) tempFile.delete() }
        }
    }

    private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(mimePrefix)) return i
        }
        return -1
    }

    private fun MediaFormat.getIntegerOrDefault(key: String, default: Int): Int {
        return if (containsKey(key)) getInteger(key) else default
    }
}
