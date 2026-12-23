package com.example.cineone.data.repository

import com.example.cineone.domain.model.AiExtractedCriteria
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    fun extractsReviewTitleWithAndWithoutVietnameseAccents() {
        val cases = mapOf(
            "tóm tắt đánh giá phim deadpool" to "deadpool",
            "TOM TAT  DANH GIA   PHIM Deadpool?" to "Deadpool",
            "Tổng hợp các nhận xét của khán giả về phim “Quỷ ăn tạng”" to "Quỷ ăn tạng",
            "Tổng hợp đánh giá của khán giả về Deadpool" to "Deadpool",
            "Phim Deadpool và Wolverine được khán giả khen chê thế nào?" to "Deadpool và Wolverine",
            "Khán giả khen chê gì về phim Deadpool?" to "Deadpool",
            "Đánh giá phim Deadpool thế nào?" to "Deadpool",
            "Tóm tắt review Hành Tinh Cát: Phần Hai" to "Hành Tinh Cát: Phần Hai",
            "Phim Kung Fu Panda 4 có hay không?" to "Kung Fu Panda 4",
            "Tóm tắt đánh giá phim" to "",
            "Tóm tắt đánh giá phim này" to ""
        )
        cases.forEach { (query, title) ->
            assertEquals(query, title, AssistantIntentGuard.reviewTitleCandidates(query)?.last())
        }
    }

    @Test
    fun extractsTitlesFromConversationalReviewRequests() {
        val cases = mapOf(
            "review bo kung fu panda di ban" to "kung fu panda",
            "review giúp tui phim deadpool với" to "deadpool",
            "review con phim deadpool đi" to "deadpool",
            "cho mình xin review kung fu panda nha" to "kung fu panda",
            "phim deadpool có hay không bạn" to "deadpool",
            "Phim Deadpool review thế nào?" to "Deadpool",
            "Phim Deadpool được review thế nào?" to "Deadpool",
            "Deadpool được khen chê thế nào?" to "Deadpool",
            "Phim Deadpool và Wolverine review sao?" to "Deadpool và Wolverine",
            "Phim Deadpool được đánh giá thế nào?" to "Deadpool",
            "Tóm tắt đánh giá phim Deadpool giúp mình nhé" to "Deadpool",
            "Tóm tắt đánh giá phim Deadpool giùm mình" to "Deadpool",
            "Tóm tắt đánh giá phim Deadpool và Wolverine cho mình" to "Deadpool và Wolverine",
            "Tóm tắt đánh giá phim Deadpool ạ" to "Deadpool",
            "Review phim Deadpool xem sao" to "Deadpool",
            "Tóm tắt giúp mình đánh giá phim Deadpool" to "Deadpool",
            "Mình muốn xem đánh giá phim Deadpool" to "Deadpool",
            "Review bộ Kung Fu Panda 4 đi bạn!" to "Kung Fu Panda 4",
            "REVIEW  GIUP TUI  PHIM Deadpool VOI" to "Deadpool",
            "Review con phim “Bố Già” đi bạn nhé!" to "Bố Già",
            "Review Bố Già đi" to "Bố Già",
            "Review phim Đi Giữa Trời Rực Rỡ nha" to "Đi Giữa Trời Rực Rỡ",
            "Review phim Kế Hoạch A" to "Kế Hoạch A",
            "Review phim này đi bạn" to "",
            "Tóm tắt review phim vừa tìm" to "",
            "Review phim mới xem" to "",
            "Tóm tắt đánh giá phim trên" to "",
            "Review thế nào?" to ""
        )
        cases.forEach { (query, title) ->
            assertEquals(query, title, AssistantIntentGuard.reviewTitleCandidates(query)?.last())
        }
    }

    @Test
    fun doesNotTurnMovieSearchOrPreviewsIntoReviewSummaries() {
        listOf(
            "Tìm phim Deadpool",
            "Lịch chiếu Deadpool tối nay",
            "Tìm phim được đánh giá cao",
            "Tìm phim có review tốt tối nay",
            "Phim có suất preview không?",
            "Tóm tắt nội dung phim Deadpool",
            "Mình muốn đánh giá phim Deadpool",
            "Làm sao để đánh giá phim Deadpool?",
            "Cách viết bình luận về phim Deadpool"
        ).forEach {
            assertNull(it, AssistantIntentGuard.reviewTitleCandidates(it))
        }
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

    @Test
    fun doesNotTreatBareTinhAsLocationWordAndCleansReviewCandidates() {
        assertFalse(allows("hanh tinh cat"))
        assertTrue(allows("tim phim hanh tinh cat"))
        assertTrue(allows("khong phan biet ngay", AiExtractedCriteria(anyDate = true)))
        assertTrue(allows("bo nay", AiExtractedCriteria(usePreviousMovie = true), hasContext = true))
        assertEquals(listOf("Bố Già đi bạn", "Bố Già"), AssistantIntentGuard.cleanReviewTitleCandidates("phim Bố Già đi bạn"))
        assertEquals("Bố Già", AssistantIntentGuard.cleanReviewTitleCandidates("phim Bố Già đi bạn").last())
        assertEquals(listOf(""), AssistantIntentGuard.cleanReviewTitleCandidates("phim này"))
    }
}
