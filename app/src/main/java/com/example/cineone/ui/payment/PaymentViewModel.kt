package com.example.cineone.ui.payment

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.cineone.CineOneApp
import com.example.cineone.core.common.Resource
import com.example.cineone.data.dto.payment.PaymentStatusDto
import com.example.cineone.domain.repository.PaymentRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PaymentUiState(
    val isLoading: Boolean = false,
    val isCancelling: Boolean = false,
    val bookingId: Long = 0L,
    val bookingCode: String = "",
    val amount: Long = 0L,
    val movieTitle: String = "",
    val cinemaName: String = "",
    val roomName: String = "",
    val startTime: String = "",
    val seatNames: String = "",
    val qrCode: String = "",
    val checkoutUrl: String = "",
    val remainingSeconds: Int = 600, // 10 phút giữ ghế
    val isExpired: Boolean = false,
    val isCancelled: Boolean = false,
    val isPaid: Boolean = false,
    val accessError: Resource.Error? = null,
    val cancelError: String? = null,
    val errorMessage: String? = null
) {
    val isClosed: Boolean get() = isExpired || isCancelled
}

class PaymentViewModel(
    private val paymentRepository: PaymentRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PaymentUiState())
    val uiState: StateFlow<PaymentUiState> = _uiState.asStateFlow()

    private var countdownJob: Job? = null
    private var pollingJob: Job? = null
    private var linkJob: Job? = null
    private var manualCheckJob: Job? = null

    private fun stopPaymentJobs() {
        linkJob?.cancel()
        countdownJob?.cancel()
        pollingJob?.cancel()
        manualCheckJob?.cancel()
    }

    private fun stopIfAccessDenied(error: Resource.Error): Boolean {
        if (error.status != 401 && error.status != 403 && error.status != 404) return false
        stopPaymentJobs()
        _uiState.value = _uiState.value.copy(
            isLoading = false, isCancelling = false, isExpired = false,
            qrCode = "", checkoutUrl = "", accessError = error, cancelError = null
        )
        return true
    }

    fun initPayment(
        bookingId: Long,
        bookingCode: String,
        amount: Long,
        movieTitle: String,
        cinemaName: String = "",
        startTime: String = "",
        seatNames: String = ""
    ) {
        val current = _uiState.value
        if (current.bookingId == bookingId && (current.qrCode.isNotBlank() || current.checkoutUrl.isNotBlank()
                    || current.accessError != null || current.isLoading || current.isClosed || current.isPaid
                    || current.isCancelling)) return
        stopPaymentJobs()
        _uiState.value = PaymentUiState(
            bookingId = bookingId,
            bookingCode = bookingCode,
            amount = amount,
            movieTitle = movieTitle,
            cinemaName = cinemaName,
            startTime = startTime,
            seatNames = seatNames,
            isLoading = true,
            errorMessage = null
        )

        loadPaymentLink(bookingId)
    }

    private fun loadPaymentLink(bookingId: Long) {
        linkJob = viewModelScope.launch {
            paymentRepository.createPaymentLink(bookingId).collect { res ->
                when (res) {
                    is Resource.Success -> {
                        val data = res.data
                        val serverRemaining = data?.remainingSeconds?.toInt() ?: 600
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            qrCode = data?.qrCode ?: "",
                            checkoutUrl = data?.checkoutUrl ?: "",
                            remainingSeconds = serverRemaining,
                            isExpired = serverRemaining <= 0
                        )
                        if (serverRemaining > 0) {
                            startCountdownTimer()
                            if (!_uiState.value.isCancelling) startPaymentStatusPolling(bookingId)
                        }
                    }
                    is Resource.Error -> {
                        if (stopIfAccessDenied(res)) return@collect
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            errorMessage = res.message
                        )
                        // Đơn đã trả tiền có thể không tạo được link mới khi mở lại màn hình.
                        if (res.status == 400 && !_uiState.value.isCancelling) checkStatusManually()
                    }
                    else -> {}
                }
            }
        }
    }

    private fun startCountdownTimer() {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            while (isActive && _uiState.value.remainingSeconds > 0 && !_uiState.value.isPaid) {
                delay(1000L)
                val newSeconds = _uiState.value.remainingSeconds - 1
                if (newSeconds <= 0) {
                    val cancelling = _uiState.value.isCancelling
                    _uiState.value = _uiState.value.copy(remainingSeconds = 0, isExpired = !cancelling)
                    pollingJob?.cancel()
                    if (!cancelling) notifyPaymentExpired(_uiState.value.bookingId)
                    break
                } else {
                    _uiState.value = _uiState.value.copy(remainingSeconds = newSeconds)
                }
            }
        }
    }

    private fun notifyPaymentExpired(bookingId: Long) {
        if (bookingId <= 0L) return
        viewModelScope.launch {
            paymentRepository.cancelPayment(bookingId, expired = true).collect { res ->
                if (res is Resource.Error) handleCancelError(res)
            }
        }
    }

    private fun handleCancelError(error: Resource.Error): Boolean {
        if (error.errorCode == "PAYMENT_ALREADY_PAID") {
            applyPaymentStatus(PaymentStatusDto(isPaid = true))
            return true
        }
        return stopIfAccessDenied(error)
    }

    private fun applyPaymentStatus(data: PaymentStatusDto) {
        val current = _uiState.value
        val status = data.status.uppercase()
        val bookingStatus = data.bookingStatus.uppercase()
        val paid = data.isPaid || status == "PAID" || status == "SUCCESS" || bookingStatus == "CONFIRMED"
        val cancelled = status == "CANCELLED" || bookingStatus == "CANCELLED"
        val expired = status == "EXPIRED" || bookingStatus == "EXPIRED"
        if (!paid && !cancelled && !expired) return

        stopPaymentJobs()
        _uiState.value = current.copy(
            isLoading = false,
            isCancelling = false,
            isPaid = paid,
            isCancelled = !paid && cancelled,
            isExpired = !paid && !cancelled && expired,
            remainingSeconds = 0,
            qrCode = "",
            checkoutUrl = "",
            errorMessage = null,
            accessError = null,
            cancelError = null,
            movieTitle = data.movieTitle.ifBlank { current.movieTitle },
            cinemaName = data.cinemaName.ifBlank { current.cinemaName },
            roomName = data.roomName.ifBlank { current.roomName },
            startTime = data.showtimeStart.ifBlank { current.startTime },
            seatNames = data.seatCodes.ifBlank { current.seatNames }
        )
    }

    private fun startPaymentStatusPolling(bookingId: Long) {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive && !_uiState.value.isPaid && !_uiState.value.isClosed) {
                delay(2000L)
                paymentRepository.getPaymentStatus(bookingId).collect { res ->
                    when (res) {
                        is Resource.Success -> applyPaymentStatus(res.data)
                        is Resource.Error -> stopIfAccessDenied(res)
                        Resource.Loading -> Unit
                    }
                }
            }
        }
    }

    fun checkStatusManually(onResult: ((Boolean, String) -> Unit)? = null) {
        _uiState.value.accessError?.let {
            onResult?.invoke(false, it.message)
            return
        }
        val bookingId = _uiState.value.bookingId
        if (bookingId <= 0) {
            onResult?.invoke(false, "Không tìm thấy thông tin đơn hàng")
            return
        }
        manualCheckJob?.cancel()
        manualCheckJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            paymentRepository.getPaymentStatus(bookingId).collect { res ->
                when (res) {
                    is Resource.Success -> {
                        _uiState.value = _uiState.value.copy(isLoading = false)
                        applyPaymentStatus(res.data)
                        val state = _uiState.value
                        val message = when {
                            state.isPaid -> "Thanh toán thành công"
                            state.isCancelled -> "Giao dịch đã bị hủy."
                            state.isExpired -> "Đã hết thời gian giữ ghế."
                            else -> "Hệ thống chưa nhận được tiền thanh toán. Vui lòng thử lại sau ít phút."
                        }
                        onResult?.invoke(state.isPaid, message)
                    }
                    is Resource.Error -> {
                        stopIfAccessDenied(res)
                        _uiState.value = _uiState.value.copy(isLoading = false)
                        onResult?.invoke(false, res.message ?: "Chưa nhận được giao dịch")
                    }
                    else -> {
                        _uiState.value = _uiState.value.copy(isLoading = false)
                    }
                }
            }
        }
    }

    fun cancelPayment(onFinished: () -> Unit) {
        val state = _uiState.value
        val bookingId = state.bookingId
        if (bookingId <= 0L || state.isPaid || state.isClosed || state.isCancelling) return
        if (state.accessError != null && !state.accessError.requiresPhoneVerification) return
        _uiState.value = state.copy(isCancelling = true, cancelError = null, isLoading = linkJob?.isActive == true)
        pollingJob?.cancel()
        manualCheckJob?.cancel()
        viewModelScope.launch {
            paymentRepository.cancelPayment(bookingId, expired = false).collect { res ->
                when (res) {
                    is Resource.Success -> {
                        stopPaymentJobs()
                        _uiState.value = _uiState.value.copy(isCancelling = false)
                        onFinished()
                    }
                    is Resource.Error -> {
                        if (!handleCancelError(res)) {
                            val expired = _uiState.value.remainingSeconds <= 0
                            _uiState.value = _uiState.value.copy(
                                isCancelling = false, cancelError = res.message, isExpired = expired
                            )
                            if (!expired && countdownJob?.isActive == true) startPaymentStatusPolling(bookingId)
                        }
                    }
                    else -> {}
                }
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = CineOneApp.instance
                PaymentViewModel(
                    paymentRepository = app.repositoryModule.paymentRepository
                )
            }
        }
    }
}
