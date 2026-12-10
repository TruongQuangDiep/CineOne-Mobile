package com.example.cineone.ui.ticket

import com.example.cineone.core.common.Resource
import com.example.cineone.domain.model.Ticket
import com.example.cineone.domain.model.TicketDetail
import com.example.cineone.domain.repository.TicketRepository
import com.example.cineone.domain.usecase.GetTicketsUseCase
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

private class FakeTicketRepository : TicketRepository {
    var upcomingResult: Resource<List<Ticket>> = Resource.Success(emptyList())
    var historyResult: Resource<List<Ticket>> = Resource.Success(emptyList())
    var detailResult: Resource<TicketDetail> = Resource.Error("Not found")

    override fun getMyTickets(tab: String): Flow<Resource<List<Ticket>>> =
        flowOf(if (tab.equals("HISTORY", ignoreCase = true)) historyResult else upcomingResult)

    override fun getTicketDetail(ticketId: Long): Flow<Resource<TicketDetail>> =
        flowOf(detailResult)
}

@OptIn(ExperimentalCoroutinesApi::class)
class TicketViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun ticket(id: Long, date: String, time: String) = Ticket(
        ticketId = id,
        ticketCode = "TK-$id",
        movieTitle = "Movie $id",
        cinemaName = "CGV",
        roomName = "P1",
        showDate = date,
        showTime = time,
        seatCodes = "A1"
    )

    @Test
    fun init_loadsUpcomingTickets_andHistorySortsNewestFirstWithMultipleFormats() = runTest(testDispatcher) {
        val repo = FakeTicketRepository().apply {
            upcomingResult = Resource.Success(listOf(ticket(1L, "12/12/2026", "20:00")))
            historyResult = Resource.Success(
                listOf(
                    ticket(10L, "01/12/2026", "18:00"),
                    ticket(11L, "2026-12-05", "19:30:00"),
                    ticket(12L, "05-12-2026", "19:30"),
                    ticket(13L, "invalid", "")
                )
            )
        }
        val vm = TicketViewModel(GetTicketsUseCase(repo), repo)
        runCurrent()

        assertEquals("UPCOMING", vm.uiState.value.currentTab)
        assertEquals(listOf(1L), vm.uiState.value.tickets.map { it.ticketId })

        vm.switchTab("HISTORY")
        runCurrent()

        assertEquals("HISTORY", vm.uiState.value.currentTab)
        // 05/12 19:30 id=12 before id=11 (tie-breaker by ticketId desc), then 01/12, then invalid (LocalDateTime.MIN)
        assertEquals(listOf(12L, 11L, 10L, 13L), vm.uiState.value.tickets.map { it.ticketId })
    }

    @Test
    fun getTicketDetail_setsDetailOnSuccessAndErrorOnFailure() = runTest(testDispatcher) {
        val detail = TicketDetail(
            ticketId = 5L,
            ticketCode = "TK-5",
            movieTitle = "Mai",
            cinemaName = "CGV Vivo",
            roomName = "P1",
            showDateTime = "21:30 - 10/12/2026",
            seatCodes = "A1",
            totalAmount = 85000.0,
            qrCheckInCode = "QR-5"
        )
        val repo = FakeTicketRepository().apply {
            detailResult = Resource.Success(detail)
        }
        val vm = TicketViewModel(GetTicketsUseCase(repo), repo)
        runCurrent()

        vm.getTicketDetail(5L)
        runCurrent()
        assertEquals("QR-5", vm.uiState.value.selectedTicketDetail?.qrCheckInCode)
        assertNull(vm.uiState.value.errorMessage)

        repo.detailResult = Resource.Error("Không tìm thấy vé")
        vm.getTicketDetail(999L)
        runCurrent()
        assertEquals("Không tìm thấy vé", vm.uiState.value.errorMessage)
    }
}
