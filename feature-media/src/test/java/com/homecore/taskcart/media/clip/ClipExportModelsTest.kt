package com.homecore.taskcart.media.clip

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipExportModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `clip export state isBusy matches active stages only`() {
        assertFalse(ClipExportState(stage = ClipExportStage.IDLE).isBusy)
        assertTrue(ClipExportState(stage = ClipExportStage.PREPARING).isBusy)
        assertTrue(ClipExportState(stage = ClipExportStage.ENCODING).isBusy)
        assertTrue(ClipExportState(stage = ClipExportStage.DOWNLOADING).isBusy)
        assertTrue(ClipExportState(stage = ClipExportStage.SAVING).isBusy)
        assertFalse(ClipExportState(stage = ClipExportStage.COMPLETED).isBusy)
        assertFalse(ClipExportState(stage = ClipExportStage.FAILED).isBusy)
    }

    @Test
    fun `status response decodes burned subtitles and warning fields`() {
        val raw = """
            {
              "job_id": "abcdef0123456789abcdef01",
              "status": "ready",
              "progress_pct": 100,
              "stage": "Pronto para salvar",
              "filename": "spirited-away_00m15s.mp4",
              "size_bytes": 123456,
              "burned_subtitles": true,
              "subtitle_warning": null
            }
        """.trimIndent()
        val parsed = json.decodeFromString<ClipJobStatusResponse>(raw)
        assertTrue(parsed.burnedSubtitles)
        assertEquals(null, parsed.subtitleWarning)
        assertEquals(100, parsed.progressPct)

        val rawWarn = """
            {
              "job_id": "abcdef0123456789abcdef02",
              "status": "ready",
              "progress_pct": 100,
              "stage": "Pronto para salvar",
              "filename": "movie_00m10s.mp4",
              "size_bytes": 9999,
              "burned_subtitles": false,
              "subtitle_warning": "Nenhuma fala na legenda nesse trecho"
            }
        """.trimIndent()
        val parsedWarn = json.decodeFromString<ClipJobStatusResponse>(rawWarn)
        assertFalse(parsedWarn.burnedSubtitles)
        assertEquals("Nenhuma fala na legenda nesse trecho", parsedWarn.subtitleWarning)
    }

    @Test
    fun `generation ownership helper isolates cancelled and restarted exports`() {
        assertTrue(isClipExportGenerationActive(currentGeneration = 1L, taskGeneration = 1L))
        assertFalse(isClipExportGenerationActive(currentGeneration = 2L, taskGeneration = 1L))
        assertTrue(isClipExportGenerationActive(currentGeneration = 2L, taskGeneration = 2L))
        assertFalse(isClipExportGenerationActive(currentGeneration = 3L, taskGeneration = 2L))
    }
}
