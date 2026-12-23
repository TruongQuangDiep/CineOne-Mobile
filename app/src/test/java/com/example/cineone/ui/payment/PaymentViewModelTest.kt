package com.example.cineone.ui.payment

import com.example.cineone.core.common.Resource
import com.example.cineone.data.dto.payment.PaymentLinkResponseDto
import com.example.cineone.data.dto.payment.PaymentStatusDto
import com.example.cineone.domain.repository.PaymentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakePaymentRepository : PaymentRepository {
    var linkError: Resource.Error? = null
    var statusError: Resource.Error? = null
    var cancelError: Resource.Error? = null
    var cancelDelayMillis = 0L
    var statusCalls = 0
    var linkResponse: PaymentLinkResponseDto = PaymentLinkResponseDto()
    var statusResponse: PaymentStatusDto = PaymentStatusDto()
    val cancelCalls = mutableListOf<Pair<Long, Boolean>>()

    override fun createPaymentLink(bookingId: Long): Flow<Resource<PaymentLinkResponseDto>> =
        flowOf(linkError ?: Resource.Success(linkResponse))

    override fun getPaymentStatus(bookingId: Long): Flow<Resource<PaymentStatusDto>> {
        statusCalls++
        return flowOf(statusError ?: Resource.Success(statusResponse))
    }

    override fun cancelPayment(bookingId: Long, expired: Boolean): Flow<Resource<Unit>> {
        cancelCalls.add(bookingId to expired)
        return flow {
            delay(cancelDelayMillis)
            emit(cancelError ?: Resource.Success(Unit))
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PaymentViewModelTest {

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
    fun rejectedLink_manualStatusClosesExpiredAndCancelledBookingsWithoutRetry() = runTest(testDispatcher) {
        for (status in listOf("EXPIRED", "CANCELLED")) {
            val repo = FakePaymentRepository().apply {
                linkError = Resource.Error("Không thể tạo link", status = 400)
                statusResponse = PaymentStatusDto(status = status)
            }
            val vm = PaymentViewModel(repo)
            vm.initPayment(10L, "CNE10", 85000L, "Mai")
            runCurrent()
            val state = vm.uiState.value
            assertTrue(state.isClosed)
            assertEquals(status == "EXPIRED", state.isExpired)
            assertEquals(status == "CANCELLED", state.isCancelled)
            assertEquals(0, state.remainingSeconds)
            assertEquals(null, state.errorMessage)
            assertFalse(state.isLoading)
            vm.initPayment(10L, "CNE10", 85000L, "Mai")
            advanceTimeBy(610_000L)
            assertEquals(1, repo.statusCalls)
            assertTrue(repo.cancelCalls.isEmpty())
        }
    }

    @Test
    fun manualCheck_closesActivePaymentAndStopsPollingAndExpiry() = runTest(testDispatcher) {
        val repo = FakePaymentRepository().apply {
            linkResponse = PaymentLinkResponseDto(qrCode = "qr", checkoutUrl = "url", remainingSeconds = 5)
            statusResponse = PaymentStatusDto(bookingStatus = "CANCELLED")
        }
        val vm = PaymentViewModel(repo)
        vm.initPayment(10L, "CNE10", 85000L, "Mai")
        runCurrent()
        var message = ""
        vm.checkStatusManually { paid, text ->
            assertFalse(paid)
            message = text
        }
        advanceTimeBy(10_000L)
        assertEquals("Giao dịch đã bị hủy.", message)
        assertTrue(vm.uiState.value.isCancelled)
        assertEquals("", vm.uiState.value.qrCode)
        assertEquals("", vm.uiState.value.checkoutUrl)
        assertEquals(1, repo.statusCalls)
        assertTrue(repo.cancelCalls.isEmpty())
    }

    @Test
    fun manualCheck_recognizesSuccessAndPreservesTicketDetails() = runTest(testDispatcher) {
        val repo = FakePaymentRepository().apply {
            statusResponse = PaymentStatusDto(status = "SUCCESS", roomName = "P1")
        }
        val vm = PaymentViewModel(repo)
        vm.initPayment(10L, "CNE10", 85000L, "Mai")
        runCurrent()
        vm.checkStatusManually()
        advanceTimeBy(10_000L)
        assertTrue(vm.uiState.value.isPaid)
        assertEquals("P1", vm.uiState.value.roomName)
        assertEquals("Mai", vm.uiState.value.movieTitle)
        assertEquals(1, repo.statusCalls)
    }

    @Test
    fun paymentReceivedDuringCancelOrTimeout_showsPaidInsteadOfCancellation() = runTest(testDispatcher) {
        for (expired in listOf(false, true)) {
            val repo = FakePaymentRepository().apply {
                linkResponse = PaymentLinkResponseDto(qrCode = "qr", remainingSeconds = 1)
                cancelError = Resource.Error("Đã thanh toán", status = 400, errorCode = "PAYMENT_ALREADY_PAID")
            }
            val vm = PaymentViewModel(repo)
            vm.initPayment(10L, "CNE10", 85000L, "Mai")
            runCurrent()
            if (!expired) vm.cancelPayment { error("Không được báo hủy thành công") }
            advanceTimeBy(5_000L)
            assertEquals(listOf(10L to expired), repo.cancelCalls)
            assertTrue(vm.uiState.value.isPaid)
            assertFalse(vm.uiState.value.isClosed)
            assertFalse(vm.uiState.value.isCancelling)
            assertEquals(0, repo.statusCalls)
        }
    }

    @Test
    fun deniedLink_neverPollsOrAutoCancels() = runTest(testDispatcher) {
        val repo = FakePaymentRepository().apply {
            linkError = Resource.Error("Không có quyền", status = 403)
        }
        val vm = PaymentViewModel(repo)
        vm.initPayment(10L, "CNE10", 85000L, "Mai")
        advanceTimeBy(610_000L)
        vm.checkStatusManually()
        vm.cancelPayment { error("Không thể hủy đơn của người khác") }
        runCurrent()
        assertEquals(403, vm.uiState.value.accessError?.status)
        assertFalse(vm.uiState.value.isLoading)
        assertEquals(0, repo.statusCalls)
        assertTrue(repo.cancelCalls.isEmpty())
    }

    @Test
    fun phoneVerificationRequired_stopsPollingButOwnerCanCancel() = runTest(testDispatcher) {
        val repo = FakePaymentRepository().apply {
            linkError = Resource.Error("Xác thực SĐT", status = 403, errorCode = "PHONE_VERIFICATION_REQUIRED")
        }
        val vm = PaymentViewModel(repo)
        vm.initPayment(10L, "CNE10", 85000L, "Mai")
        advanceTimeBy(5_000L)
        assertTrue(vm.uiState.value.accessError?.requiresPhoneVerification == true)
        assertEquals(0, repo.statusCalls)
        var cancelled = false
        vm.cancelPayment { cancelled = true }
        runCurrent()
        assertTrue(cancelled)
    }

    @Test
    fun unauthorizedPoll_clearsQrAndStopsCountdown() = runTest(testDispatcher) {
        val repo = FakePaymentRepository().apply {
            linkResponse = PaymentLinkResponseDto(qrCode = "qr", checkoutUrl = "url", remainingSeconds = 10)
            statusError = Resource.Error("Hết phiên", status = 401)
        }
        val vm = PaymentViewModel(repo)
        vm.initPayment(10L, "CNE10", 85000L, "Mai")
        advanceTimeBy(20_000L)
        assertEquals(1, repo.statusCalls)
        assertTrue(repo.cancelCalls.isEmpty())
        val state = vm.uiState.value
        assertEquals(401, state.accessError?.status)
        assertEquals("", state.qrCode)
        assertEquals("", state.checkoutUrl)
        assertFalse(state.isExpired)
    }

    @Test
    fun forbiddenCancel_doesNotReportSuccessOrContinuePolling() = runTest(testDispatcher) {
        val repo = FakePaymentRepository().apply {
            cancelError = Resource.Error("Không có quyền", status = 403)
        }
        val vm = PaymentViewModel(repo)
        vm.initPayment(10L, "CNE10", 85000L, "Mai")
        runCurrent()
        vm.cancelPayment { error("Không được thông báo thành công") }
        advanceTimeBy(10_000L)
        assertEquals(403, vm.uiState.value.accessError?.status)
        assertFalse(vm.uiState.value.isCancelling)
        assertEquals(0, repo.statusCalls)
    }

    @Test
    fun pendingCancellation_doesNotSendAnotherRequestWhenCountdownEnds() = runTest(testDispatcher) {
        val repo = FakePaymentRepository().apply {
            linkResponse = PaymentLinkResponseDto(qrCode = "qr", remainingSeconds = 1)
            cancelDelayMillis = 1500
        }
        val vm = PaymentViewModel(repo)
        vm.initPayment(10L, "CNE10", 85000L, "Mai")
        runCurrent()
        var completed = 0
        vm.cancelPayment { completed++ }
        vm.cancelPayment { completed++ }
        advanceTimeBy(2_000L)
        assertEquals(listOf(10L to false), repo.cancelCalls)
        assertEquals(1, completed)
        assertFalse(vm.uiState.value.isExpired)
    }

    @Test
    fun transientCancelError_keepsCheckingAndAllowsRetry() = runTest(testDispatcher) {
        val repo = FakePaymentRepository().apply { cancelError = Resource.Error("Mất kết nối") }
        val vm = PaymentViewModel(repo)
        vm.initPayment(10L, "CNE10", 85000L, "Mai")
        runCurrent()
        var cancelled = false
        vm.cancelPayment { cancelled = true }
        advanceTimeBy(2_100L)
        assertFalse(cancelled)
        assertEquals(1, repo.statusCalls)
        assertEquals("Mất kết nối", vm.uiState.value.cancelError)
        repo.cancelError = null
        vm.cancelPayment { cancelled = true }
        runCurrent()
        assertTrue(cancelled)
    }

    @Test
    fun initPayment_loadsQrAndRemainingSeconds_andManualCancelCallsExpiredFalse() = runTest(testDispatcher) {
        val repo = FakePaymentRepository().apply {
            linkResponse = PaymentLinkResponseDto(
                orderCode = 123456L,
                checkoutUrl = "https://pay.payos.vn/web/123",
                qrCode = "vietqr-sample",
                status = "PENDING",
                remainingSeconds = 420L
            )
        }
        val viewModel = PaymentViewModel(repo)

        viewModel.initPayment(bookingId = 10L, bookingCode = "CNE10", amount = 85000L, movieTitle = "Deadpool")
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals("vietqr-sample", state.qrCode)
        assertEquals(420, state.remainingSeconds)
        assertFalse(state.isExpired)

        var finished = false
        viewModel.cancelPayment { finished = true }
        runCurrent()

        assertTrue(finished)
        assertEquals(listOf(10L to false), repo.cancelCalls)
    }

    @Test
    fun countdownExpires_marksExpiredAndNotifiesBackendWithExpiredTrue() = runTest(testDispatcher) {
        val repo = FakePaymentRepository().apply {
            linkResponse = PaymentLinkResponseDto(
                orderCode = 999L,
                qrCode = "vietqr-2s",
                status = "PENDING",
                remainingSeconds = 2L
            )
            statusResponse = PaymentStatusDto(bookingId = 20L, bookingStatus = "HELD", status = "PENDING")
        }
        val viewModel = PaymentViewModel(repo)

        viewModel.initPayment(bookingId = 20L, bookingCode = "CNE20", amount = 50000L, movieTitle = "Test")
        runCurrent()

        // Tua thời gian 2.5 giây để hết countdown 2 giây
        advanceTimeBy(2_500L)
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals(0, state.remainingSeconds)
        assertTrue(state.isExpired)
        assertEquals(listOf(20L to true), repo.cancelCalls)
    }

    @Test
    fun pollingReceivesExpired_stopsTimerAndMarksExpired() = runTest(testDispatcher) {
        val repo = FakePaymentRepository().apply {
            linkResponse = PaymentLinkResponseDto(
                orderCode = 888L,
                qrCode = "vietqr-600s",
                status = "PENDING",
                remainingSeconds = 600L
            )
            statusResponse = PaymentStatusDto(
                bookingId = 30L,
                bookingStatus = "EXPIRED",
                isPaid = false,
                status = "EXPIRED"
            )
        }
        val viewModel = PaymentViewModel(repo)

        viewModel.initPayment(bookingId = 30L, bookingCode = "CNE30", amount = 75000L, movieTitle = "Test")
        runCurrent()

        // Tua 2.1 giây để polling gọi getPaymentStatus
        advanceTimeBy(2_100L)
        runCurrent()

        val state = viewModel.uiState.value
        assertTrue(state.isExpired)
        assertEquals(0, state.remainingSeconds)
    }

    @Test
    fun pollingReceivesPaid_populatesRealTicketDetailsAndPreservesFallback() = runTest(testDispatcher) {
        val repo = FakePaymentRepository().apply {
            linkResponse = PaymentLinkResponseDto(
                orderCode = 777L,
                qrCode = "vietqr-paid",
                status = "PENDING",
                remainingSeconds = 600L
            )
            statusResponse = PaymentStatusDto(
                bookingId = 40L,
                bookingCode = "CNE40",
                bookingStatus = "CONFIRMED",
                isPaid = true,
                status = "SUCCESS",
                movieTitle = "Deadpool và Wolverine",
                cinemaName = "Beta Quang Trung",
                roomName = "Room 01",
                showtimeStart = "19:00 - 11/12/2026",
                seatCodes = "F6"
            )
        }
        val viewModel = PaymentViewModel(repo)

        viewModel.initPayment(
            bookingId = 40L,
            bookingCode = "CNE40",
            amount = 95000L,
            movieTitle = "Deadpool",
            cinemaName = "Beta Fallback",
            startTime = "2026-12-11T19:00:00",
            seatNames = "F6"
        )
        runCurrent()

        advanceTimeBy(2_100L)
        runCurrent()

        val state = viewModel.uiState.value
        assertTrue(state.isPaid)
        assertEquals("Deadpool và Wolverine", state.movieTitle)
        assertEquals("Beta Quang Trung", state.cinemaName)
        assertEquals("Room 01", state.roomName)
        assertEquals("19:00 - 11/12/2026", state.startTime)
        assertEquals("F6", state.seatNames)
    }
}
