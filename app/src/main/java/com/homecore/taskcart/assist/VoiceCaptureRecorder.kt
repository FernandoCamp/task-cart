package com.homecore.taskcart.assist

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** Resultado de uma captura por voz (WAV PCM 16 kHz mono 16-bit, ideal para ASR). */
data class VoiceCaptureResult(
    val file: File,
    val durationMs: Long
)

/**
 * Grava o microfone enquanto o usuário segura o botão e grava um WAV PCM 16 kHz mono.
 * Nível de áudio normalizado (0..1) é publicado em [onLevel] para animar a UI.
 */
class VoiceCaptureRecorder(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var stopRequested = false
    @Volatile private var cancelled = false
    private var startedAtMs = 0L

    val isRecording: Boolean get() = job?.isActive == true

    /**
     * Inicia a gravação. [onFinished] é chamado (thread de IO) quando a gravação termina
     * normalmente ou null se foi cancelada / falhou / ficou curta demais.
     */
    @SuppressLint("MissingPermission")
    fun start(
        onLevel: (Float) -> Unit,
        onFinished: (VoiceCaptureResult?) -> Unit
    ) {
        if (isRecording) return
        stopRequested = false
        cancelled = false
        startedAtMs = System.currentTimeMillis()

        job = scope.launch {
            val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL, ENCODING)
            if (minBuf <= 0) {
                onFinished(null)
                return@launch
            }
            val bufferSize = maxOf(minBuf, SAMPLE_RATE / 5 * 2)
            val record = runCatching {
                AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE, CHANNEL, ENCODING, bufferSize)
            }.getOrNull()
            if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
                record?.release()
                onFinished(null)
                return@launch
            }

            val dir = File(context.cacheDir, VOICE_DIR).apply { mkdirs() }
            pruneOldCaptures(dir)
            val out = File(dir, "voice_${System.currentTimeMillis()}.wav")
            var totalBytes = 0L
            val buffer = ShortArray(bufferSize / 2)

            try {
                RandomAccessFile(out, "rw").use { raf ->
                    raf.setLength(0)
                    raf.write(ByteArray(WAV_HEADER_BYTES)) // cabeçalho reservado, preenchido no final
                    record.startRecording()
                    val bytes = ByteBuffer.allocate(buffer.size * 2).order(ByteOrder.LITTLE_ENDIAN)
                    while (isActive && !stopRequested) {
                        val read = record.read(buffer, 0, buffer.size)
                        if (read <= 0) continue
                        var peak = 0
                        bytes.clear()
                        for (i in 0 until read) {
                            val s = buffer[i]
                            bytes.putShort(s)
                            val a = abs(s.toInt())
                            if (a > peak) peak = a
                        }
                        raf.write(bytes.array(), 0, read * 2)
                        totalBytes += read * 2L
                        onLevel((peak / 32768f).coerceIn(0f, 1f))
                    }
                    writeWavHeader(raf, totalBytes)
                }
            } catch (_: Throwable) {
                out.delete()
                onFinished(null)
                return@launch
            } finally {
                runCatching { record.stop() }
                record.release()
                onLevel(0f)
            }

            val durationMs = totalBytes * 1000L / (SAMPLE_RATE * 2L)
            if (cancelled || durationMs < MIN_DURATION_MS) {
                out.delete()
                onFinished(null)
            } else {
                onFinished(VoiceCaptureResult(out, durationMs))
            }
        }
    }

    /** Finaliza a gravação e entrega o arquivo. */
    fun stop() {
        stopRequested = true
    }

    /** Descarta a gravação em andamento. */
    fun cancel() {
        cancelled = true
        stopRequested = true
    }

    private fun writeWavHeader(raf: RandomAccessFile, dataBytes: Long) {
        val header = ByteBuffer.allocate(WAV_HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt((36 + dataBytes).toInt())
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(1) // mono
        header.putInt(SAMPLE_RATE)
        header.putInt(SAMPLE_RATE * 2) // byte rate
        header.putShort(2) // block align
        header.putShort(16) // bits per sample
        header.put("data".toByteArray())
        header.putInt(dataBytes.toInt())
        raf.seek(0)
        raf.write(header.array())
    }

    private fun pruneOldCaptures(dir: File) {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".wav") } ?: return
        files.sortedByDescending { it.lastModified() }.drop(MAX_KEPT_CAPTURES).forEach { it.delete() }
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val MIN_DURATION_MS = 400L
        private const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
        private const val WAV_HEADER_BYTES = 44
        private const val VOICE_DIR = "voice_captures"
        private const val MAX_KEPT_CAPTURES = 5
    }
}
