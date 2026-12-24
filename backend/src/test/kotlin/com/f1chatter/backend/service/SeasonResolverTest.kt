package com.f1chatter.backend.service

import com.f1chatter.backend.repository.RaceRepository
import com.f1chatter.backend.util.F1SeasonUtils
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class SeasonResolverTest {

    private lateinit var raceRepository: RaceRepository
    private lateinit var seasonResolver: SeasonResolver

    private val calendarYear = F1SeasonUtils.getCurrentSeason()

    @BeforeEach
    fun setup() {
        raceRepository = mockk()
        seasonResolver = SeasonResolver(raceRepository)
    }

    @Test
    fun `uses the calendar year once that season has races`() {
        every { raceRepository.existsBySeason(calendarYear) } returns true

        assertEquals(calendarYear, seasonResolver.displaySeason())
        assertFalse(seasonResolver.isOffSeason())
    }

    @Test
    fun `falls back to the last season with data when the new calendar is unpublished`() {
        // The 1 January case: the year has rolled over but the F1 data provider
        // has not published the new calendar, so the new season holds no races.
        every { raceRepository.existsBySeason(calendarYear) } returns false
        every { raceRepository.findLatestSeason() } returns calendarYear - 1

        assertEquals(calendarYear - 1, seasonResolver.displaySeason())
        assertTrue(seasonResolver.isOffSeason())
    }

    @Test
    fun `does not skip back further than the most recent season held`() {
        every { raceRepository.existsBySeason(calendarYear) } returns false
        every { raceRepository.findLatestSeason() } returns calendarYear - 3

        assertEquals(calendarYear - 3, seasonResolver.displaySeason())
    }

    @Test
    fun `falls back to the calendar year on an empty database`() {
        every { raceRepository.existsBySeason(calendarYear) } returns false
        every { raceRepository.findLatestSeason() } returns null

        assertEquals(calendarYear, seasonResolver.displaySeason())
        assertFalse(seasonResolver.isOffSeason())
    }
}
