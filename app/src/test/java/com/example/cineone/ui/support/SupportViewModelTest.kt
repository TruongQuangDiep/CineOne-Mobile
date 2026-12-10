package com.example.cineone.ui.support

import com.example.cineone.core.common.Resource
import com.example.cineone.domain.model.FaqItem
import com.example.cineone.domain.model.SupportRequest
import com.example.cineone.domain.model.Ticket
import com.example.cineone.domain.model.TicketDetail
import com.example.cineone.domain.repository.SupportRepository
import com.example.cineone.domain.repository.TicketRepository
import com.example.cineone.domain.usecase.CreateSupportUseCase
import com.example.cineone.domain.usecase.GetFaqListUseCase
import com.example.cineone.domain.usecase.GetMySupportRequestsUseCase
import com.example.cineone.domain.usecase.GetTicketsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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

private class FakeSupportRepository : SupportRepository {
    var requestsResult: Resource<List<SupportRequest>> = Resource.Success(emptyList())
    var detailRequest: SupportRequest? = null
    var faqResult: Resource<List<FaqItem>> = Resource.Success(emptyList())
    var loadRequestsCount = 0
    val faqQueries = mutableListOf<Pair<String?, String?>>()
    var updateCalledId: Long? = null

    override fun createSupportRequest(
        type: String,
        category: String,
        content: String,
        bookingId: Long?,
        bookingCode: String?
    ): Flow<Resource<SupportRequest>> {
        val created = SupportRequest(
            requestId = 100L,
            type = type,
            category = category,
            content = content,
            bookingId = bookingId,
            bookingCode = bookingCode
        )
        val current = (requestsResult as? Resource.Success)?.data.orEmpty()
        requestsResult = Resource.Success(listOf(created) + current)
        return flowOf(Resource.Success(created))
    }

    override fun updateSupportRequest(
        id: Long,
        type: String,
        category: String,
        content: String,
        bookingId: Long?,
        bookingCode: String?
    ): Flow<Resource<SupportRequest>> {
        updateCalledId = id
        val updated = SupportRequest(
            requestId = id,
            type = type,
            category = category,
            content = content,
            bookingId = bookingId,
            bookingCode = bookingCode
        )
        val current = (requestsResult as? Resource.Success)?.data.orEmpty()
        requestsResult = Resource.Success(current.map { if (it.requestId == id) updated else it })
        return flowOf(Resource.Success(updated))
    }

    override fun deleteSupportRequest(id: Long): Flow<Resource<Boolean>> {
        val current = (requestsResult as? Resource.Success)?.data.orEmpty()
        requestsResult = Resource.Success(current.filterNot { it.requestId == id })
        return flowOf(Resource.Success(true))
    }

    override fun getMySupportRequests(): Flow<Resource<List<SupportRequest>>> {
        loadRequestsCount++
        return flowOf(requestsResult)
    }

    override fun getSupportDetail(id: Long): Flow<Resource<SupportRequest>> =
        flowOf(detailRequest?.let { Resource.Success(it) } ?: Resource.Error("Not found"))

    override fun getFaqList(category: String?, q: String?): Flow<Resource<List<FaqItem>>> {
        faqQueries.add(category to q)
        return flowOf(faqResult)
    }
}

private class FakeSupportTicketRepo : TicketRepository {
    override fun getMyTickets(tab: String): Flow<Resource<List<Ticket>>> =
        flowOf(Resource.Success(emptyList()))

    override fun getTicketDetail(ticketId: Long): Flow<Resource<TicketDetail>> =
        flowOf(Resource.Error("Unused"))
}

@OptIn(ExperimentalCoroutinesApi::class)
class SupportViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createVm(repo: FakeSupportRepository, loggedIn: Boolean): SupportViewModel =
        SupportViewModel(
            supportRepository = repo,
            createSupportUseCase = CreateSupportUseCase(repo),
            getMySupportRequestsUseCase = GetMySupportRequestsUseCase(repo),
            getFaqListUseCase = GetFaqListUseCase(repo),
            getTicketsUseCase = GetTicketsUseCase(FakeSupportTicketRepo()),
            isLoggedInProvider = { loggedIn }
        )

    @Test
    fun loggedOut_doesNotFetchRequests_andValidatesFormLength() = runTest(testDispatcher) {
        val repo = FakeSupportRepository()
        val vm = createVm(repo, loggedIn = false)
        runCurrent()

        vm.loadMyRequests()
        runCurrent()
        assertEquals(0, repo.loadRequestsCount)
        assertTrue(vm.uiState.value.myRequests.isEmpty())

        vm.setFormContent("")
        vm.submitSupportRequest()
        assertTrue(vm.uiState.value.submitErrorMessage?.contains("Vui lòng nhập nội dung") == true)

        vm.setFormContent("Ngắn")
        vm.submitSupportRequest()
        assertTrue(vm.uiState.value.submitErrorMessage?.contains("ít nhất 10 ký tự") == true)

        vm.setFormContent("x".repeat(1001))
        assertEquals("Ngắn", vm.uiState.value.formContent)
    }

    @Test
    fun createEditAndDeleteSupportRequest_updatesStateAndNormalizesLegacyCodes() = runTest(testDispatcher) {
        val existing = SupportRequest(
            requestId = 55L,
            type = "COMPLAINT",
            category = "PAYMENT",
            content = "Lỗi trừ tiền nhưng chưa nhận vé"
        )
        val repo = FakeSupportRepository().apply {
            requestsResult = Resource.Success(listOf(existing))
            detailRequest = existing
        }
        val vm = createVm(repo, loggedIn = true)
        runCurrent()

        vm.loadMyRequests()
        runCurrent()
        assertEquals(1, vm.uiState.value.myRequests.size)

        // Create new request
        vm.setFormContent("Cần hỗ trợ đổi suất chiếu ngày mai")
        vm.submitSupportRequest()
        runCurrent()
        assertTrue(vm.uiState.value.submitSuccess)
        assertEquals(2, vm.uiState.value.myRequests.size)
        assertEquals(100L, vm.uiState.value.myRequests.first().requestId)

        // Edit existing request
        vm.loadRequestForEdit(55L)
        runCurrent()
        assertEquals("KHIẾU NẠI", vm.uiState.value.formType)
        assertEquals("THANH TOÁN", vm.uiState.value.formCategory)

        vm.setFormContent("Nội dung cập nhật chi tiết hơn 10 ký tự")
        vm.submitSupportRequest()
        runCurrent()
        assertEquals(55L, repo.updateCalledId)

        // Delete request
        vm.selectRequestDetail(existing)
        runCurrent()
        var deleted = false
        vm.deleteSupportRequest(55L, onSuccess = { deleted = true })
        runCurrent()
        assertTrue(deleted)
        assertFalse(vm.uiState.value.myRequests.any { it.requestId == 55L })
        assertNull(vm.uiState.value.selectedRequestDetail)
    }

    @Test
    fun faqChipAndDebouncedSearch_queriesServerWithExpectedParams() = runTest(testDispatcher) {
        val repo = FakeSupportRepository().apply {
            faqResult = Resource.Success(listOf(FaqItem(1L, "Hoàn vé", "Chi tiết", "CHÍNH SÁCH")))
        }
        val vm = createVm(repo, loggedIn = false)
        runCurrent()

        vm.onFaqChipSelected(FaqFilterChip.POLICY)
        runCurrent()
        assertEquals("CHÍNH SÁCH" to null, repo.faqQueries.last())

        vm.onFaqSearchQueryChange("  hoàn vé ")
        advanceTimeBy(300L)
        runCurrent()
        assertEquals("CHÍNH SÁCH" to "hoàn vé", repo.faqQueries.last())
        assertEquals(1, vm.uiState.value.faqItems.size)
    }
}
