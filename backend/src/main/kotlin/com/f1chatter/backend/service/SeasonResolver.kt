package com.f1chatter.backend.service

import com.f1chatter.backend.repository.RaceRepository
import com.f1chatter.backend.util.F1SeasonUtils
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service

/**
 * Which season the app should *show*.
 *
 * This is deliberately not the same question as which season to *sync*.
 * The sync side asks for the calendar year, because that is the season it
 * should be trying to fetch. The read side cannot use the calendar year: on
 * 1 January the year rolls over while the new calendar has not been published
 * yet, which would empty the race list and wipe the previous season's
 * standings out of the UI until the new season appears.
 *
 * So: prefer the calendar year once it actually has races, and otherwise fall
 * back to the most recent season we hold data for.
 */
@Service
class SeasonResolver(
    private val raceRepository: RaceRepository
) {
    private val logger = KotlinLogging.logger {}

    fun displaySeason(): Int {
        val calendarYear = F1SeasonUtils.getCurrentSeason()

        if (raceRepository.existsBySeason(calendarYear)) {
            return calendarYear
        }

        val latestWithData = raceRepository.findLatestSeason()
        if (latestWithData == null) {
            logger.debug { "No races stored at all; falling back to calendar year $calendarYear" }
            return calendarYear
        }

        logger.debug {
            "Season $calendarYear has no races yet; showing latest season with data: $latestWithData"
        }
        return latestWithData
    }

    /** True when we are showing a past season because the current one has no calendar yet. */
    fun isOffSeason(): Boolean = displaySeason() != F1SeasonUtils.getCurrentSeason()
}
