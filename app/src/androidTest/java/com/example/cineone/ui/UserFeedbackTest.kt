package com.example.cineone.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.cineone.data.dto.ticket.TicketDto
import com.example.cineone.data.mapper.toDomain
import com.example.cineone.domain.model.AiExtractedCriteria
import com.example.cineone.domain.model.AiIntentType
import com.example.cineone.domain.model.AiMessage
import com.example.cineone.domain.model.AiReviewSummary
import com.example.cineone.domain.model.AiSender
import com.example.cineone.ui.assistant.AssistantChatBubble
import com.example.cineone.ui.theme.CineOneTheme
import com.example.cineone.ui.ticket.TicketItemCard
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class UserFeedbackTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun showtimesAreVisibleBeforeOpeningHistoryAndUpcomingTickets() {
        val history = TicketDto(
            movieTitle = "Deadpool và Wolverine", cinemaName = "Beta Quang Trung", roomName = "Cinema 1",
            showDate = "11/12/2026", showDateTime = "09:05 - 11/12/2026", seatCodes = "C3", ticketCode = "TK01"
        )
        val upcoming = history.copy(showDate = "26/12/2026", showTime = "19:30", showDateTime = null)
        var opened = false
        compose.setContent {
            CineOneTheme {
                Column {
                    TicketItemCard(history.toDomain(), isUpcoming = false) { opened = true }
                    TicketItemCard(upcoming.toDomain(), isUpcoming = true) {}
                }
            }
        }
        compose.onNodeWithText("Giờ chiếu 09:05 • 11/12/2026").assertIsDisplayed().performClick()
        compose.onNodeWithText("Giờ chiếu 19:30 • 26/12/2026").assertIsDisplayed()
        compose.runOnIdle { assertTrue(opened) }
    }

    @Test
    fun reviewShowsSummaryWithoutSearchFilters() {
        val summary = AiReviewSummary(42L, "Deadpool và Wolverine", 2, 4.5, "Hành động hấp dẫn.", emptyList())
        val message = AiMessage(
            id = "review", sender = AiSender.ASSISTANT, content = summary.movieTitle, timestamp = "12:00",
            intentType = AiIntentType.REVIEW_SUMMARY, reviewSummary = summary,
            extractedCriteria = AiExtractedCriteria(movieTitle = summary.movieTitle)
        )
        compose.setContent {
            CineOneTheme {
                AssistantChatBubble(
                    message, onOptionClick = {}, onMovieDetailClick = {}, onBookMovieWithCriteria = {},
                    onSelectShowtimeDirect = { _, _, _ -> }, onOpenSearchWithCriteria = {},
                    onOpenCinemaDetailWithCriteria = { _, _ -> }
                )
            }
        }
        compose.onNodeWithText(summary.summary).assertIsDisplayed()
        compose.onNodeWithText("Bộ lọc đã trích xuất", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Mở bộ lọc trên màn Tìm kiếm").assertDoesNotExist()
    }
}
