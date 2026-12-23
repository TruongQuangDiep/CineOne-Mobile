package com.example.cineone.ui.booking

import com.example.cineone.core.common.Resource
import com.example.cineone.data.dto.ApiResponseDto
import com.example.cineone.domain.model.Booking
import com.example.cineone.domain.model.Voucher
import com.example.cineone.domain.repository.BookingRepository
import com.example.cineone.domain.repository.VoucherRepository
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

private class FakeBookingRepo : BookingRepository {
    var createResult: Resource<Booking> = Resource.Success(
        Booking(bookingId = 99L, bookingCode = "CNE99", totalAmount = 190000L, finalAmount = 190000L)
    )
    var lastCallArgs: Map<String, Any?>? = null

    override fun createBooking(
        showtimeId: Long,
        seatIds: List<Long>,
        subtotal: Long,
        discountAmount: Long,
        totalAmount: Long,
        voucherCode: String?,
        foodCart: Map<Long, Int>
    ): Flow<Resource<Booking>> {
        lastCallArgs = mapOf(
            "showtimeId" to showtimeId,
            "seatIds" to seatIds,
            "subtotal" to subtotal,
            "discountAmount" to discountAmount,
            "totalAmount" to totalAmount,
            "voucherCode" to voucherCode,
            "foodCart" to foodCart
        )
        return flowOf(createResult)
    }
}

private class FakeBookingVoucherRepo(
    private val vouchers: List<Voucher> = emptyList(),
    var applyHandler: (String, Long) -> Resource<Long> = { _, _ -> Resource.Success(20000L) }
) : VoucherRepository {
    override fun getMyVouchers(tab: String): Flow<Resource<List<Voucher>>> =
        flowOf(Resource.Success(vouchers))

    override fun applyVoucher(code: String, subtotal: Long): Flow<Resource<Long>> =
        flowOf(applyHandler(code, subtotal))
}

@OptIn(ExperimentalCoroutinesApi::class)
class BookingViewModelTest {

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
    fun phoneOtp_requiresExactlySixAsciiDigits() {
        assertTrue(isValidPhoneOtp("012345"))
        for (value in listOf("", "1234", "12345", "1234567", "12345a", "12 345", "１２３４５６")) {
            assertFalse(value, isValidPhoneOtp(value))
        }
    }

    @Test
    fun onlyPhoneVerificationErrorReopensOtpAndNeverNavigatesToPayment() = runTest(testDispatcher) {
        val repo = FakeBookingRepo()
        val vm = BookingViewModel(repo, FakeBookingVoucherRepo(), selectedSeatIdsProvider = { listOf(1L) })
        repo.createResult = ApiResponseDto<Unit>(
            success = false, status = 403, errorCode = "PHONE_VERIFICATION_REQUIRED", message = "Xác thực SĐT"
        ).toError("Lỗi")
        vm.confirmBooking { error("Chưa xác thực") }
        runCurrent()
        assertTrue(vm.uiState.value.requiresPhoneVerification)
        assertEquals("Xác thực SĐT", vm.uiState.value.errorMessage)
        assertNull(vm.uiState.value.createdBooking)
        vm.clearError()
        repo.createResult = Resource.Error("Không có quyền", status = 403)
        vm.confirmBooking { error("Không có quyền") }
        runCurrent()
        assertTrue(!vm.uiState.value.requiresPhoneVerification)
    }

    @Test
    fun initData_autoAppliesSavedVoucher_andRemoveVoucherClearsDiscount() = runTest(testDispatcher) {
        val sampleVoucher = Voucher(voucherId = 1L, code = "GIAM20K", title = "Giảm 20k", discountAmount = 20000L)
        var cleared = false
        val vm = BookingViewModel(
            bookingRepository = FakeBookingRepo(),
            voucherRepository = FakeBookingVoucherRepo(listOf(sampleVoucher)),
            savedVoucherCodeProvider = { "giam20k" },
            clearSavedVoucherCode = { cleared = true },
            selectedSeatIdsProvider = { listOf(10L, 11L) }
        )

        vm.initData(
            showtimeId = 55L,
            movieTitle = "Mai",
            cinemaName = "CGV Vivo",
            startTime = "2026-12-10T21:30:00",
            seatNames = "A1, A2",
            seatPrice = 170000L,
            foodPrice = 79000L,
            foodSummary = "1x Combo Solo",
            foodCart = mapOf(1L to 1)
        )
        runCurrent()

        assertTrue(cleared)
        assertEquals(249000L, vm.uiState.value.subtotal)
        assertEquals("GIAM20K", vm.uiState.value.appliedVoucherCode)
        assertEquals(20000L, vm.uiState.value.discountAmount)
        assertEquals(229000L, vm.uiState.value.finalAmount)

        vm.removeVoucher()
        assertNull(vm.uiState.value.appliedVoucherCode)
        assertEquals(0L, vm.uiState.value.discountAmount)
        assertEquals(249000L, vm.uiState.value.finalAmount)
    }

    @Test
    fun applyVoucher_handlesInvalidCodeAndClampsFinalAmountAtZero() = runTest(testDispatcher) {
        val voucherRepo = FakeBookingVoucherRepo().apply {
            applyHandler = { code, _ ->
                if (code == "FREEALL") Resource.Success(500000L)
                else Resource.Error("Mã voucher không hợp lệ")
            }
        }
        val vm = BookingViewModel(
            bookingRepository = FakeBookingRepo(),
            voucherRepository = voucherRepo,
            savedVoucherCodeProvider = { null },
            clearSavedVoucherCode = {},
            selectedSeatIdsProvider = { listOf(1L) }
        )

        vm.initData(55L, "Mai", "CGV", "2026-12-10T21:30:00", "A1", 85000L, 0L, "", emptyMap())
        runCurrent()

        vm.applyVoucher("bad")
        runCurrent()
        assertEquals("Mã voucher không hợp lệ", vm.uiState.value.voucherMessage)
        assertEquals(0L, vm.uiState.value.discountAmount)

        vm.applyVoucher("freeall")
        runCurrent()
        assertEquals("FREEALL", vm.uiState.value.appliedVoucherCode)
        assertEquals(0L, vm.uiState.value.finalAmount)
    }

    @Test
    fun confirmBooking_forwardsSeatIdsAndHandlesSuccessAndFailure() = runTest(testDispatcher) {
        val bookingRepo = FakeBookingRepo()
        val vm = BookingViewModel(
            bookingRepository = bookingRepo,
            voucherRepository = FakeBookingVoucherRepo(),
            savedVoucherCodeProvider = { null },
            clearSavedVoucherCode = {},
            selectedSeatIdsProvider = { listOf(10L, 11L) }
        )

        vm.initData(55L, "Mai", "CGV", "2026-12-10T21:30:00", "A1, A2", 170000L, 20000L, "1x Bắp", mapOf(3L to 1))
        runCurrent()

        var created: Booking? = null
        vm.confirmBooking { created = it }
        runCurrent()

        assertEquals(99L, created?.bookingId)
        assertEquals(listOf(10L, 11L), bookingRepo.lastCallArgs?.get("seatIds"))
        assertEquals(190000L, bookingRepo.lastCallArgs?.get("subtotal"))

        bookingRepo.createResult = Resource.Error("Suất chiếu đã bắt đầu hoặc đã qua giờ chiếu, không thể đặt vé.")
        vm.confirmBooking {}
        runCurrent()
        assertEquals("Suất chiếu đã bắt đầu hoặc đã qua giờ chiếu, không thể đặt vé.", vm.uiState.value.errorMessage)
    }
}
