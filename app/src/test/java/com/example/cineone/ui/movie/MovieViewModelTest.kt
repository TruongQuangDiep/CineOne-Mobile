package com.example.cineone.ui.movie

import com.example.cineone.core.common.Resource
import com.example.cineone.domain.model.Cinema
import com.example.cineone.domain.model.Fnb
import com.example.cineone.domain.model.Movie
import com.example.cineone.domain.model.Showtime
import com.example.cineone.domain.repository.CinemaRepository
import com.example.cineone.domain.repository.MovieRepository
import com.example.cineone.domain.repository.ShowtimeRepository
import com.example.cineone.domain.usecase.GetCinemasUseCase
import com.example.cineone.domain.usecase.GetMovieDetailUseCase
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

private class FakeMovieRepoForSearch(private val movies: List<Movie>) : MovieRepository {
    override fun getMovies(q: String?, status: String?, genreId: Long?, page: Int, size: Int): Flow<Resource<List<Movie>>> =
        flowOf(Resource.Success(if (page == 0) movies else emptyList()))

    override fun getMovieDetail(movieId: Long): Flow<Resource<Movie>> =
        flowOf(Resource.Success(movies.first { it.movieId == movieId }))
}

private class FakeCinemaRepoForSearch(private val cinemas: List<Cinema>) : CinemaRepository {
    override fun getCinemas(q: String?, city: String?, status: String?, page: Int): Flow<Resource<List<Cinema>>> =
        flowOf(Resource.Success(if (page == 0) cinemas else emptyList()))

    override fun getCinemaDetail(cinemaId: Long): Flow<Resource<Cinema>> =
        flowOf(Resource.Success(cinemas.first { it.cinemaId == cinemaId }))

    override fun getCinemaFnbs(cinemaId: Long): Flow<Resource<List<Fnb>>> =
        flowOf(Resource.Success(emptyList()))
}

private class FakeShowtimeRepoForSearch(
    private val showtimesByDate: (String?) -> List<Showtime>
) : ShowtimeRepository {
    override fun getShowtimes(movieId: Long?, cinemaId: Long?, date: String?, page: Int): Flow<Resource<List<Showtime>>> =
        flowOf(Resource.Success(if (page == 0) showtimesByDate(date) else emptyList()))
}

@OptIn(ExperimentalCoroutinesApi::class)
class MovieViewModelTest {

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
    fun selectSearchDate_switchingFromTomorrowBackToEmptyTodayClearsStaleShowtimes() = runTest(testDispatcher) {
        val now = LocalDateTime.of(2026, 12, 10, 21, 45, 0)
        val movie = Movie(1L, "Deadpool và Wolverine", "", "", 128, "2026-12-01", "Hành động", 8.8, "")
        val cinema = Cinema(10L, "Beta Quang Trung", "Gò Vấp", "TP.HCM", brandName = "Beta")
        val tomorrowShowtime = Showtime(
            showtimeId = 101L,
            movieId = 1L,
            cinemaId = 10L,
            roomId = 1L,
            roomName = "P1",
            startTime = "2026-12-11T19:00:00",
            endTime = "2026-12-11T21:08:00",
            price = 85000.0,
            movieTitle = movie.title,
            cinemaName = cinema.name,
            status = "OPEN"
        )
        val repo = FakeShowtimeRepoForSearch { date ->
            if (date == "2026-12-11") listOf(tomorrowShowtime) else emptyList()
        }
        val vm = MovieViewModel(
            getMovieDetailUseCase = GetMovieDetailUseCase(FakeMovieRepoForSearch(listOf(movie))),
            getMoviesUseCase = GetMoviesUseCase(FakeMovieRepoForSearch(listOf(movie))),
            getCinemasUseCase = GetCinemasUseCase(FakeCinemaRepoForSearch(listOf(cinema))),
            getShowtimesUseCase = GetShowtimesUseCase(repo),
            nowProvider = { now }
        )

        vm.initSearchScreen(initialTabCode = "SHOW_DATE", initialDate = "2026-12-10")
        runCurrent()
        assertFalse(vm.searchUiState.value.isShowtimesLoading)
        assertTrue(vm.searchUiState.value.dateMovieGroups.isEmpty())

        // Switch to tomorrow 11/12 -> shows 19:00 showtime
        vm.selectSearchDate("2026-12-11")
        runCurrent()
        assertFalse(vm.searchUiState.value.isShowtimesLoading)
        assertEquals(
            listOf(101L),
            vm.searchUiState.value.dateMovieGroups.flatMap { it.cinemaGroups }.flatMap { it.showtimes }.map { it.showtimeId }
        )

        // Switch back to today 10/12 (empty) -> stale 11/12 showtime must be cleared
        vm.selectSearchDate("2026-12-10")
        runCurrent()
        assertFalse(vm.searchUiState.value.isShowtimesLoading)
        assertTrue(vm.searchUiState.value.rawShowtimesForDate.isEmpty())
        assertTrue(vm.searchUiState.value.dateMovieGroups.isEmpty())
    }
}
