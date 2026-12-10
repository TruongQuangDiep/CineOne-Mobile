package com.example.cineone.navigation

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

sealed class Screen(val route: String) {
    object Splash : Screen("splash")
    object Login : Screen("login")
    object Register : Screen("register")
    object Otp : Screen("otp/{email}?flowType={flowType}") {
        fun createRoute(email: String, flowType: String = "REGISTER") = "otp/$email?flowType=$flowType"
    }
    object ForgotPassword : Screen("forgot_password")
    object ResetPassword : Screen("reset_password/{email}") {
        fun createRoute(email: String) = "reset_password/$email"
    }
    object Home : Screen("home")
    object Assistant : Screen("assistant")
    object MovieDetail : Screen("movie_detail/{movieId}") {
        fun createRoute(movieId: Long) = "movie_detail/$movieId"
    }
    object MovieList : Screen("movie_list?status={status}") {
        fun createRoute(status: String = "NOW_SHOWING") = "movie_list?status=$status"
    }

    object MovieSearch : Screen(
        "movie_search?query={query}&tab={tab}&locationMode={locationMode}&city={city}&genre={genre}&date={date}&timeSlot={timeSlot}&timeFrom={timeFrom}&timeTo={timeTo}&startDayOffset={startDayOffset}&endDayOffset={endDayOffset}&startInclusive={startInclusive}&endInclusive={endInclusive}"
    ) {
        fun createRoute(
            query: String = "",
            tab: String = "CINEMA",
            locationMode: String = "NONE",
            city: String = "",
            genre: String = "",
            date: String = "",
            timeSlot: String = "ALL",
            timeFrom: String = "",
            timeTo: String = "",
            startDayOffset: Int? = null,
            endDayOffset: Int? = null,
            startInclusive: Boolean? = null,
            endInclusive: Boolean? = null
        ): String {
            val encodedQuery = encodeParam(query)
            val hasExactTime = timeFrom.isNotBlank() || timeTo.isNotBlank()
            if (city.isEmpty() && genre.isEmpty() && date.isEmpty() && timeSlot == "ALL" && !hasExactTime) {
                return "movie_search?query=$encodedQuery&tab=$tab&locationMode=$locationMode"
            }
            val encodedCity = encodeParam(city)
            val encodedGenre = encodeParam(genre)
            val base = "movie_search?query=$encodedQuery&tab=$tab&locationMode=$locationMode&city=$encodedCity&genre=$encodedGenre&date=$date&timeSlot=$timeSlot"
            if (!hasExactTime) return base
            return "$base&timeFrom=${encodeParam(timeFrom)}&timeTo=${encodeParam(timeTo)}" +
                "&startDayOffset=${startDayOffset?.toString().orEmpty()}" +
                "&endDayOffset=${endDayOffset?.toString().orEmpty()}" +
                "&startInclusive=${startInclusive?.toString().orEmpty()}" +
                "&endInclusive=${endInclusive?.toString().orEmpty()}"
        }
    }

    object CinemaList : Screen("cinema_list")

    object CinemaDetail : Screen(
        "cinema_detail/{cinemaId}?cinemaName={cinemaName}&date={date}&timeSlot={timeSlot}&timeFrom={timeFrom}&timeTo={timeTo}&startDayOffset={startDayOffset}&endDayOffset={endDayOffset}&startInclusive={startInclusive}&endInclusive={endInclusive}"
    ) {
        fun createRoute(
            cinemaId: Long,
            cinemaName: String = "",
            date: String = "",
            timeSlot: String = "ALL",
            timeFrom: String = "",
            timeTo: String = "",
            startDayOffset: Int? = null,
            endDayOffset: Int? = null,
            startInclusive: Boolean? = null,
            endInclusive: Boolean? = null
        ): String {
            val encodedName = encodeParam(cinemaName)
            val base = "cinema_detail/$cinemaId?cinemaName=$encodedName&date=$date&timeSlot=$timeSlot"
            val hasExactTime = timeFrom.isNotBlank() || timeTo.isNotBlank()
            if (!hasExactTime) return base
            return "$base&timeFrom=${encodeParam(timeFrom)}&timeTo=${encodeParam(timeTo)}" +
                "&startDayOffset=${startDayOffset?.toString().orEmpty()}" +
                "&endDayOffset=${endDayOffset?.toString().orEmpty()}" +
                "&startInclusive=${startInclusive?.toString().orEmpty()}" +
                "&endInclusive=${endInclusive?.toString().orEmpty()}"
        }
    }

    object Showtime : Screen(
        "showtime/{movieId}?movieTitle={movieTitle}&date={date}&timeSlot={timeSlot}&locationMode={locationMode}&city={city}&brand={brand}&timeFrom={timeFrom}&timeTo={timeTo}&startDayOffset={startDayOffset}&endDayOffset={endDayOffset}&startInclusive={startInclusive}&endInclusive={endInclusive}"
    ) {
        fun createRoute(
            movieId: Long,
            movieTitle: String = "",
            date: String = "",
            timeSlot: String = "ALL",
            locationMode: String = "NONE",
            city: String = "",
            brand: String = "",
            timeFrom: String = "",
            timeTo: String = "",
            startDayOffset: Int? = null,
            endDayOffset: Int? = null,
            startInclusive: Boolean? = null,
            endInclusive: Boolean? = null
        ): String {
            val hasExactTime = timeFrom.isNotBlank() || timeTo.isNotBlank()
            if (date.isEmpty() && timeSlot == "ALL" && locationMode == "NONE" && city.isEmpty() && brand.isEmpty() && !hasExactTime) {
                return "showtime/$movieId?movieTitle=$movieTitle"
            }
            val encodedTitle = encodeParam(movieTitle)
            val encodedCity = encodeParam(city)
            val encodedBrand = encodeParam(brand)
            val base = "showtime/$movieId?movieTitle=$encodedTitle&date=$date&timeSlot=$timeSlot&locationMode=$locationMode&city=$encodedCity&brand=$encodedBrand"
            if (!hasExactTime) return base
            return "$base&timeFrom=${encodeParam(timeFrom)}&timeTo=${encodeParam(timeTo)}" +
                "&startDayOffset=${startDayOffset?.toString().orEmpty()}" +
                "&endDayOffset=${endDayOffset?.toString().orEmpty()}" +
                "&startInclusive=${startInclusive?.toString().orEmpty()}" +
                "&endInclusive=${endInclusive?.toString().orEmpty()}"
        }
    }

    object SeatSelection : Screen("seat_selection/{showtimeId}?cinemaId={cinemaId}&movieTitle={movieTitle}&cinemaName={cinemaName}&startTime={startTime}&basePrice={basePrice}") {
        fun createRoute(
            showtimeId: Long,
            cinemaId: Long = 0L,
            movieTitle: String = "",
            cinemaName: String = "",
            startTime: String = "",
            basePrice: String = "85000"
        ) = "seat_selection/$showtimeId?cinemaId=$cinemaId&movieTitle=$movieTitle&cinemaName=$cinemaName&startTime=$startTime&basePrice=$basePrice"
    }

    object FoodSelection : Screen("food_selection/{cinemaId}?showtimeId={showtimeId}&movieTitle={movieTitle}&cinemaName={cinemaName}&startTime={startTime}&seatNames={seatNames}&seatPrice={seatPrice}") {
        fun createRoute(
            cinemaId: Long,
            showtimeId: Long,
            movieTitle: String = "",
            cinemaName: String = "",
            startTime: String = "",
            seatNames: String = "",
            seatPrice: String = "0"
        ) = "food_selection/$cinemaId?showtimeId=$showtimeId&movieTitle=$movieTitle&cinemaName=$cinemaName&startTime=$startTime&seatNames=$seatNames&seatPrice=$seatPrice"
    }

    object Booking : Screen("booking/{showtimeId}?cinemaId={cinemaId}&movieTitle={movieTitle}&cinemaName={cinemaName}&startTime={startTime}&seatNames={seatNames}&seatPrice={seatPrice}&foodPrice={foodPrice}&foodSummary={foodSummary}&foodCart={foodCart}") {
        fun createRoute(
            showtimeId: Long,
            cinemaId: Long = 0L,
            movieTitle: String = "",
            cinemaName: String = "",
            startTime: String = "",
            seatNames: String = "",
            seatPrice: Long = 0L,
            foodPrice: Long = 0L,
            foodSummary: String = "",
            foodCart: Map<Long, Int> = emptyMap()
        ) = "booking/$showtimeId?cinemaId=$cinemaId&movieTitle=${encodeParam(movieTitle)}&cinemaName=${encodeParam(cinemaName)}&startTime=${encodeParam(startTime)}&seatNames=${encodeParam(seatNames)}&seatPrice=$seatPrice&foodPrice=$foodPrice&foodSummary=${encodeParam(foodSummary)}" +
            "&foodCart=${encodeParam(foodCart.entries.joinToString(",") { "${it.key}:${it.value}" })}"
    }

    object Payment : Screen("payment/{bookingId}?bookingCode={bookingCode}&amount={amount}&movieTitle={movieTitle}&cinemaName={cinemaName}&startTime={startTime}&seatNames={seatNames}") {
        fun createRoute(
            bookingId: Long,
            bookingCode: String = "",
            amount: Long = 0L,
            movieTitle: String = "",
            cinemaName: String = "",
            startTime: String = "",
            seatNames: String = ""
        ) = "payment/$bookingId?bookingCode=${encodeParam(bookingCode)}&amount=$amount&movieTitle=${encodeParam(movieTitle)}&cinemaName=${encodeParam(cinemaName)}&startTime=${encodeParam(startTime)}&seatNames=${encodeParam(seatNames)}"
    }

    object PaymentResult : Screen("payment_result/{bookingId}?bookingCode={bookingCode}&movieTitle={movieTitle}&amount={amount}&cinemaName={cinemaName}&roomName={roomName}&startTime={startTime}&seatNames={seatNames}") {
        fun createRoute(
            bookingId: Long,
            bookingCode: String = "",
            movieTitle: String = "",
            amount: Long = 0L,
            cinemaName: String = "",
            roomName: String = "",
            startTime: String = "",
            seatNames: String = ""
        ) = "payment_result/$bookingId?bookingCode=${encodeParam(bookingCode)}&movieTitle=${encodeParam(movieTitle)}&amount=$amount&cinemaName=${encodeParam(cinemaName)}&roomName=${encodeParam(roomName)}&startTime=${encodeParam(startTime)}&seatNames=${encodeParam(seatNames)}"
    }

    object TicketList : Screen("ticket_list")

    object TicketDetail : Screen("ticket_detail/{ticketId}") {
        fun createRoute(ticketId: Long) = "ticket_detail/$ticketId"
    }

    object Membership : Screen("membership")
    object VoucherList : Screen("voucher_list")
    object ProfileDetail : Screen("profile_detail")
    object HomeLocationSetup : Screen("home_location_setup")
    object Settings : Screen("settings")
    object TermsAndPolicies : Screen("terms_and_policies")

    object Review : Screen("review?movieId={movieId}&tab={tab}") {
        fun createRoute(movieId: Long = 0L, tab: String = "ALL"): String =
            "review?movieId=$movieId&tab=$tab"
    }

    object ReviewForm : Screen("review_form/{movieId}?movieTitle={movieTitle}&posterUrl={posterUrl}") {
        fun createRoute(movieId: Long, movieTitle: String = "", posterUrl: String = ""): String =
            "review_form/$movieId?movieTitle=${encodeParam(movieTitle)}&posterUrl=${encodeParam(posterUrl)}"
    }

    object MyReviews : Screen("my_reviews")

    object SupportList : Screen("support_list")

    object SupportForm : Screen("support_form?bookingCode={bookingCode}&requestId={requestId}") {
        fun createRoute(bookingCode: String = "", requestId: Long = 0L): String =
            "support_form?bookingCode=${encodeParam(bookingCode)}&requestId=$requestId"
    }

    object Faq : Screen("faq")

    object Notification : Screen("notification")

    object NotificationDetail : Screen("notification_detail/{notificationId}") {
        fun createRoute(notificationId: Long) = "notification_detail/$notificationId"
    }

    object OnboardingSurvey : Screen("onboarding_survey")
}

private fun encodeParam(value: String): String {
    if (value.isEmpty()) return ""
    return try {
        URLEncoder.encode(value, StandardCharsets.UTF_8.toString()).replace("+", "%20")
    } catch (_: Exception) {
        value
    }
}
