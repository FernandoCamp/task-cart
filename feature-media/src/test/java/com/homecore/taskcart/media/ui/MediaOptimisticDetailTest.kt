package com.homecore.taskcart.media.ui

import com.homecore.taskcart.media.data.MediaRecommendationShelf
import com.homecore.taskcart.media.data.MediaTitleSummary
import com.homecore.taskcart.media.data.WatchHistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MediaOptimisticDetailTest {

    @Test
    fun `findOptimisticTitleDetail resolves from recommendations search and watched history`() {
        val recTitle = MediaTitleSummary(
            id = "tt100",
            imdbId = "tt100",
            type = "movie",
            title = "Rec Movie",
            year = 2024,
            overview = "Great movie",
            rating = 8.4,
            genres = listOf("Sci-Fi")
        )
        val searchTitle = MediaTitleSummary(
            id = "tt200",
            imdbId = "tt200",
            type = "series",
            title = "Search Show",
            year = 2025
        )
        val watchedTitle = WatchHistoryEntry(
            id = "tt300:0:0",
            titleId = "tt300",
            title = "Watched Film",
            type = "movie",
            posterUrl = "https://img/p.jpg",
            completed = true
        )
        val state = MediaUiState(
            recommendations = listOf(MediaRecommendationShelf(id = "for_you", title = "Para você", items = listOf(recTitle))),
            searchResults = listOf(searchTitle),
            watchedHistory = listOf(watchedTitle)
        )

        val foundRec = findOptimisticTitleDetail(state, "tt100")
        assertNotNull(foundRec)
        assertEquals("Rec Movie", foundRec?.title)
        assertEquals("Great movie", foundRec?.overview)
        assertEquals(listOf("Sci-Fi"), foundRec?.genres)

        val foundSearch = findOptimisticTitleDetail(state, "tt200")
        assertEquals("Search Show", foundSearch?.title)
        assertEquals("series", foundSearch?.type)

        val foundWatched = findOptimisticTitleDetail(state, "tt300")
        assertEquals("Watched Film", foundWatched?.title)
        assertEquals("https://img/p.jpg", foundWatched?.posterUrl)

        assertNull(findOptimisticTitleDetail(state, "tt999"))
    }
}
