package com.example.cineone.data.repository

import com.example.cineone.core.common.Resource
import com.example.cineone.core.util.DateTimeUtils
import com.example.cineone.core.util.ExactTimeRangeFilter
import com.example.cineone.core.util.LocationFilterMode
import com.example.cineone.core.util.TimeSlotFilter
import com.example.cineone.data.dto.ApiResponseDto
import com.example.cineone.data.dto.ai.AiSearchCriteriaResponseDto
import com.example.cineone.data.dto.ai.AiTimeRangeDto
import com.example.cineone.data.dto.ai.FaqAnswerResponseDto
import com.example.cineone.data.dto.ai.ReviewSummaryResponseDto
import com.example.cineone.data.mapper.AiMessageMapper
import com.example.cineone.data.remote.ai.AiApi
import com.example.cineone.domain.model.AiExtractedCriteria
import com.example.cineone.domain.model.AiIntentType
import com.example.cineone.domain.model.AiMessage
import com.example.cineone.domain.model.AiRemoteIntent
import com.example.cineone.domain.model.Cinema
import com.example.cineone.domain.model.Fnb
import com.example.cineone.domain.model.Movie
import com.example.cineone.domain.model.Showtime
import com.example.cineone.domain.repository.CinemaRepository
import com.example.cineone.domain.repository.MovieRepository
import com.example.cineone.domain.repository.ShowtimeRepository
import com.example.cineone.domain.usecase.GetCinemasUseCase
import com.example.cineone.domain.usecase.GetShowtimesUseCase
import com.example.cineone.navigation.Screen
import com.example.cineone.ui.showtime.ShowtimeViewModel
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.LocalDateTime

class AiRepositorySearchCriteriaTest {

    private val sampleMovie = Movie(
        movieId = 1L,
        title = "Quỷ Cẩu",
        poster = "",
        trailer = "",
        duration = 110,
        releaseDate = "2026-10-01",
        genres = "Kinh dị",
        rating = 8.4,
        description = "Phim kinh dị",
        status = "NOW_SHOWING"
    )

    private val sampleCinema = Cinema(
        cinemaId = 10L,
        name = "CGV VivoCity",
        address = "Quận 7, TP.HCM",
        city = "Hồ Chí Minh",
        brandName = "CGV"
    )

    private class FakeAiApi(
        private val handler: (String) -> ApiResponseDto<AiSearchCriteriaResponseDto>
    ) : AiApi(HttpClient()) {
        val summaryRequests = mutableListOf<Long>()
        val searchRequests = mutableListOf<String>()
        val faqRequests = mutableListOf<String>()

        override suspend fun extractSearchCriteria(query: String): ApiResponseDto<AiSearchCriteriaResponseDto> {
            searchRequests += query
            return handler(query)
        }

        override suspend fun getMovieReviewSummary(movieId: Long): ApiResponseDto<ReviewSummaryResponseDto> {
            summaryRequests += movieId
            return ApiResponseDto(data = ReviewSummaryResponseDto(
                movieId = movieId, reviewCount = 2, averageRating = 4.5, summary = "Khán giả thích phần hành động."
            ))
        }

        override suspend fun askFaq(question: String): ApiResponseDto<FaqAnswerResponseDto> {
            faqRequests += question
            return ApiResponseDto(
                status = 200,
                data = FaqAnswerResponseDto(
                    answer = "Vé đã mua không hỗ trợ đổi sang suất khác trừ khi rạp hủy suất."
                )
            )
        }
    }

    private class FakeMovieRepository(
        private val movies: List<Movie>,
        private val catalog: List<Movie> = movies
    ) : MovieRepository {
        val keywords = mutableListOf<String>()

        override fun getMovies(
            q: String?,
            status: String?,
            genreId: Long?,
            page: Int,
            size: Int
        ): Flow<Resource<List<Movie>>> {
            if (q != null) keywords += q
            val result = when {
                page != 0 -> emptyList()
                q == null -> movies
                else -> catalog.filter { it.title.contains(q, ignoreCase = true) }
            }
            return flowOf(Resource.Success(result))
        }

        override fun getMovieDetail(movieId: Long): Flow<Resource<Movie>> =
            flowOf(Resource.Success(movies.first { it.movieId == movieId }))
    }

    private class FakeCinemaRepository(private val cinemas: List<Cinema>) : CinemaRepository {
        override fun getCinemas(
            q: String?,
            city: String?,
            status: String?,
            page: Int
        ): Flow<Resource<List<Cinema>>> = flowOf(Resource.Success(if (page == 0) cinemas else emptyList()))

        override fun getCinemaDetail(cinemaId: Long): Flow<Resource<Cinema>> =
            flowOf(Resource.Success(cinemas.first { it.cinemaId == cinemaId }))

        override fun getCinemaFnbs(cinemaId: Long): Flow<Resource<List<Fnb>>> =
            flowOf(Resource.Success(emptyList()))
    }

    private class FakeShowtimeRepository(private val showtimes: List<Showtime>) : ShowtimeRepository {
        val requestedDates = mutableListOf<String?>()

        override fun getShowtimes(
            movieId: Long?,
            cinemaId: Long?,
            date: String?,
            page: Int
        ): Flow<Resource<List<Showtime>>> {
            if (page == 0) {
                requestedDates.add(date)
            }
            val matched = if (page == 0) {
                showtimes.filter { st ->
                    val matchesMovie = movieId == null || st.movieId == movieId
                    val matchesCinema = cinemaId == null || st.cinemaId == cinemaId
                    val matchesDate = date.isNullOrBlank() || st.startTime.startsWith(date)
                    matchesMovie && matchesCinema && matchesDate
                }
            } else {
                emptyList()
            }
            return flowOf(Resource.Success(matched))
        }
    }

    private fun buildShowtime(id: Long, startIso: String, endIso: String): Showtime = Showtime(
        showtimeId = id,
        movieId = sampleMovie.movieId,
        cinemaId = sampleCinema.cinemaId,
        roomId = id,
        roomName = "Phòng $id",
        startTime = startIso,
        endTime = endIso,
        price = 95000.0,
        movieTitle = sampleMovie.title,
        cinemaName = sampleCinema.name
    )

    private fun parseQueryParams(route: String): Map<String, String> {
        val query = route.substringAfter("?", "")
        if (query.isBlank()) return emptyMap()
        return query.split("&")
            .filter { it.contains("=") }
            .associate { part ->
                val key = part.substringBefore("=")
                val value = URLDecoder.decode(part.substringAfter("="), StandardCharsets.UTF_8.name())
                key to value
            }
    }

    @Test
    fun conversationalReviewsRequestTheRightMovieWithoutSearchingShowtimes() = runBlocking {
        val panda = sampleMovie.copy(movieId = 2L, title = "Kung Fu Panda 4")
        val deadpool = sampleMovie.copy(movieId = 3L, title = "Deadpool và Wolverine")
        val movies = FakeMovieRepository(listOf(sampleMovie), listOf(panda, deadpool))
        val api = FakeAiApi { error("Không tìm suất chiếu khi hỏi review") }
        val showtimes = FakeShowtimeRepository(emptyList())
        val repo = AiRepositoryImpl(api, movies, FakeCinemaRepository(emptyList()), showtimes)
        val cases = mapOf(
            "review bo kung fu panda di ban" to panda,
            "review giúp tui phim deadpool với" to deadpool,
            "review con phim deadpool đi" to deadpool,
            "cho mình xin review kung fu panda nha" to panda,
            "phim deadpool có hay không bạn" to deadpool
        )

        for ((query, expected) in cases) {
            val result = repo.askAssistant(query).toList().last()
            val message = (result as Resource.Success).data
            assertEquals(query, AiIntentType.REVIEW_SUMMARY, message.intentType)
            assertEquals(query, expected.title, message.reviewSummary?.movieTitle)
        }
        assertEquals(listOf("kung fu panda", "deadpool", "deadpool", "kung fu panda", "deadpool"), movies.keywords)
        assertEquals(cases.values.map { it.movieId }, api.summaryRequests)
        assertTrue(api.searchRequests.isEmpty())
        assertTrue(showtimes.requestedDates.isEmpty())
    }

    @Test
    fun conversationalReviewAsksWhichPandaAndKeepsExplicitPartNumber() = runBlocking {
        val third = sampleMovie.copy(movieId = 3L, title = "Kung Fu Panda 3")
        val fourth = sampleMovie.copy(movieId = 4L, title = "Kung Fu Panda 4")
        val movies = FakeMovieRepository(listOf(sampleMovie, fourth), listOf(third, fourth))
        val api = FakeAiApi { error("Không tìm suất chiếu khi hỏi review") }
        val repo = AiRepositoryImpl(api, movies, FakeCinemaRepository(emptyList()), FakeShowtimeRepository(emptyList()))

        val result = repo.askAssistant("review bo kung fu panda di ban").toList().last()
        val message = (result as Resource.Success).data
        assertEquals(AiIntentType.CLARIFICATION, message.intentType)
        assertEquals(setOf("Review: Kung Fu Panda 3", "Review: Kung Fu Panda 4"),
            message.clarificationOptions.map { it.label }.toSet())
        assertTrue(api.summaryRequests.isEmpty())

        repo.askAssistant("Review bộ Kung Fu Panda 4 đi bạn").toList()
        assertEquals(listOf(fourth.movieId), api.summaryRequests)
    }

    @Test
    fun reviewPreservesWordsThatBelongToCatalogTitles() = runBlocking {
        val titles = listOf("Bố Già", "Già", "Bộ Tứ Báo Thủ", "Tứ Báo Thủ", "Về Nhà Đi Con", "Đường Về Nhà", "Đường Về")
        val catalog = titles.mapIndexed { i, title -> sampleMovie.copy(movieId = i.toLong() + 1, title = title) }
        val api = FakeAiApi { error("Không tìm suất chiếu khi hỏi review") }
        val repo = AiRepositoryImpl(api, FakeMovieRepository(catalog),
            FakeCinemaRepository(emptyList()), FakeShowtimeRepository(emptyList()))

        repo.askAssistant("review bo gia di ban").toList()
        repo.askAssistant("review bộ tứ báo thủ đi").toList()
        repo.askAssistant("review Về Nhà Đi Con với").toList()
        repo.askAssistant("review duong ve nha").toList()
        repo.askAssistant("review bộ Đường Về Nhà đi bạn").toList()
        assertEquals(listOf(1L, 3L, 5L, 6L, 6L), api.summaryRequests)
    }

    @Test
    fun unknownPartDoesNotFallBackToPreviousMovieOrAnotherPart() = runBlocking {
        val panda = sampleMovie.copy(movieId = 4L, title = "Kung Fu Panda 4")
        val api = FakeAiApi { error("Không tìm suất chiếu khi hỏi review") }
        val repo = AiRepositoryImpl(api, FakeMovieRepository(listOf(panda)),
            FakeCinemaRepository(emptyList()), FakeShowtimeRepository(emptyList()))
        val previous = AiExtractedCriteria(movieTitle = panda.title)

        val result = repo.askAssistant("review bo kung fu panda 5 di ban", previous).toList().last()
        val message = (result as Resource.Success).data
        assertEquals(AiIntentType.CLARIFICATION, message.intentType)
        assertTrue(message.content.contains("“kung fu panda 5”"))
        assertTrue(api.summaryRequests.isEmpty())
    }

    @Test
    fun reviewSummaryResolvesPartialTitleOutsideFirstPageWithoutSearchingShowtimes() = runBlocking {
        val deadpool = sampleMovie.copy(movieId = 42L, title = "Deadpool và Wolverine")
        val movies = FakeMovieRepository(listOf(sampleMovie), listOf(sampleMovie, deadpool))
        val api = FakeAiApi { ApiResponseDto(data = AiSearchCriteriaResponseDto()) }
        val repo = AiRepositoryImpl(api, movies, FakeCinemaRepository(emptyList()), FakeShowtimeRepository(emptyList()))

        val result = repo.askAssistant("tóm tắt đánh giá phim deadpool").toList().last()

        assertEquals(listOf("deadpool"), movies.keywords)
        assertTrue(api.searchRequests.isEmpty())
        assertEquals(listOf(42L), api.summaryRequests)
        val message = (result as Resource.Success).data
        assertEquals(AiIntentType.REVIEW_SUMMARY, message.intentType)
        assertEquals(deadpool.title, message.reviewSummary?.movieTitle)
    }

    @Test
    fun reviewUsesUniquePartialTitleInCacheEvenWhileWaitingForTime() = runBlocking {
        val deadpool = sampleMovie.copy(movieId = 42L, title = "Deadpool và Wolverine")
        val movies = FakeMovieRepository(listOf(sampleMovie, deadpool), catalog = emptyList())
        val api = FakeAiApi { error("Không gọi API tìm kiếm khi hỏi review") }
        val repo = AiRepositoryImpl(api, movies, FakeCinemaRepository(emptyList()), FakeShowtimeRepository(emptyList()))
        val previous = AiExtractedCriteria(movieTitle = sampleMovie.title, requiresClarification = true)

        val result = repo.askAssistant("Tóm tắt đánh giá phim Deadpool giúp tôi", previous).toList().last()
        assertEquals(AiIntentType.REVIEW_SUMMARY, (result as Resource.Success).data.intentType)
        assertEquals(listOf(42L), api.summaryRequests)
        assertTrue(api.searchRequests.isEmpty())
    }

    @Test
    fun ambiguousReviewAsksForMatchingFilmsOnlyAndAcceptsSelection() = runBlocking {
        val first = sampleMovie.copy(movieId = 42L, title = "Deadpool và Wolverine")
        val second = sampleMovie.copy(movieId = 43L, title = "Deadpool 2")
        val movies = FakeMovieRepository(listOf(sampleMovie, first), listOf(first, second))
        val api = FakeAiApi { error("Không gọi API tìm kiếm khi hỏi review") }
        val repo = AiRepositoryImpl(api, movies, FakeCinemaRepository(emptyList()), FakeShowtimeRepository(emptyList()))

        val result = repo.askAssistant("Tóm tắt đánh giá phim Deadpool").toList().last()
        val message = (result as Resource.Success).data
        assertEquals(AiIntentType.CLARIFICATION, message.intentType)
        assertEquals(setOf("Review: ${first.title}", "Review: ${second.title}"),
            message.clarificationOptions.map { it.label }.toSet())
        assertTrue(api.summaryRequests.isEmpty())

        val choice = message.clarificationOptions.single { it.label.endsWith(second.title) }
        repo.askAssistant(choice.queryToSend).toList()
        assertEquals(listOf(second.movieId), api.summaryRequests)
    }

    @Test
    fun previousMovieOnlyAppliesWhenReviewDoesNotNameANewTitle() = runBlocking {
        val api = FakeAiApi { error("Không gọi API tìm kiếm khi hỏi review") }
        val repo = AiRepositoryImpl(api, FakeMovieRepository(listOf(sampleMovie)),
            FakeCinemaRepository(emptyList()), FakeShowtimeRepository(emptyList()))
        val previous = AiExtractedCriteria(movieTitle = sampleMovie.title)

        val unknown = repo.askAssistant("Tóm tắt đánh giá phim Deadpool", previous).toList().last()
        val missing = repo.askAssistant("Tóm tắt đánh giá phim").toList().last()
        assertEquals(AiIntentType.CLARIFICATION, (unknown as Resource.Success).data.intentType)
        assertEquals(AiIntentType.CLARIFICATION, (missing as Resource.Success).data.intentType)
        assertTrue(api.summaryRequests.isEmpty())

        repo.askAssistant("Tóm tắt đánh giá phim này", previous).toList()
        assertEquals(listOf(sampleMovie.movieId), api.summaryRequests)
    }

    @Test
    fun simpleDeadpoolSearchStillExtractsFilters() = runBlocking {
        val deadpool = sampleMovie.copy(movieId = 42L, title = "Deadpool và Wolverine")
        val api = FakeAiApi { ApiResponseDto(data = AiSearchCriteriaResponseDto(movieTitle = deadpool.title)) }
        val repo = AiRepositoryImpl(api, FakeMovieRepository(listOf(deadpool)),
            FakeCinemaRepository(emptyList()), FakeShowtimeRepository(emptyList()))
        val result = repo.askAssistant("Tìm phim Deadpool").toList().last()
        assertEquals(AiIntentType.SEARCH_SHOWTIME_OR_MOVIE, (result as Resource.Success).data.intentType)
        assertEquals(listOf("Tìm phim Deadpool"), api.searchRequests)
        assertTrue(api.summaryRequests.isEmpty())
    }

    @Test
    fun preservesBackendClarificationQuestionWhenLocalDoesNotDetectTime() = runBlocking {
        val backendQuestion = "Bạn muốn xem suất 8 giờ sáng hay 8 giờ tối?"
        val repo = AiRepositoryImpl(
            aiApi = FakeAiApi {
                ApiResponseDto(
                    status = 200,
                    data = AiSearchCriteriaResponseDto(
                        genre = "kinh dị",
                        date = "2026-10-29",
                        requiresClarification = true,
                        clarificationQuestion = backendQuestion
                    )
                )
            },
            movieRepository = FakeMovieRepository(listOf(sampleMovie)),
            cinemaRepository = FakeCinemaRepository(listOf(sampleCinema)),
            showtimeRepository = FakeShowtimeRepository(emptyList())
        )

        // "tám giờ" viết bằng chữ nên localExtracted không nhận diện được giờ
        val emissions = repo.askAssistant("Tìm phim kinh dị lúc tám giờ").toList()
        val success = emissions.filterIsInstance<Resource.Success<*>>().last().data as AiMessage

        assertEquals(AiIntentType.CLARIFICATION, success.intentType)
        assertEquals(backendQuestion, success.content)
        assertEquals(true, success.extractedCriteria?.requiresClarification)
        assertEquals(backendQuestion, success.extractedCriteria?.clarificationQuestion)
    }

    @Test
    fun filtersShowtimesByExactApiTimeRangeFromAndTo() = runBlocking {
        val showtime1800 = buildShowtime(101L, "2026-10-29T18:00:00", "2026-10-29T19:50:00")
        val showtime2000 = buildShowtime(102L, "2026-10-29T20:00:00", "2026-10-29T21:50:00")

        val repo = AiRepositoryImpl(
            aiApi = FakeAiApi {
                ApiResponseDto(
                    status = 200,
                    data = AiSearchCriteriaResponseDto(
                        genre = "kinh dị",
                        date = "2026-10-29",
                        timeRange = AiTimeRangeDto(from = "19:30", to = "20:30"),
                        requiresClarification = false
                    )
                )
            },
            movieRepository = FakeMovieRepository(listOf(sampleMovie)),
            cinemaRepository = FakeCinemaRepository(listOf(sampleCinema)),
            showtimeRepository = FakeShowtimeRepository(listOf(showtime1800, showtime2000)),
            nowProvider = { LocalDateTime.of(2026, 10, 29, 0, 0) }
        )

        val emissions = repo.askAssistant("Tìm phim kinh dị khoảng 20 giờ").toList()
        val success = emissions.filterIsInstance<Resource.Success<*>>().last().data as AiMessage

        assertEquals(AiIntentType.SEARCH_SHOWTIME_OR_MOVIE, success.intentType)
        assertEquals("19:30", success.extractedCriteria?.timeFrom)
        assertEquals("20:30", success.extractedCriteria?.timeTo)

        val matchedShowtimeIds = success.suggestedMovies
            .flatMap { it.matchedCinemas }
            .flatMap { it.showtimes }
            .map { it.showtimeId }

        assertTrue("Suất 20:00 phải được giữ lại", matchedShowtimeIds.contains(102L))
        assertFalse("Suất 18:00 ngoài khoảng 19:30–20:30 phải bị loại", matchedShowtimeIds.contains(101L))
    }

    @Test
    fun fallsBackToLocalExtractedWhenApiFails() = runBlocking {
        val today = LocalDate.now().toString()
        val showtime2000 = buildShowtime(102L, "${today}T20:00:00", "${today}T21:50:00")

        val repo = AiRepositoryImpl(
            aiApi = FakeAiApi { throw RuntimeException("Network error") },
            movieRepository = FakeMovieRepository(listOf(sampleMovie)),
            cinemaRepository = FakeCinemaRepository(listOf(sampleCinema)),
            showtimeRepository = FakeShowtimeRepository(listOf(showtime2000)),
            nowProvider = { LocalDate.now().atTime(10, 0) }
        )

        val emissions = repo.askAssistant("Tìm phim kinh dị buổi tối").toList()
        val success = emissions.filterIsInstance<Resource.Success<*>>().last().data as AiMessage

        assertEquals(AiIntentType.SEARCH_SHOWTIME_OR_MOVIE, success.intentType)
        assertEquals("Kinh dị", success.extractedCriteria?.genre)
        assertTrue(success.suggestedMovies.isNotEmpty())
        val matchedIds = success.suggestedMovies.flatMap { it.matchedCinemas }.flatMap { it.showtimes }.map { it.showtimeId }
        assertTrue(matchedIds.contains(102L))
    }

    @Test
    fun mapperPreservesExactFromAndToTimeRange() {
        val criteria = AiMessageMapper.mapSearchCriteria(
            AiSearchCriteriaResponseDto(
                movieTitle = "Quỷ Cẩu",
                date = "2026-10-29",
                timeRange = AiTimeRangeDto(
                    from = "19:30",
                    to = "20:30",
                    startDayOffset = 0,
                    endDayOffset = 0,
                    startInclusive = true,
                    endInclusive = true
                )
            )
        )

        assertEquals("19:30", criteria.timeFrom)
        assertEquals("20:30", criteria.timeTo)
        assertEquals(0, criteria.startDayOffset)
        assertEquals(0, criteria.endDayOffset)
        assertEquals(true, criteria.startInclusive)
        assertEquals(true, criteria.endInclusive)
        assertEquals("19:30 - 20:30", criteria.timeRangeLabel)
        assertTrue(criteria.matchesShowtimeTime("2026-10-29T20:00:00"))
        assertFalse(criteria.matchesShowtimeTime("2026-10-29T18:00:00"))
    }

    @Test
    fun filtersOvernightRangeAcrossDatesAndNegativeStartOffset() = runBlocking {
        val showtime29Early = buildShowtime(201L, "2026-10-29T00:15:00", "2026-10-29T02:05:00")
        val showtime29Late = buildShowtime(202L, "2026-10-29T23:45:00", "2026-10-30T01:35:00")
        val showtime30Early = buildShowtime(203L, "2026-10-30T00:15:00", "2026-10-30T02:05:00")

        // Trường hợp 1: ngày 29/10, start_day_offset = 0, end_day_offset = 1 (23:30 ngày 29 -> 00:30 ngày 30)
        val fakeShowtimeRepoPositive = FakeShowtimeRepository(listOf(showtime29Early, showtime29Late, showtime30Early))
        val repoPositive = AiRepositoryImpl(
            aiApi = FakeAiApi {
                ApiResponseDto(
                    status = 200,
                    data = AiSearchCriteriaResponseDto(
                        genre = "kinh dị",
                        date = "2026-10-29",
                        timeRange = AiTimeRangeDto(
                            from = "23:30",
                            to = "00:30",
                            startDayOffset = 0,
                            endDayOffset = 1,
                            startInclusive = true,
                            endInclusive = true
                        )
                    )
                )
            },
            movieRepository = FakeMovieRepository(listOf(sampleMovie)),
            cinemaRepository = FakeCinemaRepository(listOf(sampleCinema)),
            showtimeRepository = fakeShowtimeRepoPositive,
            nowProvider = { LocalDateTime.of(2026, 10, 29, 0, 0) }
        )

        val positiveMsg = repoPositive.askAssistant("Tìm phim kinh dị từ 23:30 ngày 29/10 đến 00:30 ngày 30/10")
            .toList()
            .filterIsInstance<Resource.Success<*>>()
            .last().data as AiMessage

        val positiveIds = positiveMsg.suggestedMovies.flatMap { it.matchedCinemas }.flatMap { it.showtimes }.map { it.showtimeId }
        assertTrue("Phải tải cả ngày 29 và 30", fakeShowtimeRepoPositive.requestedDates.containsAll(listOf("2026-10-29", "2026-10-30")))
        assertTrue("Phải giữ suất 23:45 ngày 29", positiveIds.contains(202L))
        assertTrue("Phải giữ suất 00:15 ngày 30", positiveIds.contains(203L))
        assertFalse("Phải loại suất 00:15 ngày 29", positiveIds.contains(201L))

        // Trường hợp 2: offset âm (ngày 30/10, start_day_offset = -1, end_day_offset = 0)
        val fakeShowtimeRepoNegative = FakeShowtimeRepository(listOf(showtime29Early, showtime29Late, showtime30Early))
        val repoNegative = AiRepositoryImpl(
            aiApi = FakeAiApi {
                ApiResponseDto(
                    status = 200,
                    data = AiSearchCriteriaResponseDto(
                        genre = "kinh dị",
                        date = "2026-10-30",
                        timeRange = AiTimeRangeDto(
                            from = "23:30",
                            to = "00:30",
                            startDayOffset = -1,
                            endDayOffset = 0,
                            startInclusive = true,
                            endInclusive = true
                        )
                    )
                )
            },
            movieRepository = FakeMovieRepository(listOf(sampleMovie)),
            cinemaRepository = FakeCinemaRepository(listOf(sampleCinema)),
            showtimeRepository = fakeShowtimeRepoNegative,
            nowProvider = { LocalDateTime.of(2026, 10, 29, 0, 0) }
        )

        val negativeMsg = repoNegative.askAssistant("Tìm phim kinh dị khoảng 00:00 ngày 30/10")
            .toList()
            .filterIsInstance<Resource.Success<*>>()
            .last().data as AiMessage

        val negativeIds = negativeMsg.suggestedMovies.flatMap { it.matchedCinemas }.flatMap { it.showtimes }.map { it.showtimeId }
        assertTrue("Offset âm phải tải ngày hôm trước (29/10) và 30/10", fakeShowtimeRepoNegative.requestedDates.containsAll(listOf("2026-10-29", "2026-10-30")))
        assertTrue("Phải giữ suất 23:45 ngày 29", negativeIds.contains(202L))
        assertTrue("Phải giữ suất 00:15 ngày 30", negativeIds.contains(203L))
        assertFalse("Phải loại suất 00:15 ngày 29", negativeIds.contains(201L))
    }

    @Test
    fun respectsStartAndEndInclusiveFlagsAndSingleBoundLabels() {
        val exact2000 = "2026-10-29T20:00:00"

        val after2000 = AiMessageMapper.mapSearchCriteria(
            AiSearchCriteriaResponseDto(
                date = "2026-10-29",
                timeRange = AiTimeRangeDto(from = "20:00", to = null, startDayOffset = 0, startInclusive = false)
            )
        )
        assertEquals("Sau 20:00", after2000.timeRangeLabel)
        assertFalse("Sau 20:00 phải loại suất đúng 20:00", after2000.matchesShowtimeTime(exact2000))

        val before2000 = AiMessageMapper.mapSearchCriteria(
            AiSearchCriteriaResponseDto(
                date = "2026-10-29",
                timeRange = AiTimeRangeDto(from = null, to = "20:00", endDayOffset = 0, endInclusive = false)
            )
        )
        assertEquals("Trước 20:00", before2000.timeRangeLabel)
        assertFalse("Trước 20:00 phải loại suất đúng 20:00", before2000.matchesShowtimeTime(exact2000))

        val from2000 = AiMessageMapper.mapSearchCriteria(
            AiSearchCriteriaResponseDto(
                date = "2026-10-29",
                timeRange = AiTimeRangeDto(from = "20:00", to = null, startDayOffset = 0, startInclusive = true)
            )
        )
        assertEquals("Từ 20:00", from2000.timeRangeLabel)
        assertTrue("Từ 20:00 phải giữ suất đúng 20:00", from2000.matchesShowtimeTime(exact2000))

        val until2000 = AiMessageMapper.mapSearchCriteria(
            AiSearchCriteriaResponseDto(
                date = "2026-10-29",
                timeRange = AiTimeRangeDto(from = null, to = "20:00", endDayOffset = 0, endInclusive = true)
            )
        )
        assertEquals("Đến 20:00", until2000.timeRangeLabel)
        assertTrue("Đến 20:00 phải giữ suất đúng 20:00", until2000.matchesShowtimeTime(exact2000))

        // Không có khoảng giờ chính xác từ API -> fallback sang TimeSlotFilter
        val slotOnly = AiExtractedCriteria(timeSlot = TimeSlotFilter.SLOT_17_21)
        assertTrue(slotOnly.matchesShowtimeTime("2026-10-29T18:00:00"))
        assertTrue(slotOnly.matchesShowtimeTime(exact2000))
        assertFalse(slotOnly.matchesShowtimeTime("2026-10-29T15:00:00"))
    }

    @Test
    fun preservesExactTimeRangeWhenNavigatingFromAssistantToShowtimeScreen() = runBlocking {
        val showtime1800 = buildShowtime(301L, "2026-10-29T18:00:00", "2026-10-29T19:50:00")
        val showtime2000 = buildShowtime(302L, "2026-10-29T20:00:00", "2026-10-29T21:50:00")

        val fakeCinemaRepo = FakeCinemaRepository(listOf(sampleCinema))
        val fakeShowtimeRepo = FakeShowtimeRepository(listOf(showtime1800, showtime2000))

        // 1. Trợ lý tìm suất với khoảng 19:30 - 20:30
        val aiRepo = AiRepositoryImpl(
            aiApi = FakeAiApi {
                ApiResponseDto(
                    status = 200,
                    data = AiSearchCriteriaResponseDto(
                        genre = "kinh dị",
                        date = "2026-10-29",
                        timeRange = AiTimeRangeDto(
                            from = "19:30",
                            to = "20:30",
                            startDayOffset = 0,
                            endDayOffset = 0,
                            startInclusive = true,
                            endInclusive = true
                        )
                    )
                )
            },
            movieRepository = FakeMovieRepository(listOf(sampleMovie)),
            cinemaRepository = fakeCinemaRepo,
            showtimeRepository = fakeShowtimeRepo,
            nowProvider = { LocalDateTime.of(2026, 10, 29, 0, 0) }
        )

        val assistantMsg = aiRepo.askAssistant("Tìm phim kinh dị khoảng 20 giờ ngày 29/10")
            .toList()
            .filterIsInstance<Resource.Success<*>>()
            .last().data as AiMessage

        val suggestedCard = assistantMsg.suggestedMovies.first()
        val assistantShowtimeIds = suggestedCard.matchedCinemas.flatMap { it.showtimes }.map { it.showtimeId }
        assertTrue("Danh sách gợi ý phải giữ suất 20:00", assistantShowtimeIds.contains(302L))
        assertFalse("Danh sách gợi ý phải loại suất 18:00", assistantShowtimeIds.contains(301L))

        // 2. Tạo route chuyển sang màn hình lịch chiếu giống AssistantScreen
        val c = suggestedCard.appliedCriteria
        val route = Screen.Showtime.createRoute(
            movieId = suggestedCard.movie.movieId,
            movieTitle = suggestedCard.movie.title,
            date = c.date.orEmpty(),
            timeSlot = c.timeSlot.name,
            locationMode = c.locationMode.name,
            city = c.city,
            brand = c.brand,
            timeFrom = c.timeFrom.orEmpty(),
            timeTo = c.timeTo.orEmpty(),
            startDayOffset = c.startDayOffset,
            endDayOffset = c.endDayOffset,
            startInclusive = c.startInclusive,
            endInclusive = c.endInclusive
        )
        val params = parseQueryParams(route)

        // 3. Khởi tạo ShowtimeViewModel với các tham số nhận từ route
        val showtimeViewModel = ShowtimeViewModel(
            getShowtimesUseCase = GetShowtimesUseCase(fakeShowtimeRepo),
            getCinemasUseCase = GetCinemasUseCase(fakeCinemaRepo),
            nowProvider = { LocalDateTime.of(2026, 10, 29, 0, 0) }
        )
        val targetDate = showtimeViewModel.applyPreservedCriteria(
            initialDate = params["date"].orEmpty(),
            initialTimeSlot = params["timeSlot"] ?: "ALL",
            initialLocationMode = params["locationMode"] ?: "NONE",
            initialCity = params["city"].orEmpty(),
            initialBrand = params["brand"].orEmpty(),
            initialTimeFrom = params["timeFrom"].orEmpty(),
            initialTimeTo = params["timeTo"].orEmpty(),
            initialStartDayOffset = params["startDayOffset"].orEmpty(),
            initialEndDayOffset = params["endDayOffset"].orEmpty(),
            initialStartInclusive = params["startInclusive"].orEmpty(),
            initialEndInclusive = params["endInclusive"].orEmpty()
        )
        showtimeViewModel.loadShowtimesInternal(movieId = suggestedCard.movie.movieId, queryDate = targetDate)

        val screenShowtimeIds = showtimeViewModel.uiState.value.cinemaGroups
            .flatMap { it.showtimes }
            .map { it.showtimeId }
        assertTrue("Màn hình lịch chiếu phải giữ suất 20:00", screenShowtimeIds.contains(302L))
        assertFalse("Màn hình lịch chiếu phải loại suất 18:00", screenShowtimeIds.contains(301L))

        // 4. Kiểm tra đường điều hướng cũ chỉ truyền timeSlot vẫn hoạt động
        val legacyRoute = Screen.Showtime.createRoute(
            movieId = sampleMovie.movieId,
            movieTitle = sampleMovie.title,
            date = "2026-10-29",
            timeSlot = TimeSlotFilter.SLOT_17_21.name
        )
        val legacyParams = parseQueryParams(legacyRoute)
        val legacyVm = ShowtimeViewModel(
            getShowtimesUseCase = GetShowtimesUseCase(fakeShowtimeRepo),
            getCinemasUseCase = GetCinemasUseCase(fakeCinemaRepo),
            nowProvider = { LocalDateTime.of(2026, 10, 29, 0, 0) }
        )
        val legacyDate = legacyVm.applyPreservedCriteria(
            initialDate = legacyParams["date"].orEmpty(),
            initialTimeSlot = legacyParams["timeSlot"] ?: "ALL"
        )
        legacyVm.loadShowtimesInternal(movieId = sampleMovie.movieId, queryDate = legacyDate)

        val legacyIds = legacyVm.uiState.value.cinemaGroups.flatMap { it.showtimes }.map { it.showtimeId }
        assertTrue("Route cũ chỉ truyền SLOT_17_21 phải giữ suất 18:00", legacyIds.contains(301L))
        assertTrue("Route cũ chỉ truyền SLOT_17_21 phải giữ suất 20:00", legacyIds.contains(302L))
    }

    @Test
    fun dateTimeUtilsIsShowtimeUpcomingBlocksExactStartTimePastAndNonOpenStatus() {
        val now = LocalDateTime.of(2026, 12, 10, 21, 9, 0)

        assertFalse(DateTimeUtils.isShowtimeUpcoming("2026-12-10T19:00:00", "OPEN", now))
        assertFalse(DateTimeUtils.isShowtimeUpcoming("2026-12-10T21:09:00", "OPEN", now))
        assertTrue(DateTimeUtils.isShowtimeUpcoming("2026-12-10T21:10:00", "OPEN", now))
        assertFalse(DateTimeUtils.isShowtimeUpcoming("2026-12-10T22:00:00", "CLOSED", now))
    }

    @Test
    fun showtimeViewModelHidesPastAndClosedShowtimes() = runBlocking {
        val now = LocalDateTime.of(2026, 12, 10, 21, 9, 0)
        val past1900 = buildShowtime(401L, "2026-12-10T19:00:00", "2026-12-10T21:08:00")
        val exact2109 = buildShowtime(402L, "2026-12-10T21:09:00", "2026-12-10T23:17:00")
        val closed2200 = buildShowtime(403L, "2026-12-10T22:00:00", "2026-12-11T00:08:00").copy(status = "CLOSED")
        val future2130 = buildShowtime(404L, "2026-12-10T21:30:00", "2026-12-10T23:38:00")

        val fakeShowtimeRepo = FakeShowtimeRepository(listOf(past1900, exact2109, closed2200, future2130))
        val fakeCinemaRepo = FakeCinemaRepository(listOf(sampleCinema))

        val vm = ShowtimeViewModel(
            getShowtimesUseCase = GetShowtimesUseCase(fakeShowtimeRepo),
            getCinemasUseCase = GetCinemasUseCase(fakeCinemaRepo),
            nowProvider = { now }
        )
        vm.loadShowtimesInternal(movieId = sampleMovie.movieId, queryDate = "2026-12-10")

        val visibleIds = vm.uiState.value.cinemaGroups.flatMap { it.showtimes }.map { it.showtimeId }
        assertEquals(listOf(404L), visibleIds)
    }

    @Test
    fun aiRepositoryHidesPastShowtimes() = runBlocking {
        val now = LocalDateTime.of(2026, 12, 10, 21, 9, 0)
        val past1900 = buildShowtime(501L, "2026-12-10T19:00:00", "2026-12-10T21:08:00")
        val future2200 = buildShowtime(502L, "2026-12-10T22:00:00", "2026-12-11T00:08:00")

        val repo = AiRepositoryImpl(
            aiApi = FakeAiApi {
                ApiResponseDto(
                    status = 200,
                    data = AiSearchCriteriaResponseDto(
                        genre = "kinh dị",
                        date = "2026-12-10",
                        requiresClarification = false
                    )
                )
            },
            movieRepository = FakeMovieRepository(listOf(sampleMovie)),
            cinemaRepository = FakeCinemaRepository(listOf(sampleCinema)),
            showtimeRepository = FakeShowtimeRepository(listOf(past1900, future2200)),
            nowProvider = { now }
        )

        val msg = repo.askAssistant("Tìm phim kinh dị hôm nay")
            .toList()
            .filterIsInstance<Resource.Success<*>>()
            .last().data as AiMessage

        val matchedIds = msg.suggestedMovies.flatMap { it.matchedCinemas }.flatMap { it.showtimes }.map { it.showtimeId }
        assertFalse(matchedIds.contains(501L))
        assertTrue(matchedIds.contains(502L))
    }

    @Test
    fun duneSearchDoesNotExtractFakeCityAndFindsNextUpcomingShowtime() = runBlocking {
        val dune = sampleMovie.copy(movieId = 4L, title = "Hành Tinh Cát: Phần Hai")
        val nextShowtime = buildShowtime(601L, "2026-12-24T19:00:00", "2026-12-24T21:47:00").copy(
            movieId = dune.movieId,
            movieTitle = dune.title
        )
        val now = LocalDateTime.of(2026, 12, 23, 15, 0)

        // 1. Gemini trả intent SEARCH, movieTitle = "hanh tinh cat", location = null
        val remoteRepo = AiRepositoryImpl(
            aiApi = FakeAiApi {
                ApiResponseDto(
                    status = 200,
                    data = AiSearchCriteriaResponseDto(
                        intent = "SEARCH",
                        movieTitle = "hanh tinh cat",
                        location = null
                    )
                )
            },
            movieRepository = FakeMovieRepository(listOf(dune)),
            cinemaRepository = FakeCinemaRepository(listOf(sampleCinema)),
            showtimeRepository = FakeShowtimeRepository(listOf(nextShowtime)),
            nowProvider = { now }
        )
        val remoteMsg = remoteRepo.askAssistant("tim phim hanh tinh cat")
            .toList().filterIsInstance<Resource.Success<*>>().last().data as AiMessage
        assertEquals(AiIntentType.SEARCH_SHOWTIME_OR_MOVIE, remoteMsg.intentType)
        assertEquals("", remoteMsg.extractedCriteria?.city)
        assertEquals(LocationFilterMode.NONE, remoteMsg.extractedCriteria?.locationMode)
        assertEquals(dune.title, remoteMsg.extractedCriteria?.movieTitle)
        assertTrue(remoteMsg.matchedCinemasOnly.isEmpty())
        assertTrue(remoteMsg.content.contains("19:00"))
        assertTrue(remoteMsg.content.contains("24/12"))
        assertTrue(remoteMsg.clarificationOptions.any { it.label == "Xem lịch ngày 24/12" })

        // 2. Fallback offline khi Gemini lỗi vẫn không sinh khu vực "Cat"
        val fallbackRepo = AiRepositoryImpl(
            aiApi = FakeAiApi { throw RuntimeException("Gemini offline") },
            movieRepository = FakeMovieRepository(listOf(dune)),
            cinemaRepository = FakeCinemaRepository(listOf(sampleCinema)),
            showtimeRepository = FakeShowtimeRepository(listOf(nextShowtime)),
            nowProvider = { now }
        )
        val fallbackMsg = fallbackRepo.askAssistant("tim phim hanh tinh cat")
            .toList().filterIsInstance<Resource.Success<*>>().last().data as AiMessage
        assertEquals("", fallbackMsg.extractedCriteria?.city)
        assertEquals(LocationFilterMode.NONE, fallbackMsg.extractedCriteria?.locationMode)
        assertEquals(dune.title, fallbackMsg.extractedCriteria?.movieTitle)
        assertTrue(fallbackMsg.matchedCinemasOnly.isEmpty())
        assertTrue(fallbackMsg.content.contains("19:00"))
        assertTrue(fallbackMsg.content.contains("24/12"))
        assertTrue(fallbackMsg.clarificationOptions.any { it.label == "Xem lịch ngày 24/12" })
    }

    @Test
    fun followUpAnyDateUsesPreviousMovieAndHandlesEmptyOrUpcomingShowtimes() = runBlocking {
        val panda = sampleMovie.copy(movieId = 2L, title = "Kung Fu Panda 4")
        val dune = sampleMovie.copy(movieId = 4L, title = "Hành Tinh Cát: Phần Hai")
        val duneShowtime = buildShowtime(701L, "2026-12-24T19:00:00", "2026-12-24T21:47:00").copy(
            movieId = dune.movieId,
            movieTitle = dune.title
        )
        val now = LocalDateTime.of(2026, 12, 23, 15, 0)
        val query = "kiem suat chieu cua Bo nay di, không phan biet ngay"

        // 1. Gemini usePreviousMovie=true, anyDate=true cho phim không còn suất (Kung Fu Panda 4)
        val pandaShowtimeRepo = FakeShowtimeRepository(emptyList())
        val pandaRepo = AiRepositoryImpl(
            aiApi = FakeAiApi {
                ApiResponseDto(
                    status = 200,
                    data = AiSearchCriteriaResponseDto(
                        intent = "SEARCH",
                        usePreviousMovie = true,
                        anyDate = true
                    )
                )
            },
            movieRepository = FakeMovieRepository(listOf(panda, dune)),
            cinemaRepository = FakeCinemaRepository(listOf(sampleCinema)),
            showtimeRepository = pandaShowtimeRepo,
            nowProvider = { now }
        )
        val pandaMsg = pandaRepo.askAssistant(query, AiExtractedCriteria(movieTitle = panda.title, date = "2026-12-23"))
            .toList().filterIsInstance<Resource.Success<*>>().last().data as AiMessage
        assertEquals(panda.title, pandaMsg.extractedCriteria?.movieTitle)
        assertEquals(null, pandaMsg.extractedCriteria?.date)
        assertTrue(pandaMsg.extractedCriteria?.anyDate == true)
        assertEquals("Mọi ngày sắp tới", pandaMsg.extractedCriteria?.dateLabel)
        assertTrue(pandaShowtimeRepo.requestedDates.contains(null))
        assertTrue(pandaMsg.matchedCinemasOnly.isEmpty())
        assertTrue(pandaMsg.content.contains("chưa có lịch chiếu sắp tới"))

        // 2. Fallback offline cho phim có suất chiếu 24/12 (Hành Tinh Cát: Phần Hai)
        val duneShowtimeRepo = FakeShowtimeRepository(listOf(duneShowtime))
        val duneRepo = AiRepositoryImpl(
            aiApi = FakeAiApi { throw RuntimeException("Quota exceeded") },
            movieRepository = FakeMovieRepository(listOf(panda, dune)),
            cinemaRepository = FakeCinemaRepository(listOf(sampleCinema)),
            showtimeRepository = duneShowtimeRepo,
            nowProvider = { now }
        )
        val duneMsg = duneRepo.askAssistant(query, AiExtractedCriteria(movieTitle = dune.title, date = "2026-12-23"))
            .toList().filterIsInstance<Resource.Success<*>>().last().data as AiMessage
        assertEquals(dune.title, duneMsg.extractedCriteria?.movieTitle)
        assertEquals(null, duneMsg.extractedCriteria?.date)
        assertTrue(duneMsg.extractedCriteria?.anyDate == true)
        assertTrue(duneShowtimeRepo.requestedDates.contains(null))
        val showtimeIds = duneMsg.suggestedMovies.flatMap { it.matchedCinemas }.flatMap { it.showtimes }.map { it.showtimeId }
        assertEquals(listOf(701L), showtimeIds)
    }

    @Test
    fun usePreviousMovieWithoutContextAsksForClarification() = runBlocking {
        val repo = AiRepositoryImpl(
            aiApi = FakeAiApi {
                ApiResponseDto(
                    status = 200,
                    data = AiSearchCriteriaResponseDto(
                        intent = "SEARCH",
                        usePreviousMovie = true,
                        anyDate = true
                    )
                )
            },
            movieRepository = FakeMovieRepository(listOf(sampleMovie)),
            cinemaRepository = FakeCinemaRepository(listOf(sampleCinema)),
            showtimeRepository = FakeShowtimeRepository(emptyList())
        )
        val msg = repo.askAssistant("kiem suat chieu cua Bo nay di, không phan biet ngay", previousCriteria = null)
            .toList().filterIsInstance<Resource.Success<*>>().last().data as AiMessage
        assertEquals(AiIntentType.CLARIFICATION, msg.intentType)
        assertTrue(msg.clarificationOptions.isNotEmpty())
    }

    @Test
    fun aiFirstRouterRoutesNaturalReviewFaqAndUnsupportedIntents() = runBlocking {
        val dune = sampleMovie.copy(movieId = 4L, title = "Hành Tinh Cát: Phần Hai")
        val showtimes = FakeShowtimeRepository(emptyList())

        // 1. REVIEW_SUMMARY với usePreviousMovie = true
        val reviewPrevApi = FakeAiApi {
            ApiResponseDto(
                status = 200,
                data = AiSearchCriteriaResponseDto(intent = "REVIEW_SUMMARY", usePreviousMovie = true)
            )
        }
        val reviewPrevRepo = AiRepositoryImpl(reviewPrevApi, FakeMovieRepository(listOf(dune)), FakeCinemaRepository(emptyList()), showtimes)
        val reviewPrevMsg = reviewPrevRepo.askAssistant("phim nay coi dang tien khong", AiExtractedCriteria(movieTitle = dune.title))
            .toList().filterIsInstance<Resource.Success<*>>().last().data as AiMessage
        assertEquals(AiIntentType.REVIEW_SUMMARY, reviewPrevMsg.intentType)
        assertEquals(listOf(dune.movieId), reviewPrevApi.summaryRequests)

        // 2. REVIEW_SUMMARY với movieTitle chưa khớp regex review local
        val reviewTitleApi = FakeAiApi {
            ApiResponseDto(
                status = 200,
                data = AiSearchCriteriaResponseDto(intent = "REVIEW_SUMMARY", movieTitle = "hanh tinh cat")
            )
        }
        val reviewTitleRepo = AiRepositoryImpl(reviewTitleApi, FakeMovieRepository(listOf(dune)), FakeCinemaRepository(emptyList()), showtimes)
        val reviewTitleMsg = reviewTitleRepo.askAssistant("co nen di xem hanh tinh cat khong")
            .toList().filterIsInstance<Resource.Success<*>>().last().data as AiMessage
        assertEquals(AiIntentType.REVIEW_SUMMARY, reviewTitleMsg.intentType)
        assertEquals(listOf(dune.movieId), reviewTitleApi.summaryRequests)

        // 3. FAQ_POLICY không chứa từ khóa FAQ cứng ở local
        val faqApi = FakeAiApi {
            ApiResponseDto(
                status = 200,
                data = AiSearchCriteriaResponseDto(intent = "FAQ_POLICY")
            )
        }
        val faqRepo = AiRepositoryImpl(faqApi, FakeMovieRepository(listOf(dune)), FakeCinemaRepository(emptyList()), showtimes)
        val faqQuery = "mình mua nhầm suất rồi có xin đổi sang giờ khác được không"
        val faqMsg = faqRepo.askAssistant(faqQuery)
            .toList().filterIsInstance<Resource.Success<*>>().last().data as AiMessage
        assertEquals(AiIntentType.FAQ_POLICY, faqMsg.intentType)
        assertEquals(listOf(faqQuery), faqApi.faqRequests)

        // 4. UNSUPPORTED không truy vấn suất chiếu
        val unsupportedApi = FakeAiApi {
            ApiResponseDto(
                status = 200,
                data = AiSearchCriteriaResponseDto(intent = "UNSUPPORTED")
            )
        }
        val unsupportedShowtimes = FakeShowtimeRepository(emptyList())
        val unsupportedRepo = AiRepositoryImpl(unsupportedApi, FakeMovieRepository(listOf(dune)), FakeCinemaRepository(emptyList()), unsupportedShowtimes)
        val unsupportedMsg = unsupportedRepo.askAssistant("tôi muốn nấu cơm")
            .toList().filterIsInstance<Resource.Success<*>>().last().data as AiMessage
        assertEquals(AiIntentType.GREETING_HELP, unsupportedMsg.intentType)
        assertTrue(unsupportedShowtimes.requestedDates.isEmpty())
    }

    @Test
    fun mergeRemoteAndLocalCriteriaDoesNotLetLocalCityPolluteGeminiResult() {
        val repo = AiRepositoryImpl(
            aiApi = FakeAiApi { ApiResponseDto(data = AiSearchCriteriaResponseDto()) },
            movieRepository = FakeMovieRepository(listOf(sampleMovie)),
            cinemaRepository = FakeCinemaRepository(listOf(sampleCinema)),
            showtimeRepository = FakeShowtimeRepository(emptyList())
        )
        val remote = AiExtractedCriteria(
            movieTitle = "hanh tinh cat",
            locationMode = LocationFilterMode.NONE,
            city = "",
            remoteIntent = AiRemoteIntent.SEARCH
        )
        val local = AiExtractedCriteria(
            movieTitle = "hanh tinh cat",
            locationMode = LocationFilterMode.PROVINCE,
            city = "Cat",
            locationLabel = "Khu vực: Cat"
        )
        val merged = repo.mergeRemoteAndLocalCriteria(remote, local)
        assertEquals("", merged.city)
        assertEquals(LocationFilterMode.NONE, merged.locationMode)
        assertEquals(null, merged.locationLabel)
    }

    @Test
    fun generalUpcomingMoviesQueryDoesNotInheritPreviousMovie() = runBlocking {
        val panda = sampleMovie.copy(movieId = 2L, title = "Kung Fu Panda 4")
        val dune = sampleMovie.copy(movieId = 4L, title = "Hành Tinh Cát: Phần Hai")
        val duneShowtime = buildShowtime(801L, "2026-12-24T19:00:00", "2026-12-24T21:47:00").copy(
            movieId = dune.movieId,
            movieTitle = dune.title
        )
        val repo = AiRepositoryImpl(
            aiApi = FakeAiApi {
                ApiResponseDto(
                    status = 200,
                    data = AiSearchCriteriaResponseDto(
                        intent = "SEARCH",
                        anyDate = true
                    )
                )
            },
            movieRepository = FakeMovieRepository(listOf(panda, dune)),
            cinemaRepository = FakeCinemaRepository(listOf(sampleCinema)),
            showtimeRepository = FakeShowtimeRepository(listOf(duneShowtime)),
            nowProvider = { LocalDateTime.of(2026, 12, 23, 15, 0) }
        )
        val msg = repo.askAssistant(
            "Có phim gì đang có suất chiếu sắp tới?",
            previousCriteria = AiExtractedCriteria(movieTitle = panda.title, date = "2026-12-23")
        ).toList().filterIsInstance<Resource.Success<*>>().last().data as AiMessage
        assertEquals(null, msg.extractedCriteria?.movieTitle)
        assertEquals(listOf(dune.movieId), msg.suggestedMovies.map { it.movie.movieId })
    }

    @Test
    fun exactTimeRangeMatchesCrossMidnightWhenTargetDateIsNull() {
        val overnight = ExactTimeRangeFilter(
            from = "22:00",
            to = "01:00",
            startDayOffset = 0,
            endDayOffset = 1,
            startInclusive = true,
            endInclusive = true
        )
        assertTrue(overnight.matches("2026-12-24T23:00:00", null))
        assertTrue(overnight.matches("2026-12-25T00:30:00", null))
        assertFalse(overnight.matches("2026-12-24T19:00:00", null))
    }

    @Test
    fun reviewSummaryPreservesSameMovieFiltersDoesNotPinNewMovieToTodayAndRespectsWordBoundaries() = runBlocking {
        val deadpool = sampleMovie.copy(movieId = 42L, title = "Deadpool và Wolverine")
        val catwoman = sampleMovie.copy(movieId = 99L, title = "Catwoman")
        val api = FakeAiApi {
            ApiResponseDto(
                status = 200,
                data = AiSearchCriteriaResponseDto(intent = "REVIEW_SUMMARY", movieTitle = "Deadpool")
            )
        }
        val repo = AiRepositoryImpl(
            aiApi = api,
            movieRepository = FakeMovieRepository(listOf(deadpool, catwoman)),
            cinemaRepository = FakeCinemaRepository(listOf(sampleCinema)),
            showtimeRepository = FakeShowtimeRepository(emptyList()),
            nowProvider = { LocalDateTime.of(2026, 12, 23, 15, 0) }
        )

        // 1. Khi hỏi review phim mới, không ép cứng date = hôm nay vào extractedCriteria
        val freshReview = repo.askAssistant("Phim Deadpool được review thế nào?")
            .toList().filterIsInstance<Resource.Success<*>>().last().data as AiMessage
        assertEquals(AiIntentType.REVIEW_SUMMARY, freshReview.intentType)
        assertEquals(deadpool.title, freshReview.extractedCriteria?.movieTitle)
        assertEquals(null, freshReview.extractedCriteria?.date)
        assertTrue("Fast-path phải xử lý trực tiếp câu review tự nhiên", api.searchRequests.isEmpty())

        // 2. Khi đang có bộ lọc ngày mai / buổi tối / CGV của cùng bộ phim rồi hỏi tiếp review, giữ nguyên bộ lọc cũ
        val prevFilters = AiExtractedCriteria(
            movieTitle = deadpool.title,
            date = "2026-12-24",
            dateLabel = "Ngày mai (24/12)",
            timeSlot = TimeSlotFilter.SLOT_17_21,
            brand = "CGV"
        )
        val sameMovieReview = repo.askAssistant("Phim này có hay không?", prevFilters)
            .toList().filterIsInstance<Resource.Success<*>>().last().data as AiMessage
        assertEquals(AiIntentType.REVIEW_SUMMARY, sameMovieReview.intentType)
        assertEquals("2026-12-24", sameMovieReview.extractedCriteria?.date)
        assertEquals(TimeSlotFilter.SLOT_17_21, sameMovieReview.extractedCriteria?.timeSlot)
        assertEquals("CGV", sameMovieReview.extractedCriteria?.brand)

        // 3. Tên phim ngắn < 4 ký tự ("Cát" -> "cat") không được khớp nhầm chuỗi con vào "Catwoman"
        val offlineRepo = AiRepositoryImpl(
            aiApi = FakeAiApi { throw RuntimeException("Offline") },
            movieRepository = FakeMovieRepository(listOf(deadpool, catwoman)),
            cinemaRepository = FakeCinemaRepository(emptyList()),
            showtimeRepository = FakeShowtimeRepository(emptyList())
        )
        val shortTitleMsg = offlineRepo.askAssistant("Review phim Cát")
            .toList().filterIsInstance<Resource.Success<*>>().last().data as AiMessage
        assertEquals(AiIntentType.CLARIFICATION, shortTitleMsg.intentType)

        // 4. Câu khẩu ngữ phức tạp mà local fast-path chưa tìm thấy phim sẽ fallback sang Gemini để lấy tên chuẩn
        val colloquialMsg = repo.askAssistant("Review cái phim siêu anh hùng có ông Deadpool mặc đồ đỏ đi bạn")
            .toList().filterIsInstance<Resource.Success<*>>().last().data as AiMessage
        assertEquals(AiIntentType.REVIEW_SUMMARY, colloquialMsg.intentType)
        assertEquals(deadpool.title, colloquialMsg.reviewSummary?.movieTitle)
        assertEquals(1, api.searchRequests.size)
    }

    @Test
    fun reusesPrefetchedRemoteSearchResponsePreservesPrivacyErrorAndGuardsShortTitlesInSearch() = runBlocking {
        val deadpool = sampleMovie.copy(movieId = 42L, title = "Deadpool và Wolverine")
        val catwoman = sampleMovie.copy(movieId = 99L, title = "Catwoman")

        // 1. Fast-path review không khớp -> Gemini trả SEARCH -> tái sử dụng response, chỉ gọi Gemini đúng 1 lần
        val searchFallbackApi = FakeAiApi {
            ApiResponseDto(
                status = 200,
                data = AiSearchCriteriaResponseDto(
                    intent = "SEARCH",
                    movieTitle = "Deadpool"
                )
            )
        }
        val searchRepo = AiRepositoryImpl(
            aiApi = searchFallbackApi,
            movieRepository = FakeMovieRepository(listOf(deadpool, catwoman)),
            cinemaRepository = FakeCinemaRepository(listOf(sampleCinema)),
            showtimeRepository = FakeShowtimeRepository(emptyList()),
            nowProvider = { LocalDateTime.of(2026, 12, 23, 15, 0) }
        )
        val searchMsg = searchRepo.askAssistant("Review lịch chiếu Deadpool tối nay ở CGV")
            .toList().filterIsInstance<Resource.Success<*>>().last().data as AiMessage
        assertEquals(AiIntentType.SEARCH_SHOWTIME_OR_MOVIE, searchMsg.intentType)
        assertEquals(deadpool.title, searchMsg.extractedCriteria?.movieTitle)
        assertEquals(1, searchFallbackApi.searchRequests.size)

        // 2. Fast-path review không khớp -> backend trả HTTP 400 thông tin cá nhân -> giữ nguyên cảnh báo privacy
        val privacyMessage = "Vui lòng bỏ thông tin cá nhân, địa chỉ riêng và thông tin bí mật khỏi câu tìm kiếm."
        val privacyApi = FakeAiApi {
            ApiResponseDto(
                success = false,
                status = 400,
                message = privacyMessage,
                data = null
            )
        }
        val privacyRepo = AiRepositoryImpl(
            aiApi = privacyApi,
            movieRepository = FakeMovieRepository(listOf(deadpool, catwoman)),
            cinemaRepository = FakeCinemaRepository(listOf(sampleCinema)),
            showtimeRepository = FakeShowtimeRepository(emptyList())
        )
        val privacyMsg = privacyRepo.askAssistant("Review phim cho 0901234567")
            .toList().filterIsInstance<Resource.Success<*>>().last().data as AiMessage
        assertEquals(AiIntentType.GREETING_HELP, privacyMsg.intentType)
        assertEquals(privacyMessage, privacyMsg.content)
        assertEquals(1, privacyApi.searchRequests.size)

        // 3. Tìm kiếm tên phim ngắn "Cát" (< 4 ký tự) không được khớp nhầm chuỗi con vào "Catwoman"
        val shortSearchApi = FakeAiApi {
            ApiResponseDto(
                status = 200,
                data = AiSearchCriteriaResponseDto(
                    intent = "SEARCH",
                    movieTitle = "Cát"
                )
            )
        }
        val shortSearchRepo = AiRepositoryImpl(
            aiApi = shortSearchApi,
            movieRepository = FakeMovieRepository(listOf(deadpool, catwoman)),
            cinemaRepository = FakeCinemaRepository(listOf(sampleCinema)),
            showtimeRepository = FakeShowtimeRepository(emptyList()),
            nowProvider = { LocalDateTime.of(2026, 12, 23, 15, 0) }
        )
        val shortSearchMsg = shortSearchRepo.askAssistant("Tìm phim Cát")
            .toList().filterIsInstance<Resource.Success<*>>().last().data as AiMessage
        assertEquals("Cát", shortSearchMsg.extractedCriteria?.movieTitle)
        assertTrue(shortSearchMsg.suggestedMovies.isEmpty())
    }
}
