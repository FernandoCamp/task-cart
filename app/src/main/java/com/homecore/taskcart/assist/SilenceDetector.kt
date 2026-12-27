package com.homecore.taskcart.assist

/**
 * Decide quando encerrar uma captura por voz com base no nível de áudio (0..1):
 * - encerra após [silenceMs] de silêncio depois que o usuário começou a falar;
 * - cancela se ninguém falar em [noSpeechTimeoutMs];
 * - encerra ao atingir [maxDurationMs].
 */
class SilenceDetector(
    private val speechThreshold: Float = 0.05f,
    private val silenceMs: Long = 1_500L,
    private val noSpeechTimeoutMs: Long = 8_000L,
    private val maxDurationMs: Long = 60_000L
) {
    enum class Decision { CONTINUE, STOP_SPEECH_ENDED, STOP_MAX_DURATION, CANCEL_NO_SPEECH }

    @Volatile
    private var startedAtMs: Long = -1L

    @Volatile
    private var lastSpeechAtMs: Long = -1L

    val hasSpeech: Boolean get() = lastSpeechAtMs >= 0L

    fun onLevel(level: Float, nowMs: Long): Decision {
        if (startedAtMs < 0L) startedAtMs = nowMs
        if (level >= speechThreshold) lastSpeechAtMs = nowMs

        val elapsed = nowMs - startedAtMs
        return when {
            elapsed >= maxDurationMs -> Decision.STOP_MAX_DURATION
            hasSpeech && nowMs - lastSpeechAtMs >= silenceMs -> Decision.STOP_SPEECH_ENDED
            !hasSpeech && elapsed >= noSpeechTimeoutMs -> Decision.CANCEL_NO_SPEECH
            else -> Decision.CONTINUE
        }
    }
}
