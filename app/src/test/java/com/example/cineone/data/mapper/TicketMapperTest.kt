package com.example.cineone.data.mapper

import com.example.cineone.data.dto.ticket.TicketDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class TicketMapperTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun legacyHistoryWithoutShowTimeUsesTheSameTimeAsTicketDetail() {
        val ticket = json.decodeFromString<TicketDto>(
            """{"showDate":"11/12/2026","showDateTime":"09:05 - 11/12/2026","showtime":"2026-12-11 09:05:00"}"""
        ).toDomain()

        assertEquals("09:05", ticket.showTime)
        assertEquals("11/12/2026", ticket.showDate)
    }

    @Test
    fun explicitTimeTakesPriorityAndKeepsMidnight() {
        val ticket = json.decodeFromString<TicketDto>(
            """{"showTime":"00:00:00","showDate":"11/12/2026","showtime":"2026-12-11 09:05:00"}"""
        ).toDomain()

        assertEquals("00:00", ticket.showTime)
    }

    @Test
    fun rawShowtimeCanSupplyBothFieldsWithoutTimezoneConversion() {
        for (start in listOf("2026-12-11 19:30:00", "2026-12-11T19:30:00")) {
            val ticket = json.decodeFromString<TicketDto>(
                """{"showTime":null,"showDateTime":"","showtime":"$start"}"""
            ).toDomain()
            assertEquals("19:30", ticket.showTime)
            assertEquals("11/12/2026", ticket.showDate)
        }
    }

    @Test
    fun missingOrInvalidTimesNeverBecomeMidnight() {
        val ticket = TicketDto(showDate = "11/12/2026", showTime = "25:99", showDateTime = "- 11/12/2026").toDomain()
        assertEquals("", ticket.showTime)
        assertEquals("11/12/2026", ticket.showDate)
        assertEquals("", TicketDto().toDomain().showTime)
    }
}
