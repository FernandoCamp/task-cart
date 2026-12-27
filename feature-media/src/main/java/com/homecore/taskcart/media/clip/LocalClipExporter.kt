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
        audioIndex: Int = 0,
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
            val audioTracks = findTrackIndices(extractor, "audio/")
            val audioTrackIdx = if (audioTracks.isNotEmpty()) {
                audioTracks.getOrNull(audioIndex) ?: audioTracks.first()
            } else {
                -1
            }

            val activeMuxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = activeMuxer
            val videoFormat = extractor.getTrackFormat(videoTrackIdx)
            val muxVideoTrack = activeMuxer.addTrack(videoFormat)
            var muxAudioTrack = -1
            var audioWarning: String? = null
            if (audioTrackIdx >= 0) {
                val audioFormat = extractor.getTrackFormat(audioTrackIdx)
                muxAudioTrack = runCatching { activeMuxer.addTrack(audioFormat) }.getOrDefault(-1)
                if (muxAudioTrack < 0) {
                    audioWarning = "Áudio não pôde ser incluído no MP4 (codec incompatível)"
                }
            }
            activeMuxer.start()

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
            var buffer = ByteBuffer.allocate(maxInput)
            val info = MediaCodec.BufferInfo()

            data class BufferedSample(
                val isVideo: Boolean,
                val data: ByteArray,
                val sampleTimeUs: Long,
                val flags: Int
            )

            val initialSamples = mutableListOf<BufferedSample>()
            var initialVideoCount = 0
            var basePtsUs: Long? = null
            var wroteVideoSample = false
            var lastVideoWrittenPtsUs = Long.MIN_VALUE
            var lastAudioWrittenPtsUs = Long.MIN_VALUE
            var lastReported = -1f
            val coroutineCtx = currentCoroutineContext()

            fun writeSample(
                isVideo: Boolean,
                sampleBuf: ByteBuffer,
                sampleSize: Int,
                sampleTimeUs: Long,
                flags: Int,
                base: Long
            ) {
                val shifted = sampleTimeUs - base
                if (shifted < 0L) return
                if (!isVideo) {
                    if (shifted <= lastAudioWrittenPtsUs) return
                    lastAudioWrittenPtsUs = shifted
                } else {
                    if (shifted == lastVideoWrittenPtsUs) return
                    lastVideoWrittenPtsUs = shifted
                }
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = shifted
                info.flags = flags
                val targetTrack = if (isVideo) muxVideoTrack else muxAudioTrack
                activeMuxer.writeSampleData(targetTrack, sampleBuf, info)
                if (isVideo) {
                    wroteVideoSample = true
                    val frac = ((sampleTimeUs - startUs).toFloat() / durUs.toFloat()).coerceIn(0f, 0.9f)
                    if (frac - lastReported >= 0.03f) {
                        lastReported = frac
                        onProgress(frac)
                    }
                }
            }

            fun flushInitialSamples() {
                if (basePtsUs != null) return
                val minVideoPts = initialSamples.asSequence().filter { it.isVideo }.minOfOrNull { it.sampleTimeUs }
                    ?: return
                val computedBase = minVideoPts
                basePtsUs = computedBase
                for (s in initialSamples) {
                    val tmpBuf = ByteBuffer.wrap(s.data)
                    writeSample(s.isVideo, tmpBuf, s.data.size, s.sampleTimeUs, s.flags, computedBase)
                }
                initialSamples.clear()
            }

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

                var sampleSize: Int
                while (true) {
                    buffer.clear()
                    try {
                        sampleSize = extractor.readSampleData(buffer, 0)
                        break
                    } catch (_: IllegalArgumentException) {
                        val nextSize = maxOf(buffer.capacity() * 2, DEFAULT_BUFFER_SIZE)
                        buffer = ByteBuffer.allocate(nextSize)
                    }
                }
                if (sampleSize < 0) break

                val sampleFlags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0

                val currentBase = basePtsUs
                if (currentBase == null) {
                    if (isVideo || initialVideoCount > 0) {
                        val bytes = ByteArray(sampleSize)
                        buffer.position(0)
                        buffer.limit(sampleSize)
                        buffer.get(bytes)
                        initialSamples.add(BufferedSample(isVideo, bytes, sampleTimeUs, sampleFlags))
                        if (isVideo) initialVideoCount++
                        if (initialVideoCount >= INITIAL_REORDER_BUFFER_FRAMES) {
                            flushInitialSamples()
                        }
                    }
                } else {
                    writeSample(isVideo, buffer, sampleSize, sampleTimeUs, sampleFlags, currentBase)
                }
                extractor.advance()
            }

            if (basePtsUs == null && initialSamples.isNotEmpty()) {
                flushInitialSamples()
            }

            if (!wroteVideoSample) {
                throw IllegalStateException("Não foi possível extrair quadros deste intervalo")
            }

            runCatching { activeMuxer.stop() }
            runCatching { activeMuxer.release() }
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
            saved.copy(warning = audioWarning)
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
            runCatching { if (tempFile.exists()) tempFile.delete() }
        }
    }

    private const val INITIAL_REORDER_BUFFER_FRAMES = 12

    private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(mimePrefix)) return i
        }
        return -1
    }

    private fun findTrackIndices(extractor: MediaExtractor, mimePrefix: String): List<Int> {
        val result = mutableListOf<Int>()
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(mimePrefix)) result.add(i)
        }
        return result
    }

    private fun MediaFormat.getIntegerOrDefault(key: String, default: Int): Int {
        return if (containsKey(key)) getInteger(key) else default
    }
}
