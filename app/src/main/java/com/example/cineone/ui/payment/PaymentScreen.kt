package com.example.cineone.ui.payment

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.cineone.core.auth.SessionManager
import com.example.cineone.navigation.Screen
import com.example.cineone.ui.common.QrCodeSkeleton
import com.example.cineone.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL
import java.net.URLEncoder
import java.text.DecimalFormat
import androidx.activity.compose.BackHandler
import android.widget.Toast

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentScreen(
    navController: NavController,
    bookingId: Long,
    bookingCode: String,
    amount: Long,
    movieTitle: String,
    cinemaName: String = "",
    startTime: String = "",
    seatNames: String = "",
    viewModel: PaymentViewModel = viewModel(factory = PaymentViewModel.Factory)
) {
    val uiState by viewModel.uiState.collectAsState()
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val currencyFormatter = remember { DecimalFormat("#,### đ") }
    var copiedText by remember { mutableStateOf<String?>(null) }
    var showCancelDialog by remember { mutableStateOf(false) }

    fun navigateBackToSeatSelection() {
        val poppedToSeat = navController.popBackStack(Screen.SeatSelection.route, inclusive = false)
        if (!poppedToSeat) {
            navController.popBackStack()
        }
    }
    fun cancelAndReturn() {
        viewModel.cancelPayment {
            showCancelDialog = false
            Toast.makeText(context, "Đã hủy giao dịch", Toast.LENGTH_SHORT).show()
            navigateBackToSeatSelection()
        }
    }

    val accessError = uiState.accessError
    if (accessError != null) {
        LaunchedEffect(accessError) {
            if (accessError.requiresPhoneVerification) SessionManager(context).invalidatePhoneVerification()
        }
        AlertDialog(
            onDismissRequest = { if (!uiState.isCancelling) navigateBackToSeatSelection() },
            containerColor = CineSurfaceCard,
            title = { Text("Không thể tiếp tục thanh toán", color = CineTextWhite) },
            text = {
                Column {
                    Text(accessError.message, color = CineTextWhite)
                    uiState.cancelError?.let { Text(it, color = CineError) }
                }
            },
            confirmButton = {
                TextButton(onClick = { navigateBackToSeatSelection() }, enabled = !uiState.isCancelling) {
                    Text("Quay lại")
                }
            },
            dismissButton = {
                if (accessError.requiresPhoneVerification) {
                    TextButton(onClick = { cancelAndReturn() }, enabled = !uiState.isCancelling) {
                        Text("Hủy đơn và chọn lại ghế")
                    }
                }
            }
        )
        return
    }

    BackHandler(enabled = !uiState.isPaid && !uiState.isClosed) {
        if (!uiState.isCancelling) {
            showCancelDialog = true
        }
    }

    LaunchedEffect(bookingId) {
        viewModel.initPayment(
            bookingId = bookingId,
            bookingCode = bookingCode,
            amount = amount,
            movieTitle = movieTitle,
            cinemaName = cinemaName,
            startTime = startTime,
            seatNames = seatNames
        )
    }

    LaunchedEffect(uiState.isPaid)   {
        if (uiState.isPaid) {
            navController.navigate(
                Screen.PaymentResult.createRoute(
                    bookingId = bookingId,
                    bookingCode = bookingCode,
                    movieTitle = uiState.movieTitle.ifBlank { movieTitle },
                    amount = amount,
                    cinemaName = uiState.cinemaName.ifBlank { cinemaName },
                    roomName = uiState.roomName,
                    startTime = uiState.startTime.ifBlank { startTime },
                    seatNames = uiState.seatNames.ifBlank { seatNames }
                )
            ) {
                popUpTo(Screen.Home.route) { inclusive = false }
            }
        }
    }

    if (uiState.isClosed) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = CineSurfaceCard,
            title = {
                Text(
                    if (uiState.isCancelled) "Giao dịch đã bị hủy" else "Hết thời gian giữ ghế",
                    color = CineError, fontWeight = FontWeight.Bold
                )
            },
            text = { Text("Vui lòng kiểm tra vé của bạn nếu đã chuyển khoản hoặc quay lại chọn ghế mới.", color = CineTextWhite) },
            confirmButton = {
                Button(
                    onClick = { navigateBackToSeatSelection() },
                    colors = ButtonDefaults.buttonColors(containerColor = CineRedPrimary)
                ) {
                    Text("Chọn lại ghế")
                }
            }
        )
        return
    }
    if (uiState.isPaid) return

    // Format mm:ss cho đồng hồ đếm ngược
    val minutes = uiState.remainingSeconds / 60
    val seconds = uiState.remainingSeconds % 60
    val timerStr = String.format("%02d:%02d", minutes, seconds)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Quét mã VietQR", color = CineTextWhite, fontWeight = FontWeight.Bold, fontSize = 18.sp) },
                navigationIcon = {
                    IconButton(onClick = {
                        if (!uiState.isCancelling) {
                            showCancelDialog = true
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = CineTextWhite)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CineBackgroundDark)
            )
        },
        containerColor = CineBackgroundDark
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Đồng hồ đếm ngược giữ ghế 10 phút (SCRUM-101)
            Card(
                colors = CardDefaults.cardColors(containerColor = if (uiState.remainingSeconds < 120) CineError.copy(alpha = 0.2f) else CineWarning.copy(alpha = 0.15f)),
                border = BorderStroke(1.dp, if (uiState.remainingSeconds < 120) CineError else CineWarning),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = if (uiState.remainingSeconds < 120) CineError else CineWarning)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Thời gian giữ vé: $timerStr",
                        color = if (uiState.remainingSeconds < 120) CineError else CineWarning,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }

            // 2. Khung hiển thị mã QR VietQR
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("VIETQR / NAPAS 247", color = Color(0xFF003B7A), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    Spacer(Modifier.height(12.dp))

                    if (uiState.isLoading) {
                        QrCodeSkeleton(modifier = Modifier.size(220.dp))
                    } else if (!uiState.errorMessage.isNullOrBlank() && uiState.qrCode.isBlank() && uiState.checkoutUrl.isBlank()) {
                        Text(
                            text = uiState.errorMessage!!,
                            color = CineError,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(12.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                viewModel.initPayment(bookingId, bookingCode, amount, movieTitle, cinemaName, startTime, seatNames)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CineRedPrimary)
                        ) {
                            Text("Thử lại", color = CineOnPrimary)
                        }
                    } else {
                        // Render ảnh QR từ qrCode string
                        val qrData = uiState.qrCode.ifBlank { uiState.checkoutUrl }
                        QrCodeImage(qrData = qrData, modifier = Modifier.size(220.dp))
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Quét mã bằng bất kỳ App Ngân hàng hoặc Ví MoMo/ZaloPay",
                        color = Color.DarkGray,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // 3. Thông tin chuyển khoản chi tiết kèm nút Copy
            Card(
                colors = CardDefaults.cardColors(containerColor = CineSurfaceCard),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Thông tin chuyển khoản", color = CineTextWhite, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.height(12.dp))

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Số tiền:", color = CineTextGray, fontSize = 14.sp)
                        Text(currencyFormatter.format(uiState.amount), color = CineRedPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Spacer(Modifier.height(10.dp))

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Nội dung CK:", color = CineTextGray, fontSize = 14.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(uiState.bookingCode.ifBlank { "CNE$bookingId" }, color = CineTextWhite, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Spacer(Modifier.width(6.dp))
                            IconButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(uiState.bookingCode.ifBlank { "CNE$bookingId" }))
                                    copiedText = "Đã sao chép nội dung!"
                                },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = CineRedPrimary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            if (!uiState.isLoading && uiState.errorMessage == null) Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    color = CineRedPrimary,
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Đang chờ thanh toán... Hệ thống sẽ tự động chuyển trang",
                    color = CineTextGray,
                    fontSize = 13.sp
                )
            }

            OutlinedButton(
                onClick = { showCancelDialog = true },
                enabled = !uiState.isCancelling,
                border = BorderStroke(1.dp, CineBorder),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Hủy thanh toán", color = CineTextGray)
            }
        }
    }

    // Dialog xác nhận hủy giao dịch khi bấm Back hoặc Hủy thanh toán
    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { if (!uiState.isCancelling) showCancelDialog = false },
            containerColor = CineSurfaceCard,
            title = { Text("Hủy thanh toán?", color = CineTextWhite, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        "Khi hủy thành công, mã VietQR sẽ hết hiệu lực và ghế bạn chọn sẽ được giải phóng.",
                        color = CineTextGray
                    )
                    uiState.cancelError?.let { Text(it, color = CineError) }
                }
            },
            confirmButton = {
                Button(
                    onClick = { cancelAndReturn() },
                    enabled = !uiState.isCancelling,
                    colors = ButtonDefaults.buttonColors(containerColor = CineRedPrimary)
                ) {
                    if (uiState.isCancelling) {
                        CircularProgressIndicator(color = CineOnPrimary, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Hủy giao dịch")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCancelDialog = false },
                    enabled = !uiState.isCancelling
                ) {
                    Text("Tiếp tục thanh toán", color = CineTextWhite)
                }
            }
        )
    }
}

@Composable
fun QrCodeImage(qrData: String, modifier: Modifier = Modifier) {
    var imageBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(qrData) {
        if (qrData.isNotBlank()) {
            isLoading = true
            withContext(Dispatchers.IO) {
                try {
                    val encoded = URLEncoder.encode(qrData, "UTF-8")
                    val url = "https://api.qrserver.com/v1/create-qr-code/?size=300x300&data=$encoded"
                    val stream = URL(url).openStream()
                    val bitmap = BitmapFactory.decodeStream(stream)
                    imageBitmap = bitmap?.asImageBitmap()
                } catch (_: Exception) { }
                finally {
                    isLoading = false
                }
            }
        } else {
            isLoading = false
        }
    }

    if (imageBitmap != null) {
        Image(bitmap = imageBitmap!!, contentDescription = "VietQR Code", modifier = modifier)
    } else if (isLoading) {
        QrCodeSkeleton(modifier = modifier)
    }
}
