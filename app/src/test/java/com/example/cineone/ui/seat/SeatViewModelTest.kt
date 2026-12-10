package com.example.cineone.ui.seat

import com.example.cineone.core.common.Resource
import com.example.cineone.data.dto.seat.HeldSeatDto
import com.example.cineone.data.dto.seat.SeatHoldResponseDto
import com.example.cineone.domain.model.Seat
import com.example.cineone.domain.repository.SeatRepository
import com.example.cineone.domain.usecase.GetSeatsUseCase
import com.example.cineone.domain.usecase.HoldSeatsUseCase
import com.example.cineone.domain.usecase.ReleaseSeatsUseCase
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeSeatRepository : SeatRepository {
    var seatsResult: Resource<List<Seat>> = Resource.Success(emptyList())
    var holdResult: (List<Long>) -> Resource<SeatHoldResponseDto> = { seatIds ->
        Resource.Success(SeatHoldResponseDto(showtimeId = 100L, heldSeatIds = seatIds))
    }
    val holdCalls = mutableListOf<Pair<Long, List<Long>>>()
    val releaseCalls = mutableListOf<Pair<Long, List<Long>>>()

    override fun holdSeats(showtimeId: Long, seatIds: List<Long>): Flow<Resource<SeatHoldResponseDto>> {
        holdCalls.add(showtimeId to seatIds)
        return flowOf(holdResult(seatIds))
    }

    override fun releaseSeats(showtimeId: Long, seatIds: List<Long>): Flow<Resource<Unit>> {
        releaseCalls.add(showtimeId to seatIds)
        return flowOf(Resource.Success(Unit))
    }

    override fun getHeldSeats(showtimeId: Long): Flow<Resource<List<HeldSeatDto>>> =
        flowOf(Resource.Success(emptyList()))

    override fun getShowtimeSeats(showtimeId: Long): Flow<Resource<List<Seat>>> =
        flowOf(seatsResult)
}

@OptIn(ExperimentalCoroutinesApi::class)
class SeatViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createSampleSeats(): List<Seat> =
        (1L..9L).map { idx ->
            Seat(
                seatId = idx,
                roomId = 10L,
                seatRow = if (idx <= 5) "A" else "B",
                seatNumber = idx.toInt(),
                seatType = if (idx == 2L) "VIP" else "NORMAL"
            )
        }

    private fun createViewModel(repo: FakeSeatRepository): SeatViewModel = SeatViewModel(
        getSeatsUseCase = GetSeatsUseCase(repo),
        holdSeatsUseCase = HoldSeatsUseCase(repo),
        releaseSeatsUseCase = ReleaseSeatsUseCase(repo),
        enableRealtimeListener = false
    )

    @Test
    fun loadSeats_groupsByRowAndHandlesError() = runTest(testDispatcher) {
        val repo = FakeSeatRepository().apply {
            seatsResult = Resource.Success(createSampleSeats())
        }
        val vm = createViewModel(repo)
        vm.loadSeats(showtimeId = 100L, basePrice = 85000.0)
        runCurrent()

        assertEquals(setOf("A", "B"), vm.uiState.value.seatsByRow.keys)
        assertEquals(5, vm.uiState.value.seatsByRow["A"]?.size)
        assertNull(vm.uiState.value.errorMessage)

        val errRepo = FakeSeatRepository().apply {
            seatsResult = Resource.Error("Suất chiếu đã bắt đầu hoặc đã qua giờ chiếu, không thể đặt vé.")
        }
        val errVm = createViewModel(errRepo)
        errVm.loadSeats(showtimeId = 101L, basePrice = 85000.0)
        runCurrent()
        assertTrue(errVm.uiState.value.errorMessage?.contains("Suất chiếu đã bắt đầu") == true)
    }

    @Test
    fun onSeatClick_selectsNormalAndVip_enforcesMaxEight_andReleasesAll() = runTest(testDispatcher) {
        val seats = createSampleSeats()
        val repo = FakeSeatRepository().apply {
            seatsResult = Resource.Success(seats)
        }
        val vm = createViewModel(repo)
        vm.loadSeats(showtimeId = 100L, basePrice = 85000.0)
        runCurrent()

        vm.onSeatClick(seats[0]) // NORMAL 85,000
        vm.onSeatClick(seats[1]) // VIP 105,000
        runCurrent()

        assertEquals(setOf(1L, 2L), vm.uiState.value.selectedSeatIds)
        assertEquals(190000.0, vm.uiState.value.totalPrice, 0.01)

        // Deselect seat 1
        vm.onSeatClick(seats[0])
        runCurrent()
        assertEquals(setOf(2L), vm.uiState.value.selectedSeatIds)
        assertEquals(105000.0, vm.uiState.value.totalPrice, 0.01)
        assertTrue(repo.releaseCalls.any { it.second == listOf(1L) })

        // Fill up to 8 seats total and try selecting 9th
        listOf(0, 2, 3, 4, 5, 6, 7).forEach { idx ->
            vm.onSeatClick(seats[idx])
            runCurrent()
        }
        assertEquals(8, vm.uiState.value.selectedSeatIds.size)

        vm.onSeatClick(seats[8])
        assertEquals("Chỉ được chọn tối đa 8 ghế", vm.uiState.value.errorMessage)
        assertEquals(8, vm.uiState.value.selectedSeatIds.size)

        var completed = false
        vm.releaseAllSelectedSeats { completed = true }
        runCurrent()
        assertTrue(completed)
        assertTrue(vm.uiState.value.selectedSeatIds.isEmpty())
        assertEquals(0.0, vm.uiState.value.totalPrice, 0.01)
    }

    @Test
    fun onSeatClick_whenHoldFails_rollsBackSelectionAndRecalculatesTotal() = runTest(testDispatcher) {
        val seats = createSampleSeats()
        val repo = FakeSeatRepository().apply {
            seatsResult = Resource.Success(seats)
            holdResult = { ids ->
                if (ids.contains(2L)) Resource.Error("Suất chiếu đã bắt đầu, không thể giữ ghế")
                else Resource.Success(SeatHoldResponseDto(showtimeId = 100L, heldSeatIds = ids))
            }
        }
        val vm = createViewModel(repo)
        vm.loadSeats(showtimeId = 100L, basePrice = 85000.0)
        runCurrent()

        vm.onSeatClick(seats[0]) // succeeds: 85,000
        runCurrent()
        assertEquals(85000.0, vm.uiState.value.totalPrice, 0.01)

        vm.onSeatClick(seats[1]) // fails: rolled back
        runCurrent()

        assertFalse(vm.uiState.value.selectedSeatIds.contains(2L))
        assertEquals(setOf(1L), vm.uiState.value.selectedSeatIds)
        assertEquals(85000.0, vm.uiState.value.totalPrice, 0.01)
        assertEquals("Suất chiếu đã bắt đầu, không thể giữ ghế", vm.uiState.value.errorMessage)

        vm.clearError()
        assertNull(vm.uiState.value.errorMessage)

        vm.releaseAllSelectedSeats()
        runCurrent()
    }
}
