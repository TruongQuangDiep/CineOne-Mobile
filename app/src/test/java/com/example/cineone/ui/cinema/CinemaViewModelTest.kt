package com.example.cineone.ui.cinema

import com.example.cineone.core.common.Resource
import com.example.cineone.core.util.LocationFilterMode
import com.example.cineone.core.util.TimeSlotFilter
import com.example.cineone.domain.model.Cinema
import com.example.cineone.domain.model.Fnb
import com.example.cineone.domain.model.Movie
import com.example.cineone.domain.model.Showtime
import com.example.cineone.domain.repository.CinemaRepository
import com.example.cineone.domain.repository.MovieRepository
import com.example.cineone.domain.repository.ShowtimeRepository
import com.example.cineone.domain.usecase.GetCinemasUseCase
import com.example.cineone.domain.usecase.GetMoviesUseCase
import com.example.cineone.domain.usecase.GetShowtimesUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime

private class FakeCinemaRepo(
    private val cinemas: List<Cinema>
) : CinemaRepository {
    override fun getCinemas(q: String?, city: String?, status: String?, page: Int): Flow<Resource<List<Cinema>>> =
        flowOf(Resource.Success(if (page == 0) cinemas else emptyList()))

    override fun getCinemaDetail(cinemaId: Long): Flow<Resource<Cinema>> =
        flowOf(Resource.Success(cinemas.first { it.cinemaId == cinemaId }))

    override fun getCinemaFnbs(cinemaId: Long): Flow<Resource<List<Fnb>>> =
        flowOf(Resource.Success(emptyList()))
}

private class FakeMovieRepoForCinema(
    private val movies: List<Movie>
) : MovieRepository {
    override fun getMovies(q: String?, status: String?, genreId: Long?, page: Int, size: Int): Flow<Resource<List<Movie>>> =
        flowOf(Resource.Success(if (page == 0) movies else emptyList()))

    override fun getMovieDetail(movieId: Long): Flow<Resource<Movie>> =
        flowOf(Resource.Success(movies.first { it.movieId == movieId }))
}

private class FakeShowtimeRepoForCinema(
    private val showtimesByDate: (String?) -> List<Showtime>
) : ShowtimeRepository {
    constructor(showtimes: List<Showtime>) : this({ showtimes })

    override fun getShowtimes(movieId: Long?, cinemaId: Long?, date: String?, page: Int): Flow<Resource<List<Showtime>>> =
        flowOf(Resource.Success(if (page == 0) showtimesByDate(date) else emptyList()))
}

@OptIn(ExperimentalCoroutinesApi::class)
class CinemaViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loadAllCinemas_populatesBrandsCitiesAndFiltersByBrandAndCity() = runTest(testDispatcher) {
        val cinemas = listOf(
            Cinema(cinemaId = 1L, name = "CGV VivoCity", address = "Quận 7", city = "TP.HCM", brandName = "CGV"),
            Cinema(cinemaId = 2L, name = "Lotte Cầu Giấy", address = "Cầu Giấy", city = "Hà Nội", brandName = "Lotte"),
            Cinema(cinemaId = 3L, name = "CGV Vincom", address = "Quận 1", city = "Hồ Chí Minh", brandName = "CGV")
        )
        val vm = CinemaViewModel(
            getCinemasUseCase = GetCinemasUseCase(FakeCinemaRepo(cinemas)),
            getShowtimesUseCase = GetShowtimesUseCase(FakeShowtimeRepoForCinema(emptyList())),
            getMoviesUseCase = GetMoviesUseCase(FakeMovieRepoForCinema(emptyList()))
        )

        vm.loadAllCinemas()
        runCurrent()

        val listState = vm.listUiState.value
        assertEquals(3, listState.allCinemas.size)
        assertEquals(listOf("Đề xuất", "CGV", "Lotte"), listState.availableBrands)
        assertTrue(listState.availableCities.contains("TP. Hồ Chí Minh"))
        assertTrue(listState.availableCities.contains("Hà Nội"))

        vm.selectBrand("CGV")
        assertEquals(listOf(1L, 3L), vm.listUiState.value.filteredCinemas.map { it.cinema.cinemaId })

        vm.selectBrand("Đề xuất")
        vm.selectCityFilter("Hà Nội")
        assertEquals(LocationFilterMode.PROVINCE, vm.listUiState.value.locationMode)
        assertEquals(listOf(2L), vm.listUiState.value.filteredCinemas.map { it.cinema.cinemaId })

        vm.clearLocationFilter()
        assertEquals(3, vm.listUiState.value.filteredCinemas.size)
    }

    @Test
    fun initCinemaDetail_hidesPastShowtimes_filtersSlotsAndRefreshes() = runTest(testDispatcher) {
        var currentNow = LocalDateTime.of(2026, 12, 10, 18, 0, 0)
        val movie = Movie(
            movieId = 10L,
            title = "Mai",
            poster = "",
            trailer = "",
            duration = 130,
            releaseDate = "2026-12-01",
            genres = "Tâm lý",
            rating = 8.8,
            description = ""
        )
        val showtimes = listOf(
            Showtime(1L, 10L, 1L, 1L, "P1", "2026-12-10T17:00:00", "2026-12-10T19:10:00", 85000.0, status = "OPEN"),
            Showtime(2L, 10L, 1L, 1L, "P1", "2026-12-10T19:00:00", "2026-12-10T21:10:00", 85000.0, status = "OPEN"),
            Showtime(3L, 10L, 1L, 1L, "P1", "2026-12-10T22:00:00", "2026-12-11T00:10:00", 85000.0, status = "OPEN"),
            Showtime(4L, 10L, 1L, 1L, "P1", "2026-12-10T22:30:00", "2026-12-11T00:40:00", 85000.0, status = "CLOSED")
        )
        val vm = CinemaViewModel(
            getCinemasUseCase = GetCinemasUseCase(FakeCinemaRepo(emptyList())),
            getShowtimesUseCase = GetShowtimesUseCase(FakeShowtimeRepoForCinema(showtimes)),
            getMoviesUseCase = GetMoviesUseCase(FakeMovieRepoForCinema(listOf(movie))),
            nowProvider = { currentNow }
        )

        vm.initCinemaDetail(cinemaId = 1L, initialDate = "2026-12-10")
        runCurrent()

        val initialIds = vm.detailUiState.value.movieShowtimes.flatMap { it.showtimes }.map { it.showtimeId }
        assertEquals(listOf(2L, 3L), initialIds)

        vm.selectDetailTimeSlot(TimeSlotFilter.SLOT_21_24)
        assertEquals(listOf(3L), vm.detailUiState.value.movieShowtimes.flatMap { it.showtimes }.map { it.showtimeId })

        vm.selectDetailTimeSlot(TimeSlotFilter.ALL)
        currentNow = LocalDateTime.of(2026, 12, 10, 19, 5, 0)
        vm.refreshUpcomingShowtimes()
        assertEquals(listOf(3L), vm.detailUiState.value.movieShowtimes.flatMap { it.showtimes }.map { it.showtimeId })
    }

    @Test
    fun selectDetailDate_switchingFromTomorrowBackToEmptyTodayClearsStaleShowtimes() = runTest(testDispatcher) {
        val now = LocalDateTime.of(2026, 12, 10, 21, 45, 0)
        val movie = Movie(10L, "Deadpool", "", "", 128, "2026-12-01", "Hành động", 8.5, "")
        val tomorrowShowtime = Showtime(
            showtimeId = 20L,
            movieId = 10L,
            cinemaId = 1L,
            roomId = 1L,
            roomName = "P1",
            startTime = "2026-12-11T19:00:00",
            endTime = "2026-12-11T21:08:00",
            price = 85000.0,
            status = "OPEN"
        )
        val repo = FakeShowtimeRepoForCinema { date ->
            if (date == "2026-12-11") listOf(tomorrowShowtime) else emptyList()
        }
        val vm = CinemaViewModel(
            getCinemasUseCase = GetCinemasUseCase(FakeCinemaRepo(emptyList())),
            getShowtimesUseCase = GetShowtimesUseCase(repo),
            getMoviesUseCase = GetMoviesUseCase(FakeMovieRepoForCinema(listOf(movie))),
            nowProvider = { now }
        )

        vm.initCinemaDetail(cinemaId = 1L, initialDate = "2026-12-11")
        runCurrent()
        assertEquals(listOf(20L), vm.detailUiState.value.movieShowtimes.flatMap { it.showtimes }.map { it.showtimeId })

        vm.selectDetailDate(cinemaId = 1L, dateStr = "2026-12-10")
        runCurrent()
        assertFalse(vm.detailUiState.value.isLoading)
        assertTrue(vm.detailUiState.value.movieShowtimes.isEmpty())
    }
}
