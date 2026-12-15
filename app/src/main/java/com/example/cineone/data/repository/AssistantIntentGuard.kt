package com.example.cineone.data.repository

import com.example.cineone.domain.model.AiExtractedCriteria
import java.text.Normalizer
import java.util.Locale

internal object AssistantIntentGuard {

    private fun normalize(value: String): String {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9:\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private val abusivePhrases = Regex(
        """\b(?:con cac|dit me|du ma|dmm|dm|vcl|vai lon)\b"""
    )

    fun isAbusive(query: String): Boolean {
        return abusivePhrases.containsMatchIn(normalize(query))
    }

    fun allowsSearch(
        query: String,
        extracted: AiExtractedCriteria,
        hasContext: Boolean,
        awaitingTimeClarification: Boolean
    ): Boolean {
        val text = normalize(query)

        if (text.isBlank() || isAbusive(query)) {
            return false
        }

        // Các câu trả lời ngắn cho bước làm rõ giờ.
        if (awaitingTimeClarification) {
            val shortTimeReplies = setOf(
                "sang", "buoi sang",
                "chieu", "buoi chieu",
                "toi", "buoi toi",
                "dem", "buoi dem",
                "tat ca", "tat ca khung gio"
            )

            if (text in shortTimeReplies) {
                return true
            }
        }

        // Chấp nhận tên phim, thể loại, hãng rạp hoặc rạp
        // đã được bộ phân tích cục bộ nhận diện.
        val hasCatalogCriterion =
            !extracted.movieTitle.isNullOrBlank() ||
                !extracted.genre.isNullOrBlank() ||
                extracted.brand.isNotBlank() ||
                extracted.cinemaName.isNotBlank()

        if (hasCatalogCriterion) {
            return true
        }

        // Ngày được nhận diện từ chính câu hiện tại,
        // không lấy ngữ cảnh cũ làm lý do chấp nhận mọi câu.
        if (!extracted.date.isNullOrBlank()) {
            return true
        }

        val searchWords = Regex(
            """\b(?:phim|rap|cinema|suat chieu|lich chieu|dat ve|mua ve|the loai)\b"""
        )

        if (searchWords.containsMatchIn(text)) {
            return true
        }

        // Không coi riêng chữ "tôi" thành nhu cầu xem buổi tối.
        val timeWords = Regex(
            """\b(?:buoi sang|buoi trua|buoi chieu|buoi toi|toi nay|toi mai|sang nay|sang mai|chieu nay|chieu mai|dem nay|dem mai|khuya|khung gio)\b"""
        )

        val clockTime = Regex(
            """\b(?:[01]?\d|2[0-3])\s*(?:h(?:[0-5]\d)?|gio|:[0-5]\d)\b"""
        )

        if (timeWords.containsMatchIn(text)
            || clockTime.containsMatchIn(text)
        ) {
            return true
        }

        val locationWords = Regex(
            """\b(?:gan toi|gan day|gan nha|quanh day|vi tri hien tai|khu vuc|tinh|thanh pho)\b"""
        )

        if (locationWords.containsMatchIn(text)
            || extracted.city.isNotBlank()
        ) {
            return true
        }

        // Cho phép thao tác bỏ bộ lọc khi đã có ngữ cảnh.
        if (hasContext) {
            val contextCommands = Regex(
                """^(?:tat ca|bo loc|bo loc gio|bo loc khu vuc|tat ca khung gio|moi khung gio|tat ca khu vuc|moi khu vuc)$"""
            )

            if (contextCommands.matches(text)) {
                return true
            }
        }

        return false
    }
}
