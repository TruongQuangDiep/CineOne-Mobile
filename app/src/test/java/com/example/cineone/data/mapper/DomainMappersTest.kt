package com.example.cineone.data.mapper

import com.example.cineone.data.dto.booking.BookingDto
import com.example.cineone.data.dto.cinema.CinemaDto
import com.example.cineone.data.dto.food.FnbDto
import com.example.cineone.data.dto.movie.CastMemberDto
import com.example.cineone.data.dto.movie.MovieDetailDto
import com.example.cineone.data.dto.movie.MovieDto
import com.example.cineone.data.dto.notification.NotificationDto
import com.example.cineone.data.dto.review.FeaturedReviewDto
import com.example.cineone.data.dto.review.MovieReviewItemDto
import com.example.cineone.data.dto.review.MovieReviewsResponseDto
import com.example.cineone.data.dto.review.MyReviewItemDto
import com.example.cineone.data.dto.review.ReviewEligibilityDto
import com.example.cineone.data.dto.showtime.ShowtimeDto
import com.example.cineone.data.dto.support.FaqDto
import com.example.cineone.data.dto.support.SupportResponseDto
import com.example.cineone.data.dto.ticket.TicketDetailDto
import com.example.cineone.data.dto.ticket.TicketDto
import com.example.cineone.data.dto.voucher.VoucherDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainMappersTest {

    @Test
    fun bookingMapper_prefersPositiveFinalAmountAndFallsBackToTotalAmount() {
        val explicitFinal = BookingDto(
            bookingId = 10L,
            bookingCode = "CNE-10",
            totalAmount = 200000.0,
            discountAmount = 20000.0,
            finalAmount = 180000.0,
            status = "CONFIRMED",
            seatCodes = listOf("A1", "A2")
        ).toDomain()
        assertEquals(180000L, explicitFinal.finalAmount)
        assertEquals(20000L, explicitFinal.discountAmount)
        assertEquals(listOf("A1", "A2"), explicitFinal.seatCodes)

        val fallbackFinal = BookingDto(
            bookingId = 11L,
            bookingCode = "CNE-11",
            totalAmount = 95000.0,
            finalAmount = 0.0
        ).toDomain()
        assertEquals(95000L, fallbackFinal.finalAmount)
    }

    @Test
    fun showtimeMapper_usesPriceOrFallsBackToBasePrice() {
        val withPrice = ShowtimeDto(
            showtimeId = 1L,
            movieId = 2L,
            cinemaId = 3L,
            roomId = 4L,
            roomName = "Room 1",
            startTime = "2026-12-10T21:30:00",
            endTime = "2026-12-10T23:30:00",
            price = 105000.0,
            basePrice = 85000.0,
            status = "OPEN"
        ).toDomain()
        assertEquals(105000.0, withPrice.price, 0.01)

        val fallbackBase = ShowtimeDto(
            showtimeId = 2L,
            price = 0.0,
            basePrice = 85000.0,
            movieTitle = null,
            cinemaName = null
        ).toDomain()
        assertEquals(85000.0, fallbackBase.price, 0.01)
        assertEquals("", fallbackBase.movieTitle)
        assertEquals("", fallbackBase.cinemaName)
    }

    @Test
    fun movieMappers_handlePosterFallbacksAndTrimCastMembers() {
        val summary = MovieDto(
            movieId = 5L,
            title = "Mai",
            poster = null,
            posterUrl = "https://cdn/poster.jpg",
            trailer = null,
            trailerUrl = "https://youtu.be/mai",
            duration = 131,
            genres = "Tâm lý",
            rating = 8.9,
            status = "NOW_SHOWING"
        ).toDomain()
        assertEquals("https://cdn/poster.jpg", summary.poster)
        assertEquals("https://youtu.be/mai", summary.trailer)

        val detail = MovieDetailDto(
            movieId = 5L,
            title = "Mai",
            poster = "https://cdn/main.jpg",
            posterUrl = "https://cdn/alt.jpg",
            castMembers = listOf(
                CastMemberDto(name = "  Phương Anh Đào ", avatarUrl = " https://cdn/1.jpg ", character = " Mai "),
                CastMemberDto(name = "   ", avatarUrl = "https://cdn/blank.jpg", character = "Ignored")
            )
        ).toDomain()
        assertEquals("https://cdn/main.jpg", detail.poster)
        assertEquals(1, detail.castMembers.size)
        assertEquals("Phương Anh Đào", detail.castMembers.first().name)
        assertEquals("https://cdn/1.jpg", detail.castMembers.first().avatarUrl)
        assertEquals("Mai", detail.castMembers.first().character)
    }

    @Test
    fun cinemaAndFnbAndTicketMappers_mapAllFields() {
        val cinema = CinemaDto(
            cinemaId = 12L,
            brandId = 1L,
            brandName = null,
            brandLogoUrl = null,
            name = "CGV Vivo",
            address = "Quận 7",
            city = "TP.HCM",
            phone = null,
            latitude = 10.73,
            longitude = 106.70,
            roomCount = 8L,
            status = "ACTIVE"
        ).toDomain()
        assertEquals(12L, cinema.cinemaId)
        assertEquals("", cinema.brandName)
        assertEquals(8L, cinema.roomCount)

        val fnb = FnbDto(
            fnbId = 20L,
            name = "Combo Đôi",
            description = null,
            price = 99000.0,
            imageUrl = null,
            cinemaId = 12L,
            cinemaName = null
        ).toDomain()
        assertEquals("", fnb.description)
        assertEquals(99000.0, fnb.price, 0.01)

        val ticket = TicketDto(
            ticketId = 30L,
            ticketCode = "TK-01",
            movieTitle = "Mai",
            cinemaName = "CGV Vivo",
            roomName = "P1",
            showDate = "10/12/2026",
            showTime = "21:30",
            seatCodes = "A1, A2"
        ).toDomain()
        assertEquals("TK-01", ticket.ticketCode)
        assertEquals("21:30", ticket.showTime)

        val ticketDetail = TicketDetailDto(
            ticketId = 30L,
            ticketCode = "TK-01",
            movieTitle = "Mai",
            cinemaName = "CGV Vivo",
            roomName = "P1",
            showDateTime = "21:30 - 10/12/2026",
            seatCodes = "A1, A2",
            totalAmount = 190000.0,
            qrCheckInCode = "QR-01"
        ).toDomain()
        assertEquals("QR-01", ticketDetail.qrCheckInCode)
        assertEquals(190000.0, ticketDetail.totalAmount, 0.01)
    }

    @Test
    fun voucherMapper_appliesSensibleDefaultsWhenFieldsAreNull() {
        val voucher = VoucherDto(
            voucherId = 7L,
            code = "GIAM20K",
            title = null,
            description = null,
            discountType = null,
            discountValue = 20000.0,
            minOrder = 100000.0,
            endAt = "2026-12-31",
            remainingUsage = null,
            tab = null
        ).toDomain()

        assertEquals("Ưu đãi GIAM20K", voucher.title)
        assertEquals("FIXED", voucher.discountType)
        assertEquals(20000L, voucher.discountAmount)
        assertEquals("Giảm 20000đ", voucher.discountDisplay)
        assertEquals("Đơn tối thiểu: 100000đ", voucher.minOrderDisplay)
        assertEquals("HSD: 2026-12-31", voucher.expiryDisplay)
        assertEquals(999, voucher.remainingUsage)
        assertEquals("AVAILABLE", voucher.tab)
    }

    @Test
    fun reviewSupportAndNotificationMappers_applyFallbacksCorrectly() {
        val reviewItem = MovieReviewItemDto(reviewId = 1L, userName = "  ", rating = 5, content = null).toDomain()
        assertEquals("Khán giả CineOne", reviewItem.userName)
        assertEquals("", reviewItem.content)

        val myReview = MyReviewItemDto(reviewId = 2L, movieId = 9L, movieTitle = null, status = null).toDomain()
        assertEquals("Tôi", myReview.userName)
        assertEquals("Phim không xác định", myReview.movieTitle)
        assertEquals("VISIBLE", myReview.status)

        val movieReviews = MovieReviewsResponseDto(
            movieId = 9L,
            movieTitle = "Lật Mặt 8",
            averageRating = 4.5,
            reviewCount = 1,
            reviews = listOf(MovieReviewItemDto(reviewId = 3L, userName = "An", rating = 5, content = "Hay"))
        ).toDomain()
        assertEquals(1, movieReviews.reviews.size)

        val eligibility = ReviewEligibilityDto(eligible = true, alreadyReviewed = false, message = null).toDomain()
        assertTrue(eligibility.eligible)
        assertEquals("", eligibility.message)

        val featured = FeaturedReviewDto(reviewId = 4L, movieId = 9L, userName = "", rating = 4).toDomain()
        assertEquals("Khán giả CineOne", featured.userName)

        val support = SupportResponseDto(
            requestId = 50L,
            type = "",
            category = null,
            status = "",
            response = "  ",
            bookingCode = ""
        ).toDomain()
        assertEquals("HỖ TRỢ", support.type)
        assertEquals("KHÁC", support.category)
        assertEquals("PENDING", support.status)
        assertNull(support.response)
        assertNull(support.bookingCode)

        val faq = FaqDto(id = 60L, title = null, content = null, category = "").toDomain()
        assertEquals("FAQ", faq.category)

        val notif = NotificationDto(
            notificationId = 70L,
            title = "  ",
            message = "Đặt vé thành công",
            type = "booking",
            isRead = false
        ).toDomain()
        assertEquals("Thông báo hệ thống", notif.title)
        assertEquals("BOOKING", notif.type)
        assertFalse(notif.isRead)
    }
}
