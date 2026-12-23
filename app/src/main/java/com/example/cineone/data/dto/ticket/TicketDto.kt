package com.example.cineone.data.dto.ticket

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TicketDto(
    val ticketId: Long = 0L,
    val ticketCode: String = "",
    val movieTitle: String = "",
    val cinemaName: String = "",
    val roomName: String = "",
    val showDate: String? = null,
    val showTime: String? = null,
    val seatCodes: String = "",
    val totalAmount: Double = 0.0,
    val showDateTime: String? = null,
    @SerialName("showtime") val showtimeStart: String? = null,
)

@Serializable
data class TicketDetailDto(
    val ticketId: Long = 0L,
    val ticketCode: String = "",
    val movieTitle: String = "",
    val cinemaName: String = "",
    val roomName: String = "",
    val showDateTime: String = "",
    val seatCodes: String = "",
    val totalAmount: Double = 0.0,
    val qrCheckInCode: String = "",
)
