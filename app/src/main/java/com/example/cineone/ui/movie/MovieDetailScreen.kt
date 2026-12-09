package com.example.cineone.ui.movie

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.StarHalf
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.cineone.CineOneApp
import com.example.cineone.core.util.DateTimeUtils
import com.example.cineone.data.dto.ai.ReviewSummaryResponseDto
import com.example.cineone.domain.model.CastMember
import com.example.cineone.domain.model.Movie
import com.example.cineone.domain.model.Review
import com.example.cineone.navigation.Screen
import com.example.cineone.ui.common.ErrorView
import com.example.cineone.ui.common.MovieDetailSkeleton
import com.example.cineone.ui.common.ShimmerBox
import com.example.cineone.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private val posterBitmapCache = object : LruCache<String, ImageBitmap>(40) {}
private val castAvatarCache = object : LruCache<String, ImageBitmap>(60) {}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MovieDetailScreen(
    navController: NavController? = null,
    movieId: Long = 0L,
    viewModel: MovieViewModel = viewModel(factory = MovieViewModel.Factory)
) {
    val uiState by viewModel.detailUiState.collectAsState()
    val context = LocalContext.current
    val sessionManager = remember { CineOneApp.instance.networkModule.sessionManager }
    var showTrailerDialog by remember { mutableStateOf(false) }
    var showIneligibilityDialog by remember { mutableStateOf(false) }
    var ineligibilityReason by remember { mutableStateOf("") }

    LaunchedEffect(movieId) {
        if (movieId > 0L && uiState.movie?.movieId != movieId) {
            viewModel.loadMovieDetail(movieId)
        }
    }

    val movie = uiState.movie

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Thông tin",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = CineTextWhite
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController?.popBackStack() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Quay lại",
                            tint = CineTextWhite
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CineBackgroundDark
                )
            )
        },
        bottomBar = {
            if (movie != null) {
                Surface(
                    color = CineSurfaceCard,
                    tonalElevation = 0.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = CineBorder, thickness = 1.dp)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                        ) {
                            Button(
                                onClick = {
                                    val encodedTitle = Uri.encode(movie.title)
                                    navController?.navigate(
                                        Screen.Showtime.createRoute(
                                            movieId = movie.movieId,
                                            movieTitle = encodedTitle
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CineRedPrimary
                                )
                            ) {
                                Text(
                                    text = "TIẾP TỤC",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CineOnPrimary,
                                    letterSpacing = 0.8.sp
                                )
                            }
                        }
                    }
                }
            }
        },
        containerColor = CineBackgroundDark
    ) { innerPadding ->
        when {
            uiState.isLoading -> {
                MovieDetailSkeleton(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }

            uiState.errorMessage != null && movie == null -> {
                ErrorView(
                    message = uiState.errorMessage ?: "Không thể tải thông tin phim",
                    onRetry = { viewModel.loadMovieDetail(movieId) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }

            movie != null -> {
                MovieDetailContent(
                    movie = movie,
                    reviews = uiState.reviews,
                    reviewCount = uiState.reviewCount,
                    reviewAverageRating = uiState.reviewAverageRating,
                    isReviewsLoading = uiState.isReviewsLoading,
                    reviewsErrorMessage = uiState.reviewsErrorMessage,
                    aiSummary = uiState.aiSummary,
                    isAiSummaryLoading = uiState.isAiSummaryLoading,
                    aiSummaryError = uiState.aiSummaryError,
                    isCheckingEligibility = uiState.isCheckingEligibility,
                    onRetryReviews = { viewModel.loadMovieReviews(movieId) },
                    onRefreshAiSummary = { viewModel.refreshAiSummary(movieId) },
                    onWriteReviewClick = {
                        if (!sessionManager.isLoggedIn()) {
                            Toast.makeText(context, "Vui lòng đăng nhập để viết đánh giá.", Toast.LENGTH_SHORT).show()
                            navController?.navigate(Screen.Login.route)
                            return@MovieDetailContent
                        }
                        viewModel.checkReviewEligibility(movie.movieId) { elig ->
                            if (elig.eligible) {
                                navController?.navigate(
                                    Screen.ReviewForm.createRoute(
                                        movieId = movie.movieId,
                                        movieTitle = movie.title,
                                        posterUrl = movie.posterUrl
                                    )
                                )
                            } else {
                                ineligibilityReason = elig.message.ifBlank {
                                    "Bạn chỉ có thể đánh giá sau khi đã mua vé và suất chiếu đã kết thúc."
                                }
                                showIneligibilityDialog = true
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    onTrailerClick = {
                        val trailerUrl = movie.trailerUrl.trim()
                        if (trailerUrl.startsWith("http://") || trailerUrl.startsWith("https://")) {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trailerUrl))
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                showTrailerDialog = true
                            }
                        } else {
                            showTrailerDialog = true
                        }
                    }
                )
            }
        }
    }

    if (showTrailerDialog && movie != null) {
        AlertDialog(
            onDismissRequest = { showTrailerDialog = false },
            containerColor = CineSurfaceCard,
            title = {
                Text(
                    text = "Trailer - ${movie.title}",
                    color = CineTextWhite,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Text(
                    text = if (movie.trailerUrl.isNotBlank()) {
                        "Đường dẫn Trailer: ${movie.trailerUrl}"
                    } else {
                        "Trailer chính thức của bộ phim \"${movie.title}\" đang được cập nhật."
                    },
                    color = CineTextGray,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showTrailerDialog = false }) {
                    Text("Đóng", color = CineRedPrimary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showIneligibilityDialog) {
        AlertDialog(
            onDismissRequest = { showIneligibilityDialog = false },
            containerColor = CineSurfaceCard,
            icon = {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = CineWarning,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = "Điều kiện viết đánh giá",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = CineTextWhite,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Text(
                    text = ineligibilityReason,
                    fontSize = 14.sp,
                    color = CineTextGray,
                    textAlign = TextAlign.Center,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { showIneligibilityDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = CineRedPrimary)
                ) {
                    Text("Đã hiểu", color = CineOnPrimary)
                }
            }
        )
    }
}

@Composable
private fun MovieDetailContent(
    movie: Movie,
    reviews: List<Review>,
    reviewCount: Int,
    reviewAverageRating: Double,
    isReviewsLoading: Boolean,
    reviewsErrorMessage: String?,
    aiSummary: ReviewSummaryResponseDto?,
    isAiSummaryLoading: Boolean,
    aiSummaryError: String?,
    isCheckingEligibility: Boolean,
    onRetryReviews: () -> Unit,
    onRefreshAiSummary: () -> Unit,
    onWriteReviewClick: () -> Unit,
    modifier: Modifier = Modifier,
    onTrailerClick: () -> Unit
) {
    var isDescriptionExpanded by remember { mutableStateOf(false) }
    var visibleReviewCount by remember(movie.movieId) { mutableIntStateOf(5) }

    val castMembers = remember(movie.castMembers, movie.castInfo, movie.director) {
        if (movie.castMembers.isNotEmpty()) {
            movie.castMembers
        } else {
            val rawCast = movie.castInfo
                .split(",", ";", "|")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .map { CastMember(name = it) }
            if (rawCast.isNotEmpty()) {
                rawCast
            } else if (movie.director.isNotBlank()) {
                listOf(CastMember(name = movie.director))
            } else {
                listOf(CastMember(name = "Đang cập nhật"))
            }
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // 1. HEADER: Poster + Nút Trailer bên trái | Tên phim, Thể loại, Độ tuổi bên phải
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(118.dp)
            ) {
                MoviePosterBox(
                    posterUrl = movie.posterUrl,
                    title = movie.title,
                    ageRating = normalizeAgeBadge(movie.ageRating),
                    modifier = Modifier
                        .width(118.dp)
                        .height(164.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, CineBorder, RoundedCornerShape(12.dp))
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onTrailerClick,
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    border = BorderStroke(1.dp, CineRedPrimary),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = CineSurfaceCard,
                        contentColor = CineTextWhite
                    ),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = CineRedPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Trailer",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CineTextWhite
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = movie.title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = CineTextWhite,
                    lineHeight = 26.sp
                )

                Spacer(modifier = Modifier.height(10.dp))

                BulletInfoRow(
                    text = movie.genres.ifBlank { "Đang cập nhật thể loại" }
                )

                Spacer(modifier = Modifier.height(6.dp))

                BulletInfoRow(
                    text = formatAgeDescription(movie.ageRating)
                )

                if (movie.director.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    BulletInfoRow(
                        text = "Đạo diễn: ${movie.director}"
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 2. THÔNG TIN 3 CỘT: Ngày khởi chiếu | Thời lượng | Ngôn ngữ
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = CineSurfaceCard),
            border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(CineBorder)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MetadataColumn(
                    label = "Ngày khởi chiếu",
                    value = DateTimeUtils.formatReleaseDate(movie.releaseDate),
                    modifier = Modifier.weight(1f)
                )

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(36.dp)
                        .background(CineBorder)
                )

                MetadataColumn(
                    label = "Thời lượng",
                    value = if (movie.duration > 0) "${movie.duration} phút" else "Đang cập nhật",
                    modifier = Modifier.weight(1f)
                )

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(36.dp)
                        .background(CineBorder)
                )

                MetadataColumn(
                    label = "Ngôn ngữ",
                    value = formatLanguageLabel(movie.country),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 3. NỘI DUNG PHIM (Có nút Xem thêm / Thu gọn)
        Text(
            text = "Nội dung phim",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = CineTextWhite
        )

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = CineSurfaceCard),
            border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(CineBorder)),
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                val descriptionText = movie.description.ifBlank {
                    "Nội dung chi tiết của bộ phim đang được cập nhật."
                }
                Text(
                    text = descriptionText,
                    fontSize = 14.sp,
                    color = CineTextGray,
                    lineHeight = 21.sp,
                    maxLines = if (isDescriptionExpanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis
                )

                if (descriptionText.length > 140) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isDescriptionExpanded) "Thu gọn" else "Xem thêm",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = CineRedPrimary,
                        modifier = Modifier.clickable {
                            isDescriptionExpanded = !isDescriptionExpanded
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 4. DIỄN VIÊN (Cuộn ngang giống thiết kế)
        Text(
            text = "Diễn Viên",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = CineTextWhite
        )

        Spacer(modifier = Modifier.height(10.dp))

        val hasAnyCharacter = remember(castMembers) { castMembers.any { it.character.isNotBlank() } }
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val castRowHeight = 116.dp + (if (hasAnyCharacter) 86.dp else 54.dp) * fontScale

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(castRowHeight),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            items(castMembers) { actor ->
                CastMemberItem(castMember = actor)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 5. ĐÁNH GIÁ (Điểm rating thực & danh sách đánh giá từ khán giả)
        val effectiveRating = if (reviewCount > 0 && reviewAverageRating > 0.0) {
            reviewAverageRating
        } else {
            movie.rating
        }
        val effectiveReviewCount = maxOf(reviewCount, reviews.size)
        RatingSummaryCard(
            rating = effectiveRating,
            reviewCount = effectiveReviewCount
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (isAiSummaryLoading || (aiSummary != null && !aiSummary.summary.isNullOrBlank()) || !aiSummaryError.isNullOrBlank()) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = CineInputBackground),
                border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(CineBorderMuted)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "AI Summary",
                            tint = CineWarning,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isAiSummaryLoading) "AI đang tóm tắt đánh giá..." else "AI Tóm tắt đánh giá",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = CineWarning
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        if (isAiSummaryLoading) {
                            CircularProgressIndicator(
                                color = CineWarning,
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            IconButton(
                                onClick = onRefreshAiSummary,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Làm mới tóm tắt AI",
                                    tint = CineTextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val displayText = if (isAiSummaryLoading) {
                        if (!aiSummary?.summary.isNullOrBlank()) {
                            "Đang cập nhật lại phân tích mới nhất...\n${aiSummary?.summary}"
                        } else {
                            "Đang đọc và tổng hợp ý kiến từ các đánh giá của người xem..."
                        }
                    } else if (aiSummary != null && !aiSummary.summary.isNullOrBlank()) {
                        aiSummary.summary ?: ""
                    } else {
                        aiSummaryError ?: "Chưa có đủ nhận xét hiển thị để tóm tắt."
                    }
                    Text(
                        text = displayText,
                        fontSize = 13.sp,
                        color = if (isAiSummaryLoading && aiSummary?.summary.isNullOrBlank()) {
                            CineTextMuted
                        } else if (!aiSummaryError.isNullOrBlank() && aiSummary == null) {
                            CineWarning
                        } else {
                            CineTextWhite
                        },
                        lineHeight = 18.sp
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        Button(
            onClick = onWriteReviewClick,
            enabled = !isCheckingEligibility,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = CineRedPrimary,
                contentColor = CineOnPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
        ) {
            if (isCheckingEligibility) {
                CircularProgressIndicator(
                    color = CineOnPrimary,
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
            } else {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = null,
                    tint = CineOnPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = "Viết đánh giá",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = CineOnPrimary
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Đánh giá từ khán giả",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = CineTextWhite
                )
                if (effectiveReviewCount > 0) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "($effectiveReviewCount)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = CineTextGray
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when {
            isReviewsLoading && reviews.isEmpty() -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(2) {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = CineSurfaceCard),
                            border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(CineBorder)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ShimmerBox(
                                        modifier = Modifier.size(34.dp),
                                        shape = CircleShape
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        ShimmerBox(
                                            modifier = Modifier
                                                .fillMaxWidth(0.45f)
                                                .height(13.dp),
                                            shape = RoundedCornerShape(4.dp)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        ShimmerBox(
                                            modifier = Modifier
                                                .fillMaxWidth(0.28f)
                                                .height(10.dp),
                                            shape = RoundedCornerShape(4.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                ShimmerBox(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(12.dp),
                                    shape = RoundedCornerShape(4.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                ShimmerBox(
                                    modifier = Modifier
                                        .fillMaxWidth(0.72f)
                                        .height(12.dp),
                                    shape = RoundedCornerShape(4.dp)
                                )
                            }
                        }
                    }
                }
            }

            reviewsErrorMessage != null && reviews.isEmpty() -> {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = CineSurfaceCard),
                    border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(CineBorder)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = reviewsErrorMessage,
                            fontSize = 13.sp,
                            color = CineTextGray,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onRetryReviews) {
                            Text(
                                text = "Thử lại",
                                color = CineRedPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }

            reviews.isEmpty() -> {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = CineSurfaceCard),
                    border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(CineBorder)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.StarOutline,
                            contentDescription = null,
                            tint = CineTextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Chưa có đánh giá nào cho bộ phim này.",
                            fontSize = 13.sp,
                            color = CineTextGray
                        )
                    }
                }
            }

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    reviews.take(visibleReviewCount).forEach { review ->
                        MovieDetailReviewCard(review = review)
                    }
                }

                if (reviews.size > visibleReviewCount) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { visibleReviewCount += 5 },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CineBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CineTextWhite),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Xem thêm đánh giá (còn ${reviews.size - visibleReviewCount})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CineTextWhite
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun BulletInfoRow(text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "•",
            fontSize = 14.sp,
            color = CineRedPrimary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(end = 6.dp)
        )
        Text(
            text = text,
            fontSize = 13.sp,
            color = CineTextGray,
            lineHeight = 19.sp
        )
    }
}

@Composable
private fun MetadataColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = CineTextGray,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = CineTextWhite,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CastMemberItem(castMember: CastMember) {
    val cleanUrl = castMember.avatarUrl.trim()
    val isRemoteUrl = cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")
    var isFetchingAvatar by remember(cleanUrl) {
        mutableStateOf(isRemoteUrl && castAvatarCache.get(cleanUrl) == null)
    }
    val avatarBitmap by produceState<ImageBitmap?>(
        initialValue = castAvatarCache.get(cleanUrl),
        key1 = cleanUrl
    ) {
        if (isRemoteUrl) {
            val cached = castAvatarCache.get(cleanUrl)
            if (cached != null) {
                value = cached
                isFetchingAvatar = false
            } else {
                isFetchingAvatar = true
                val loaded = withContext(Dispatchers.IO) {
                    try {
                        val connection = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 5000
                            readTimeout = 5000
                            instanceFollowRedirects = true
                            doInput = true
                        }
                        connection.inputStream.use { stream ->
                            BitmapFactory.decodeStream(stream)?.asImageBitmap()
                        }
                    } catch (_: Exception) {
                        null
                    }
                }
                if (loaded != null) {
                    castAvatarCache.put(cleanUrl, loaded)
                    value = loaded
                }
                isFetchingAvatar = false
            }
        } else {
            isFetchingAvatar = false
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(98.dp)
    ) {
        Box(
            modifier = Modifier
                .width(92.dp)
                .height(108.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(CineInputBackground)
                .border(1.dp, CineBorder, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (avatarBitmap != null) {
                Image(
                    bitmap = avatarBitmap!!,
                    contentDescription = castMember.name,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (isFetchingAvatar) {
                ShimmerBox(
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(12.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = castMember.name,
                    tint = CineTextGray,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = castMember.name,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = CineTextWhite,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 16.sp
        )
        if (castMember.character.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = castMember.character,
                fontSize = 11.sp,
                color = CineTextGray,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 14.sp
            )
        }
    }
}

@Composable
private fun RatingSummaryCard(
    rating: Double,
    reviewCount: Int = 0
) {
    val scoreOutOf5 = remember(rating) {
        when {
            rating <= 0.0 -> 0.0
            rating > 5.0 -> (rating / 2.0).coerceIn(0.0, 5.0)
            else -> rating.coerceIn(0.0, 5.0)
        }
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CineSurfaceCard),
        border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(CineBorder)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(116.dp)
            ) {
                Text(
                    text = "Lượt đánh giá",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CineTextGray
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (scoreOutOf5 > 0.0) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = null,
                        tint = CineWarning,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (scoreOutOf5 > 0.0) {
                            String.format(Locale.US, "%.1f/5", scoreOutOf5).replace(".0/5", "/5")
                        } else {
                            "Chưa có"
                        },
                        fontSize = if (scoreOutOf5 > 0.0) 18.sp else 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = CineTextWhite
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = when {
                        reviewCount > 0 -> "$reviewCount lượt đánh giá"
                        scoreOutOf5 > 0.0 -> formatMovieRatingBadge(rating)
                        else -> "Chưa có đánh giá"
                    },
                    fontSize = 11.sp,
                    color = CineTextMuted
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            // Hiển thị 5 ngôi sao theo điểm rating thực của phim
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                (1..5).forEach { index ->
                    val icon = when {
                        scoreOutOf5 >= index -> Icons.Filled.Star
                        scoreOutOf5 >= index - 0.5 -> Icons.AutoMirrored.Filled.StarHalf
                        else -> Icons.Outlined.StarOutline
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = CineWarning,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MovieDetailReviewCard(review: Review) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CineSurfaceCard),
        border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(CineBorder)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(CineInputBackground)
                        .border(1.dp, CineBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = review.userName.ifBlank { "K" }.take(1).uppercase(Locale.getDefault()),
                        color = CineRedPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = review.userName.ifBlank { "Khán giả CineOne" },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CineTextWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (review.createdAt.isNotBlank()) {
                        Text(
                            text = review.createdAt,
                            fontSize = 11.sp,
                            color = CineTextMuted
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = CineWarning,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${review.rating}/5",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = CineTextWhite
                    )
                }
            }

            if (review.content.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = review.content,
                    fontSize = 13.sp,
                    color = CineTextGray,
                    lineHeight = 19.sp
                )
            }
        }
    }
}

@Composable
fun MoviePosterBox(
    posterUrl: String,
    title: String,
    modifier: Modifier = Modifier,
    ageRating: String = "",
    rankBadge: Int? = null
) {
    val cleanUrl = posterUrl.trim()
    val isRemoteUrl = cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")
    var isFetchingPoster by remember(cleanUrl) {
        mutableStateOf(isRemoteUrl && posterBitmapCache.get(cleanUrl) == null)
    }
    val imageBitmap by produceState<ImageBitmap?>(initialValue = posterBitmapCache.get(cleanUrl), key1 = cleanUrl) {
        if (isRemoteUrl) {
            val cached = posterBitmapCache.get(cleanUrl)
            if (cached != null) {
                value = cached
                isFetchingPoster = false
            } else {
                isFetchingPoster = true
                val loaded = withContext(Dispatchers.IO) {
                    try {
                        val connection = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 5000
                            readTimeout = 5000
                            doInput = true
                        }
                        connection.inputStream.use { stream ->
                            BitmapFactory.decodeStream(stream)?.asImageBitmap()
                        }
                    } catch (_: Exception) {
                        null
                    }
                }
                if (loaded != null) {
                    posterBitmapCache.put(cleanUrl, loaded)
                    value = loaded
                }
                isFetchingPoster = false
            }
        } else {
            isFetchingPoster = false
        }
    }

    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                colors = listOf(
                    CineInputBackground,
                    CineSurfaceCard,
                    CineBackgroundDark
                )
            )
        )
    ) {
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap!!,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (isFetchingPoster) {
            ShimmerBox(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(0.dp)
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Movie,
                    contentDescription = null,
                    tint = CineRedPrimary.copy(alpha = 0.85f),
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CineTextWhite,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Badge độ tuổi ở góc trên trái (chỉ hiển thị khi DB có phân loại độ tuổi)
        if (ageRating.isNotBlank()) {
            val badgeBg = when {
                ageRating.contains("18") -> CineRedPrimary
                ageRating.contains("16") -> Color(0xFFEA580C)
                ageRating.contains("13") -> CineWarning
                else -> CineSuccess
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(badgeBg)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = ageRating,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = CineOnPrimary
                )
            }
        }

        // Số thứ tự xếp hạng ở góc dưới trái (1, 2, 3...) trên Carousel Trang chủ
        if (rankBadge != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xCC0F1014))
                    .border(
                        1.dp,
                        if (CineTheme.colors.isDark) CineBorder else Color.White.copy(alpha = 0.30f),
                        RoundedCornerShape(6.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = rankBadge.toString(),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = CineOnPrimary
                )
            }
        }
    }
}

fun normalizeAgeBadge(raw: String): String {
    val upper = raw.trim().uppercase(Locale.ROOT)
    return when {
        upper.isBlank() || upper == "—" -> ""
        upper.contains("18") -> "18+"
        upper.contains("16") -> "16+"
        upper.contains("13") -> "13+"
        upper == "K" -> "K"
        upper == "P" -> "P"
        else -> raw.trim()
    }
}

fun formatAgeDescription(raw: String): String {
    val badge = normalizeAgeBadge(raw)
    return when (badge) {
        "" -> "Phân loại độ tuổi: Chưa cập nhật"
        "18+" -> "Phim phổ biến cho người trên 18 tuổi"
        "16+" -> "Phim phổ biến cho người trên 16 tuổi"
        "13+" -> "Phim phổ biến cho người trên 13 tuổi"
        "K" -> "Phim phổ biến cho khán giả dưới 13 tuổi có người bảo hộ"
        "P" -> "Phim phổ biến cho mọi độ tuổi"
        else -> "Phân loại độ tuổi: $badge"
    }
}

private fun formatLanguageLabel(country: String): String {
    val clean = country.trim()
    return when {
        clean.equals("Việt Nam", ignoreCase = true) || clean.equals("VN", ignoreCase = true) -> "Tiếng Việt"
        clean.isNotBlank() -> "Phụ đề / Thuyết minh"
        else -> "Thuyết minh"
    }
}
