package com.example.cineone.data.repository

import com.example.cineone.core.common.Resource
import com.example.cineone.core.util.DateTimeUtils
import com.example.cineone.core.util.TimeSlotFilter
import com.example.cineone.data.dto.ApiResponseDto
import com.example.cineone.data.dto.ai.AiSearchCriteriaResponseDto
import com.example.cineone.data.dto.ai.AiTimeRangeDto
import com.example.cineone.data.mapper.AiMessageMapper
import com.example.cineone.data.remote.ai.AiApi
import com.example.cineone.domain.model.AiExtractedCriteria
import com.example.cineone.domain.model.AiIntentType
import com.example.cineone.domain.model.AiMessage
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
        override suspend fun extractSearchCriteria(query: String): ApiResponseDto<AiSearchCriteriaResponseDto> {
            return handler(query)
        }
    }

    private class FakeMovieRepository(private val movies: List<Movie>) : MovieRepository {
        override fun getMovies(
            q: String?,
            status: String?,
            genreId: Long?,
            page: Int,
            size: Int
        ): Flow<Resource<List<Movie>>> = flowOf(Resource.Success(if (page == 0) movies else emptyList()))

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
}
