package com.homecore.taskcart

import com.homecore.taskcart.data.model.ItemKind
import com.homecore.taskcart.data.remote.TaskCartApiClient
import com.homecore.taskcart.data.remote.readSseFrames
import kotlinx.coroutines.test.runTest
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskCartSseParserTest {

    @Test
    fun readSseFrames_parsesCommentsMultilineDataAndCrLf() = runTest {
        val rawStream = buildString {
            append(": keep-alive\r\n")
            append("\r\n")
            append("event: taskcart\r\n")
            append("data: {\"category\":\"tasks\",")
            append("\n")
            append("data: \"serverTime\":\"2026-12-15T00:00:00Z\",\"incremental\":false,\"items\":[]}\n")
            append("\n")
            append("event: taskcart\n")
            append("data: {\"category\":\"shopping\",\"serverTime\":\"2026-12-15T00:00:01Z\"}\n")
            append("\n")
        }

        val buffer = Buffer().writeUtf8(rawStream)
        val received = mutableListOf<Pair<String, String>>()
        readSseFrames(buffer) { event, data ->
            received.add(event to data)
        }

        assertEquals(2, received.size)
        assertEquals("taskcart", received[0].first)
        assertTrue(received[0].second.contains("\n"))

        val apiClient = TaskCartApiClient()
        val firstEvent = apiClient.decodeStreamEvent(received[0].second)
        assertEquals("tasks", firstEvent.category)
        assertEquals(false, firstEvent.incremental)
        assertNotNull(firstEvent.items)
        assertEquals(0, firstEvent.items!!.size)

        val secondEvent = apiClient.decodeStreamEvent(received[1].second)
        assertEquals("shopping", secondEvent.category)
        assertEquals("2026-12-15T00:00:01Z", secondEvent.serverTime)
    }

    @Test
    fun decodeStreamEvent_parsesItemsAndDeletions() {
        val apiClient = TaskCartApiClient()
        val json = """
            {
              "category": "tasks",
              "serverTime": "2026-12-15T00:00:05Z",
              "incremental": true,
              "items": [
                {
                  "id": 42,
                  "kind": "task",
                  "title": "Revisar SSE",
                  "createdByUserId": 1,
                  "createdAt": "2026-12-15T00:00:00Z",
                  "updatedAt": "2026-12-15T00:00:05Z"
                }
              ],
              "deletedItemIds": [7, 9]
            }
        """.trimIndent()

        val parsed = apiClient.decodeStreamEvent(json)
        assertEquals("tasks", parsed.category)
        assertEquals(true, parsed.incremental)
        assertEquals(1, parsed.items?.size)
        assertEquals(ItemKind.TASK, parsed.items?.first()?.kind)
        assertEquals(listOf(7L, 9L), parsed.deletedItemIds)
    }
}
