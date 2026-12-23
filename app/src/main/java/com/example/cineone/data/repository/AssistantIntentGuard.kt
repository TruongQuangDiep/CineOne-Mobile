package com.example.cineone.data.repository

import com.example.cineone.core.util.LocationUtils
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

    // Loại trừ câu hỏi muốn tự viết/gửi đánh giá hoặc hỏi cách đánh giá phim trên ứng dụng,
    // cũng như câu tìm kiếm phim theo tiêu chí đánh giá cao/tốt.
    private val writeOrHowToReviewQuery = Regex(
        """\b(?:(?:cach|lam sao|lam the nao|huong dan)(?: de)?|muon)(?: viet| gui| dang| cham diem)? (?:reviews?|danh gia|nhan xet|binh luan)\b"""
    )
    private val searchHighRatedMoviesQuery = Regex(
        """\b(?:tim|kiem|goi y|co) (?:(?:bo|con|cac) )?phim(?: nao)?\b.*\b(?:reviews?|danh gia|nhan xet) (?:cao|tot|on|hay|tich cuc)\b"""
    )

    private val reviewRequest = Regex(
        """\b(?:(?:tom tat|tong hop) (?:(?:giup|gium|dum|cho) (?:minh|toi|tui) )?(?:cac )?(?:reviews?|danh gia|nhan xet|binh luan)|""" +
            """(?:danh gia|nhan xet|binh luan)(?= (?:cua khan gia )?(?:(?:ve|cua) )?(?:(?:bo|con) )?phim\b)|""" +
            """(?:(?:co |dang )?duoc )?(?:(?:khan gia|moi nguoi) )?(?:danh gia|nhan xet|binh luan) (?:(?:nhu )?the nao|ra sao|sao)\b|""" +
            """reviews?|co hay khong|""" +
            """(?:(?:co |dang )?duoc )?(?:(?:khan gia|moi nguoi) )?khen che)\b"""
    )

    // Phần mở đầu trước từ khóa review mà KHÔNG chứa tên phim (VD: "cho mình xin", "mình muốn xem", "tóm tắt giúp mình").
    private val beforeIntroOnly = Regex(
        """^(?:(?:cho|giup|dum|gium) (?:minh|toi|tui)(?: xin| xem| biet)?|""" +
            """(?:minh|toi|tui) muon (?:xem|biet|doc|nghe)|""" +
            """(?:xem|xin|coi|doc|tom tat|tong hop)(?: (?:giup|gium|dum|cho) (?:minh|toi|tui))?|""" +
            """khan gia|moi nguoi)$"""
    )

    // Phần đuôi nghi vấn/từ đệm sau từ khóa review khi tên phim đã đứng ở phía trước (VD: "Phim Deadpool review thế nào?").
    private val afterTail = Regex(
        """^(?:(?:(?:nhu )?the nao|ra sao|sao)(?: roi)?|""" +
            """(?:on|tot|hay|dang xem) (?:khong|ko)|""" +
            """(?:giup|gium|dum|cho) (?:minh|toi|tui)|""" +
            """di(?: ban)?|chua|gi|khong|ko|vay(?: ban)?|ha(?: ban)?|nhi|ban|nhe|nha|voi|a)(?: (?:roi|vay|nhi|ban|nhe|nha|voi|a))*$"""
    )

    // Từ nối đứng sát trước từ khóa review khi tên phim đứng đầu câu (VD: "Phim Deadpool được khán giả").
    private val trailingPassiveBeforeReview = Regex(
        """ (?:(?:co |dang )?duoc(?: (?:khan gia|moi nguoi))?|khan gia|moi nguoi)$"""
    )

    private val titlePrefix = Regex(
        """^(?:gi )?(?:cua khan gia )?(?:(?:giup|gium|dum|cho) (?:toi|minh|tui) )?""" +
            """(?:(?:(?:ve|cua) )?(?:(?:bo|con) )?phim\b\s*)?"""
    )
    // "Bố" có dấu luôn thuộc tên phim. "bo" không dấu có thể là "bố" hoặc "bộ".
    private val optionalPrefix = Regex("""^(?:bo|bộ|ve|về|cua|của) """, RegexOption.IGNORE_CASE)
    private val titleSuffix = Regex(
        """ (?:(?:nhu )?the nao(?: roi)?|ra sao|xem sao|(?:giup|gium|dum|cho) (?:minh|toi|tui)|di(?: ban)?|vay(?: ban)?|ha(?: ban)?|nhe|nha|nhi|voi)$"""
    )
    // Chỉ cắt " ạ" khi có dấu nặng thật trong chuỗi NFC để không cắt nhầm tên phim kết thúc bằng chữ "A".
    private val politeAccentedSuffix = Regex(""" ạ$""", RegexOption.IGNORE_CASE)
    private val previousMovieTokens = setOf("nay", "do", "vua roi", "tren", "moi xem", "vua tim")

    private fun stripOneSuffix(current: String): String? {
        politeAccentedSuffix.find(current)?.let {
            return current.dropLast(it.value.length).trimEnd(' ', ',')
        }
        titleSuffix.find(LocationUtils.normalizeSearchText(current))?.let {
            return current.dropLast(it.value.length).trimEnd(' ', ',')
        }
        return null
    }

    private fun extractTitleVariants(rawCandidate: String): List<String> {
        val cleaned = rawCandidate.trim { it.isWhitespace() || it in "?,.:-!" }
        if (cleaned.isBlank()) return listOf("")
        val cleanedNorm = LocationUtils.normalizeSearchText(cleaned)
        if (!Regex("""\bphim\b""").containsMatchIn(cleanedNorm) && afterTail.matches(cleanedNorm)) {
            return listOf("")
        }
        val prefix = titlePrefix.find(cleanedNorm)
        val title = cleaned.drop(prefix?.value?.length ?: 0).trimStart(' ', ':')
        if (title.isBlank()) return listOf("")
        // Thử cả hai biên độc lập, ví dụ "bộ Đường Về Nhà đi bạn".
        // Giới hạn số lần rút gọn cho các đuôi ghép như "giúp mình nhé", "đi bạn nhé ạ".
        val variants = generateSequence(title, ::stripOneSuffix)
            .take(4)
            .flatMap { sequenceOf(it, it.replaceFirst(optionalPrefix, "")) }
            .map { it.trim(' ', '"', '\'', '“', '”') }
            .filter { it.isNotBlank() }
            .distinct()
            .sortedByDescending { it.length }
            .toList()
        if (variants.isEmpty()) return listOf("")
        return if (LocationUtils.normalizeSearchText(variants.last()) in previousMovieTokens) {
            listOf("")
        } else {
            variants
        }
    }

    // null: không hỏi review. Tên trống: lấy phim từ ngữ cảnh hoặc hỏi lại.
    // Giữ cả tên dài để đối chiếu danh mục trước khi coi "bo", "nha"... là từ đệm.
    fun reviewTitleCandidates(query: String): List<String>? {
        val text = Normalizer.normalize(query, Normalizer.Form.NFC).trim().replace(Regex("\\s+"), " ")
        val normalized = LocationUtils.normalizeSearchText(text)
        if (writeOrHowToReviewQuery.containsMatchIn(normalized) ||
            searchHighRatedMoviesQuery.containsMatchIn(normalized)
        ) {
            return null
        }
        val request = reviewRequest.find(normalized) ?: return null

        val beforeRaw = text.take(request.range.first).trim { it.isWhitespace() || it in "?,.:-!" }
        val afterRaw = text.drop(request.range.last + 1).trim { it.isWhitespace() || it in "?,.:-!" }
        val beforeNorm = LocationUtils.normalizeSearchText(beforeRaw)
        val afterNorm = LocationUtils.normalizeSearchText(afterRaw)

        val titleComesFirst = request.value == "co hay khong" ||
            (beforeNorm.isNotBlank() &&
                !beforeIntroOnly.matches(beforeNorm) &&
                (afterNorm.isBlank() || afterTail.matches(afterNorm)))

        val rawCandidate = if (titleComesFirst) {
            val passive = trailingPassiveBeforeReview.find(beforeNorm)
            if (passive != null) {
                beforeRaw.dropLast(passive.value.length).trimEnd(' ', ',')
            } else {
                beforeRaw
            }
        } else {
            afterRaw
        }
        return extractTitleVariants(rawCandidate)
    }

    fun cleanReviewTitleCandidates(rawTitle: String): List<String> {
        val text = Normalizer.normalize(rawTitle, Normalizer.Form.NFC)
            .trim()
            .replace(Regex("\\s+"), " ")
        return extractTitleVariants(text)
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

        // Ngày hoặc cờ nối tiếp/mọi ngày được nhận diện từ chính câu hiện tại.
        if (!extracted.date.isNullOrBlank() || extracted.anyDate || (hasContext && extracted.usePreviousMovie)) {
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
            """\b(?:gan toi|gan day|gan nha|quanh day|vi tri hien tai|khu vuc|tinh thanh|thanh pho)\b"""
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
