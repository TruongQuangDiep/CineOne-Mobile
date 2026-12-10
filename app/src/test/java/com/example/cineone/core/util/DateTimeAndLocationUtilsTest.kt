package com.example.cineone.core.util

import com.example.cineone.domain.model.Cinema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class DateTimeAndLocationUtilsTest {

    @Test
    fun dateTimeUtils_formatsReleaseDateAndTimeCorrectly() {
        assertEquals("25/12/2026", DateTimeUtils.formatReleaseDate("2026-12-25"))
        assertEquals("25/12/2026", DateTimeUtils.formatReleaseDate("2026-12-25T10:30:00"))
        assertEquals("Đang cập nhật", DateTimeUtils.formatReleaseDate(""))
        assertEquals("Đang cập nhật", DateTimeUtils.formatReleaseDate(null))
        assertEquals("invalid-date", DateTimeUtils.formatReleaseDate("invalid-date"))

        assertEquals("19:30", DateTimeUtils.formatTime("2026-12-10T19:30:00"))
        assertEquals("21:05", DateTimeUtils.formatTime("2026-12-10T21:05"))
        assertEquals("", DateTimeUtils.formatTime(null))

        assertEquals("19:00 - 11/12/2026", DateTimeUtils.formatShowtimeDateTime("2026-12-11T19:00:00"))
        assertEquals("19:00 - 11/12/2026", DateTimeUtils.formatShowtimeDateTime("2026-12-11T19:00"))
        assertEquals("Hôm nay", DateTimeUtils.formatShowtimeDateTime("", fallback = "Hôm nay"))
        assertEquals("20:00 - Hôm nay", DateTimeUtils.formatShowtimeDateTime("20:00 - Hôm nay"))
    }

    @Test
    fun dateTimeUtils_parseShowtimeAndUpcomingChecks() {
        val now = LocalDateTime.of(2026, 12, 10, 21, 9, 0)

        assertEquals(
            LocalDateTime.of(2026, 12, 10, 21, 30, 0),
            DateTimeUtils.parseShowtimeStartDateTime("2026-12-10T21:30:00")
        )
        assertEquals(
            LocalDateTime.of(2026, 12, 10, 21, 30, 0),
            DateTimeUtils.parseShowtimeStartDateTime("2026-12-10T21:30")
        )
        assertNull(DateTimeUtils.parseShowtimeStartDateTime("not-a-datetime"))

        assertFalse(DateTimeUtils.isShowtimeUpcoming("2026-12-10T19:00:00", "OPEN", now))
        assertFalse(DateTimeUtils.isShowtimeUpcoming("2026-12-10T21:09:00", "OPEN", now))
        assertTrue(DateTimeUtils.isShowtimeUpcoming("2026-12-10T21:09:01", "OPEN", now))
        assertFalse(DateTimeUtils.isShowtimeUpcoming("2026-12-10T22:00:00", "CLOSED", now))
        assertFalse(DateTimeUtils.isShowtimeUpcoming("2026-12-10T22:00:00", "CANCELLED", now))
        assertTrue(DateTimeUtils.isShowtimeUpcoming("2026-12-10T22:00:00", "", now))
    }

    @Test
    fun timeSlotFilter_fromCodeAndMatches() {
        assertEquals(TimeSlotFilter.ALL, TimeSlotFilter.fromCode(null))
        assertEquals(TimeSlotFilter.ALL, TimeSlotFilter.fromCode("UNKNOWN"))
        assertEquals(TimeSlotFilter.SLOT_17_21, TimeSlotFilter.fromCode("slot_17_21"))

        assertTrue(TimeSlotFilter.ALL.matches("2026-12-10T01:00:00"))
        assertTrue(TimeSlotFilter.SLOT_8_12.matches("2026-12-10T08:00:00"))
        assertTrue(TimeSlotFilter.SLOT_8_12.matches("2026-12-10T12:00:00"))
        assertFalse(TimeSlotFilter.SLOT_8_12.matches("2026-12-10T12:01:00"))
        assertTrue(TimeSlotFilter.SLOT_12_17.matches("2026-12-10T14:30:00"))
        assertTrue(TimeSlotFilter.SLOT_17_21.matches("2026-12-10T19:15:00"))
        assertTrue(TimeSlotFilter.SLOT_21_24.matches("2026-12-10T23:59:00"))
    }

    @Test
    fun exactTimeRangeFilter_labelsRelevantDatesAndMatching() {
        val bothBounds = ExactTimeRangeFilter(from = "18:00", to = "21:30")
        assertEquals("18:00 - 21:30", bothBounds.displayLabel())
        assertEquals(listOf("2026-12-10"), bothBounds.relevantDates("2026-12-10"))
        assertTrue(bothBounds.matches("2026-12-10T18:00:00", "2026-12-10"))
        assertFalse(bothBounds.matches("2026-12-10T21:31:00", "2026-12-10"))

        val afterOnly = ExactTimeRangeFilter(from = "20:00", startInclusive = false)
        assertEquals("Sau 20:00", afterOnly.displayLabel())
        assertFalse(afterOnly.matches("2026-12-10T20:00:00", "2026-12-10"))
        assertTrue(afterOnly.matches("2026-12-10T20:05:00", "2026-12-10"))

        val beforeOnly = ExactTimeRangeFilter(to = "12:00", endInclusive = false)
        assertEquals("Trước 12:00", beforeOnly.displayLabel())

        val overnight = ExactTimeRangeFilter(from = "23:00", to = "01:00")
        assertEquals(listOf("2026-12-10", "2026-12-11"), overnight.relevantDates("2026-12-10"))
        assertTrue(overnight.matches("2026-12-11T00:30:00", "2026-12-10"))
        assertFalse(overnight.matches("2026-12-10T00:30:00", "2026-12-10"))
    }

    @Test
    fun locationUtils_distanceNormalizationAndAreaExtraction() {
        assertEquals(0.0, LocationUtils.calculateDistanceKm(10.77, 106.70, 10.77, 106.70), 0.0001)
        val hcmToHanoi = LocationUtils.calculateDistanceKm(10.7769, 106.7009, 21.0285, 105.8542)
        assertTrue("Expected HCM-HN distance ~1130-1170 km, got $hcmToHanoi", hcmToHanoi in 1100.0..1200.0)

        assertEquals("2.5km", LocationUtils.formatDistanceKm(2.54))
        assertEquals("", LocationUtils.formatDistanceKm(null))
        assertEquals("", LocationUtils.formatDistanceKm(-1.0))

        assertEquals("cgv dong da, ha noi", LocationUtils.normalizeSearchText("  CGV Đống Đa, Hà Nội  "))

        assertEquals("ho chi minh", LocationUtils.normalizeCityKey("TP.HCM"))
        assertEquals("ho chi minh", LocationUtils.normalizeCityKey("Sài Gòn"))
        assertEquals("ha noi", LocationUtils.normalizeCityKey("HN"))
        assertEquals("ba ria vung tau", LocationUtils.normalizeCityKey("BRVT"))

        assertEquals("TP. Hồ Chí Minh", LocationUtils.formatStandardCityName("tphcm"))
        assertEquals("Hà Nội", LocationUtils.formatStandardCityName("ha noi"))
        assertEquals("Đà Nẵng", LocationUtils.formatStandardCityName("TP Đà Nẵng"))

        val cinema = Cinema(
            cinemaId = 1L,
            name = "CGV VivoCity",
            address = "1058 Nguyễn Văn Linh, Tân Phong, Quận 7, TP.HCM",
            city = "TP. Hồ Chí Minh"
        )
        assertEquals("7", LocationUtils.extractAreaBracket(cinema))
    }

    @Test
    fun currencyUtils_formatsVnd() {
        assertEquals("0đ", CurrencyUtils.formatVnd(0))
        val formatted85k = CurrencyUtils.formatVnd(85000)
        assertTrue(formatted85k.endsWith("đ"))
        assertEquals("85000đ", formatted85k.replace(".", "").replace(",", ""))

        val formatted1m = CurrencyUtils.formatVnd(1250000L)
        assertTrue(formatted1m.endsWith("đ"))
        assertEquals("1250000đ", formatted1m.replace(".", "").replace(",", ""))
    }
}
