package com.f1chatter.backend.controller

import com.f1chatter.backend.dto.RaceDto
import com.f1chatter.backend.dto.SeasonInfoDto
import com.f1chatter.backend.service.RaceService
import com.f1chatter.backend.service.SeasonResolver
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/races")
class RaceController(
    private val raceService: RaceService,
    private val seasonResolver: SeasonResolver
) {
    private val logger = KotlinLogging.logger {}

    @GetMapping("/current-season")
    fun getCurrentSeasonRaces(): ResponseEntity<List<RaceDto>> {
        val races = raceService.getCurrentSeasonRaces()
        return ResponseEntity.ok(races)
    }

    /**
     * Which season the rest of the API is answering for, and whether that is a
     * past one because the current calendar has not been published yet. Lets
     * the UI label standings honestly instead of implying they are live.
     */
    @GetMapping("/season-info")
    fun getSeasonInfo(): ResponseEntity<SeasonInfoDto> =
        ResponseEntity.ok(
            SeasonInfoDto(
                season = seasonResolver.displaySeason(),
                isOffSeason = seasonResolver.isOffSeason()
            )
        )

    @GetMapping("/upcoming")
    fun getUpcomingRaces(): ResponseEntity<List<RaceDto>> {
        val races = raceService.getUpcomingRaces()
        return ResponseEntity.ok(races)
    }

    @GetMapping("/next")
    fun getNextRace(): ResponseEntity<RaceDto> {
        val race = raceService.getNextRace()
        return if (race != null) {
            ResponseEntity.ok(race)
        } else {
            ResponseEntity.notFound().build()
        }
    }

    @GetMapping("/{id}")
    fun getRaceById(@PathVariable id: String): ResponseEntity<RaceDto> {
        return try {
            val race = raceService.getRaceById(id)
            ResponseEntity.ok(race)
        } catch (e: Exception) {
            logger.debug(e) { "No race found for id $id" }
            ResponseEntity.notFound().build()
        }
    }
}
