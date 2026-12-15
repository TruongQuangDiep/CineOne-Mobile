package com.example.cineone.data.repository

import com.example.cineone.domain.model.AiExtractedCriteria
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantIntentGuardTest {

    private fun allows(
        query: String,
        criteria: AiExtractedCriteria = AiExtractedCriteria(),
        hasContext: Boolean = false,
        awaitingTime: Boolean = false
    ): Boolean {
        return AssistantIntentGuard.allowsSearch(
            query = query,
            extracted = criteria,
            hasContext = hasContext,
            awaitingTimeClarification = awaitingTime
        )
    }

    @Test
    fun rejectsAbusiveInputEvenWithOldContext() {
        assertTrue(AssistantIntentGuard.isAbusive("con cặc"))

        assertFalse(
            allows(
                query = "con cặc",
                hasContext = true,
                awaitingTime = true
            )
        )
    }

    @Test
    fun rejectsUnrelatedInput() {
        assertFalse(allows("asdfgh"))
        assertFalse(allows("tôi muốn nấu cơm"))
    }

    @Test
    fun acceptsExplicitSearchRequest() {
        assertTrue(allows("Tìm phim hài tối mai ở CGV"))
        assertTrue(allows("Có phim gì đang chiếu?"))
    }

    @Test
    fun acceptsRecognizedShortCriteria() {
        assertTrue(
            allows(
                "CGV",
                AiExtractedCriteria(brand = "CGV")
            )
        )

        assertTrue(
            allows(
                "ngày mai",
                AiExtractedCriteria(date = "2030-01-02")
            )
        )

        assertTrue(
            allows(
                "Dune",
                AiExtractedCriteria(movieTitle = "Dune")
            )
        )
    }

    @Test
    fun acceptsTimeAndContextCommands() {
        assertTrue(allows("19:30"))
        assertTrue(allows("8 giờ"))

        assertTrue(
            allows(
                query = "tối",
                hasContext = true,
                awaitingTime = true
            )
        )

        assertTrue(
            allows(
                query = "bỏ lọc",
                hasContext = true
            )
        )

        assertFalse(allows("bỏ lọc"))
    }
}
