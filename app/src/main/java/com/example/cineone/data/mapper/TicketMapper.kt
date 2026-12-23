package com.example.cineone.data.mapper

import com.example.cineone.data.dto.ticket.TicketDetailDto
import com.example.cineone.data.dto.ticket.TicketDto
import com.example.cineone.domain.model.Ticket
import com.example.cineone.domain.model.TicketDetail
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

private val ticketDateTime = DateTimeFormatter.ofPattern("HH:mm - dd/MM/uuuu", Locale.ROOT)
    .withResolverStyle(ResolverStyle.STRICT)
private val ticketDate = DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.ROOT)
private val ticketTime = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

// Các bản API cũ có showDateTime và showtime nhưng thiếu trường showTime.
private fun TicketDto.combinedShowtime(): LocalDateTime? =
    showDateTime?.let { runCatching { LocalDateTime.parse(it.trim(), ticketDateTime) }.getOrNull() }
        ?: showtimeStart?.let { runCatching { LocalDateTime.parse(it.trim().replace(' ', 'T')) }.getOrNull() }

fun TicketDto.toDomain(): Ticket {
    val date = showDate?.trim()?.takeIf { it.isNotEmpty() }
    val time = showTime?.let { runCatching { LocalTime.parse(it.trim()) }.getOrNull() }
    val fallback = if (date == null || time == null) combinedShowtime() else null
    return Ticket(
        ticketId = ticketId,
        ticketCode = ticketCode,
        movieTitle = movieTitle,
        cinemaName = cinemaName,
        roomName = roomName,
        showDate = date ?: fallback?.format(ticketDate).orEmpty(),
        showTime = (time ?: fallback?.toLocalTime())?.format(ticketTime).orEmpty(),
        seatCodes = seatCodes
    )
}

fun TicketDetailDto.toDomain(): TicketDetail = TicketDetail(
    ticketId = ticketId,
    ticketCode = ticketCode,
    movieTitle = movieTitle,
    cinemaName = cinemaName,
    roomName = roomName,
    showDateTime = showDateTime,
    seatCodes = seatCodes,
    totalAmount = totalAmount,
    qrCheckInCode = qrCheckInCode
)
