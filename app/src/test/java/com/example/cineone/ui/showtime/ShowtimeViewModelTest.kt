package com.example.cineone.ui.showtime

import com.example.cineone.core.common.Resource
import com.example.cineone.core.util.LocationFilterMode
import com.example.cineone.core.util.TimeSlotFilter
import com.example.cineone.domain.model.Cinema
import com.example.cineone.domain.model.Fnb
import com.example.cineone.domain.model.Showtime
import com.example.cineone.domain.repository.CinemaRepository
import com.example.cineone.domain.repository.ShowtimeRepository
import com.example.cineone.domain.usecase.GetCinemasUseCase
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

private class FakeShowtimeRepoForVm(
    private val resultProvider: (String?) -> Resource<List<Showtime>>
) : ShowtimeRepository {
    override fun getShowtimes(
        movieId: Long?,
        cinemaId: Long?,
        date: String?,
        page: Int
    ): Flow<Resource<List<Showtime>>> {
        if (page > 0) return flowOf(Resource.Success(emptyList()))
        return flowOf(resultProvider(date))
    }
}

private class FakeCinemaRepoForShowtime(
    private val cinemas: List<Cinema>
) : CinemaRepository {
    override fun getCinemas(q: String?, city: String?, status: String?, page: Int): Flow<Resource<List<Cinema>>> =
        flowOf(Resource.Success(if (page == 0) cinemas else emptyList()))

    override fun getCinemaDetail(cinemaId: Long): Flow<Resource<Cinema>> =
        flowOf(Resource.Success(cinemas.first { it.cinemaId == cinemaId }))

    override fun getCinemaFnbs(cinemaId: Long): Flow<Resource<List<Fnb>>> =
        flowOf(Resource.Success(emptyList()))
}

@OptIn(ExperimentalCoroutinesApi::class)
class ShowtimeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sampleCinemas(): List<Cinema> = listOf(
        Cinema(cinemaId = 1L, name = "CGV VivoCity", address = "Quận 7", city = "TP.HCM", brandName = "CGV"),
        Cinema(cinemaId = 2L, name = "Lotte Gò Vấp", address = "Gò Vấp", city = "TP.HCM", brandName = "Lotte"),
        Cinema(cinemaId = 3L, name = "Beta Thanh Xuân", address = "Thanh Xuân", city = "Hà Nội", brandName = "Beta")
    )

    private fun showtime(
        id: Long,
        cinemaId: Long,
        start: String,
        status: String = "OPEN"
    ): Showtime = Showtime(
        showtimeId = id,
        movieId = 10L,
        cinemaId = cinemaId,
        roomId = id,
        roomName = "P$id",
        startTime = start,
        endTime = start,
        price = 85000.0,
        cinemaName = "Cinema $cinemaId",
        status = status
    )

    @Test
    fun init_generatesSevenUpcomingDatesStartingWithToday() {
        val vm = ShowtimeViewModel(
            getShowtimesUseCase = GetShowtimesUseCase(FakeShowtimeRepoForVm { Resource.Success(emptyList()) }),
            getCinemasUseCase = GetCinemasUseCase(FakeCinemaRepoForShowtime(emptyList()))
        )

        val dates = vm.uiState.value.dates
        assertEquals(7, dates.size)
        assertEquals("Hôm nay", dates.first().dayOfWeek)
        assertTrue(dates.first().isSelected)
        assertEquals(dates.first().dateString, vm.uiState.value.selectedDate)
    }

    @Test
    fun loadShowtimes_hidesPastAndClosedShowtimes_sortsAndFiltersBySlotBrandAndCity() = runTest(testDispatcher) {
        val now = LocalDateTime.of(2026, 12, 10, 18, 0, 0)
        val items = listOf(
            showtime(1L, 1L, "2026-12-10T17:00:00", "OPEN"),   // past
            showtime(2L, 1L, "2026-12-10T22:30:00", "OPEN"),   // future slot 21-24
            showtime(3L, 1L, "2026-12-10T19:30:00", "OPEN"),   // future slot 17-21
            showtime(4L, 2L, "2026-12-10T20:00:00", "CLOSED"), // closed
            showtime(5L, 3L, "2026-12-10T20:15:00", "OPEN")    // Hanoi slot 17-21
        )
        val vm = ShowtimeViewModel(
            getShowtimesUseCase = GetShowtimesUseCase(FakeShowtimeRepoForVm { Resource.Success(items) }),
            getCinemasUseCase = GetCinemasUseCase(FakeCinemaRepoForShowtime(sampleCinemas())),
            nowProvider = { now }
        )

        vm.loadShowtimes(movieId = 10L, date = "2026-12-10")
        runCurrent()

        val groups = vm.uiState.value.cinemaGroups
        assertEquals(2, groups.size)
        val cgvGroup = groups.first { it.cinemaId == 1L }
        assertEquals(listOf(3L, 2L), cgvGroup.showtimes.map { it.showtimeId })

        vm.onTimeSlotSelected(TimeSlotFilter.SLOT_21_24)
        assertEquals(listOf(2L), vm.uiState.value.cinemaGroups.flatMap { it.showtimes }.map { it.showtimeId })

        vm.onTimeSlotSelected(TimeSlotFilter.ALL)
        vm.onBrandSelected("Beta")
        assertEquals(listOf(5L), vm.uiState.value.cinemaGroups.flatMap { it.showtimes }.map { it.showtimeId })

        vm.onBrandSelected("Đề xuất")
        vm.selectCityFilter("TP. Hồ Chí Minh")
        assertEquals(LocationFilterMode.PROVINCE, vm.uiState.value.locationMode)
        assertEquals(listOf(3L, 2L), vm.uiState.value.cinemaGroups.flatMap { it.showtimes }.map { it.showtimeId })

        vm.clearLocationFilter()
        assertEquals(LocationFilterMode.NONE, vm.uiState.value.locationMode)
        assertEquals(3, vm.uiState.value.cinemaGroups.flatMap { it.showtimes }.size)
    }

    @Test
    fun refreshUpcomingShowtimes_dropsShowtimeWhenTimeAdvancesPastStart() = runTest(testDispatcher) {
        var currentNow = LocalDateTime.of(2026, 12, 10, 19, 0, 0)
        val items = listOf(
            showtime(1L, 1L, "2026-12-10T19:15:00", "OPEN"),
            showtime(2L, 1L, "2026-12-10T21:00:00", "OPEN")
        )
        val vm = ShowtimeViewModel(
            getShowtimesUseCase = GetShowtimesUseCase(FakeShowtimeRepoForVm { Resource.Success(items) }),
            getCinemasUseCase = GetCinemasUseCase(FakeCinemaRepoForShowtime(sampleCinemas())),
            nowProvider = { currentNow }
        )

        vm.loadShowtimes(movieId = 10L, date = "2026-12-10")
        runCurrent()
        assertEquals(listOf(1L, 2L), vm.uiState.value.cinemaGroups.flatMap { it.showtimes }.map { it.showtimeId })

        currentNow = LocalDateTime.of(2026, 12, 10, 19, 15, 0)
        vm.refreshUpcomingShowtimes()
        assertEquals(listOf(2L), vm.uiState.value.cinemaGroups.flatMap { it.showtimes }.map { it.showtimeId })
    }

    @Test
    fun loadShowtimes_setsErrorMessageWhenRepositoryFails() = runTest(testDispatcher) {
        val vm = ShowtimeViewModel(
            getShowtimesUseCase = GetShowtimesUseCase(FakeShowtimeRepoForVm { Resource.Error("Mất kết nối máy chủ") }),
            getCinemasUseCase = GetCinemasUseCase(FakeCinemaRepoForShowtime(emptyList()))
        )

        vm.loadShowtimes(movieId = 10L, date = "2026-12-10")
        runCurrent()

        assertEquals("Mất kết nối máy chủ", vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.cinemaGroups.isEmpty())
    }

    @Test
    fun onDateSelected_switchingFromTomorrowBackToEmptyTodayClearsStaleShowtimes() = runTest(testDispatcher) {
        val now = LocalDateTime.of(2026, 12, 10, 21, 45, 0)
        val tomorrowShowtime = showtime(10L, 1L, "2026-12-11T19:00:00", "OPEN")
        val vm = ShowtimeViewModel(
            getShowtimesUseCase = GetShowtimesUseCase(FakeShowtimeRepoForVm { date ->
                if (date == "2026-12-11") Resource.Success(listOf(tomorrowShowtime))
                else Resource.Success(emptyList())
            }),
            getCinemasUseCase = GetCinemasUseCase(FakeCinemaRepoForShowtime(sampleCinemas())),
            nowProvider = { now }
        )

        vm.onDateSelected(movieId = 10L, selectedDateStr = "2026-12-11")
        runCurrent()
        assertEquals(listOf(10L), vm.uiState.value.cinemaGroups.flatMap { it.showtimes }.map { it.showtimeId })
        assertFalse(vm.uiState.value.isLoading)

        vm.onDateSelected(movieId = 10L, selectedDateStr = "2026-12-10")
        runCurrent()
        assertFalse(vm.uiState.value.isLoading)
        assertTrue(vm.uiState.value.cinemaGroups.isEmpty())
    }
}
