package com.example.cineone.ui.booking

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.cineone.CineOneApp
import com.example.cineone.core.common.Resource
import com.example.cineone.domain.model.Booking
import com.example.cineone.domain.model.Voucher
import com.example.cineone.domain.repository.BookingRepository
import com.example.cineone.domain.repository.VoucherRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal fun isValidPhoneOtp(code: String): Boolean = code.length == 6 && code.all { it in '0'..'9' }

data class BookingUiState(
    val isLoading: Boolean = false,
    val showtimeId: Long = 0L,
    val movieTitle: String = "",
    val cinemaName: String = "",
    val startTime: String = "",
    val seatNames: String = "",
    val seatPrice: Long = 0L,
    val foodPrice: Long = 0L,
    val foodSummary: String = "",
    val foodCart: Map<Long, Int> = emptyMap(),
    val availableVouchers: List<Voucher> = emptyList(),
    val selectedVoucher: Voucher? = null,
    val appliedVoucherCode: String? = null,
    val voucherCodeInput: String = "",
    val discountAmount: Long = 0L,
    val createdBooking: Booking? = null,
    val requiresPhoneVerification: Boolean = false,
    val errorMessage: String? = null,
    val voucherMessage: String? = null
) {
    val subtotal: Long get() = seatPrice + foodPrice
    val finalAmount: Long get() = (subtotal - discountAmount).coerceAtLeast(0L)
}

class BookingViewModel(
    private val bookingRepository: BookingRepository,
    private val voucherRepository: VoucherRepository,
    private val savedVoucherCodeProvider: () -> String? = {
        CineOneApp.instance
            .getSharedPreferences("cineone_session", Context.MODE_PRIVATE)
            .getString("selected_voucher_code", null)
    },
    private val clearSavedVoucherCode: () -> Unit = {
        CineOneApp.instance
            .getSharedPreferences("cineone_session", Context.MODE_PRIVATE)
            .edit()
            .remove("selected_voucher_code")
            .apply()
    },
    private val selectedSeatIdsProvider: () -> List<Long> = {
        val seatIdsString = CineOneApp.instance
            .getSharedPreferences("cineone_session", Context.MODE_PRIVATE)
            .getString("selected_seat_ids", "") ?: ""
        seatIdsString.split(",")
            .mapNotNull { it.trim().toLongOrNull() }
    }
) : ViewModel() {

    private val _uiState = MutableStateFlow(BookingUiState())
    val uiState: StateFlow<BookingUiState> = _uiState.asStateFlow()

    fun initData(
        showtimeId: Long,
        movieTitle: String,
        cinemaName: String,
        startTime: String,
        seatNames: String,
        seatPrice: Long,
        foodPrice: Long,
        foodSummary: String,
        foodCart: Map<Long, Int>
    ) {
        _uiState.value = _uiState.value.copy(
            showtimeId = showtimeId,
            movieTitle = movieTitle,
            cinemaName = cinemaName,
            startTime = startTime,
            seatNames = seatNames,
            seatPrice = seatPrice,
            foodPrice = foodPrice,
            foodSummary = foodSummary,
            foodCart = foodCart
        )
        loadVouchers()

        // Tự động nạp mã voucher nếu trước đó người dùng đã bấm "Sử dụng" từ Ví Voucher
        val savedVoucher = savedVoucherCodeProvider()

        if (!savedVoucher.isNullOrBlank()) {
            _uiState.value = _uiState.value.copy(voucherCodeInput = savedVoucher)
            applyVoucher(savedVoucher)
            // Xóa mã tạm sau khi đã tự động điền để không áp dụng cho các lần sau
            clearSavedVoucherCode()
        }
    }

    fun onVoucherCodeChanged(code: String) {
        _uiState.value = _uiState.value.copy(voucherCodeInput = code, voucherMessage = null)
    }

    private fun loadVouchers() {
        viewModelScope.launch {
            voucherRepository.getMyVouchers("AVAILABLE").collect { res ->
                if (res is Resource.Success) {
                    _uiState.value = _uiState.value.copy(availableVouchers = res.data ?: emptyList())
                }
            }
        }
    }

    fun applyVoucher(code: String) {
        if (code.isBlank()) return
        val currentSubtotal = _uiState.value.subtotal

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, voucherMessage = null)
            voucherRepository.applyVoucher(code.trim().uppercase(), currentSubtotal).collect { res ->
                when (res) {
                    is Resource.Success -> {
                        val discount = res.data ?: 0L
                        val matched = _uiState.value.availableVouchers.find { it.code.equals(code, true) }
                        val appliedCode = matched?.code ?: code.trim().uppercase()
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            voucherCodeInput = appliedCode, // <-- 1. Tự động điền mã voucher vào ô nhập
                            selectedVoucher = matched,
                            appliedVoucherCode = appliedCode,
                            discountAmount = discount,
                            voucherMessage = "Đã giảm ${String.format("%,d", discount)}đ",
                            errorMessage = null
                        )
                    }
                    is Resource.Error -> {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            errorMessage = null,
                            voucherMessage = res.message,
                            selectedVoucher = null,
                            appliedVoucherCode = null,
                            discountAmount = 0L
                        )
                    }
                    else -> {}
                }
            }
        }
    }

    fun removeVoucher() {
        _uiState.value = _uiState.value.copy(
            selectedVoucher = null,
            appliedVoucherCode = null,
            voucherCodeInput = "",
            discountAmount = 0L,
            voucherMessage = null
        )
    }

    fun confirmBooking(onSuccess: (Booking) -> Unit) {
        val state = _uiState.value
        val realSeatIds = selectedSeatIdsProvider()

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            bookingRepository.createBooking(
                showtimeId = state.showtimeId,
                seatIds = realSeatIds, // <-- GỬI SEAT IDS THẬT LÊN SERVER
                subtotal = state.subtotal,
                discountAmount = state.discountAmount,
                totalAmount = state.finalAmount,
                voucherCode = state.appliedVoucherCode,
                foodCart = state.foodCart
            ).collect { res ->
                when (res) {
                    is Resource.Success -> {
                        _uiState.value = _uiState.value.copy(isLoading = false, createdBooking = res.data)
                        res.data?.let { onSuccess(it) }
                    }
                    is Resource.Error -> {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            requiresPhoneVerification = res.requiresPhoneVerification,
                            errorMessage = res.message
                        )
                    }
                    else -> {}
                }
            }
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null, requiresPhoneVerification = false)
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = CineOneApp.instance
                BookingViewModel(
                    bookingRepository = app.repositoryModule.bookingRepository,
                    voucherRepository = app.repositoryModule.voucherRepository
                )
            }
        }
    }
}
