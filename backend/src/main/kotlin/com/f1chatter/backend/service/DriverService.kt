package com.f1chatter.backend.service

import com.f1chatter.backend.dto.DriverDto
import com.f1chatter.backend.model.Driver
import com.f1chatter.backend.repository.ConstructorRepository
import com.f1chatter.backend.repository.DriverRepository
import com.f1chatter.backend.repository.RaceRepository
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.util.NoSuchElementException

@Service
class DriverService(
    private val driverRepository: DriverRepository,
    private val raceRepository: RaceRepository,
    private val constructorRepository: ConstructorRepository,
    private val openF1ApiService: OpenF1ApiService
) {
    fun getAllDrivers(): List<DriverDto> {
        return driverRepository.findAll().map { mapToDto(it) }
    }

    fun getDriverById(id: String): DriverDto {
        val driver = driverRepository.findByIdOrNull(id)
            ?: throw NoSuchElementException("Driver not found with id: $id")

        return mapToDto(driver)
    }

    fun getActiveDriversForRace(raceId: String): List<DriverDto> {
        val race = raceRepository.findByIdOrNull(raceId)
            ?: throw NoSuchElementException("Race not found with id: $raceId")

        // Only hit OpenF1 on race day or later. For future dates, fall back to DB to keep UI fast.
        val participants = if (!race.date.isAfter(LocalDate.now())) {
            openF1ApiService.fetchActiveDriversForDate(race.date, constructorRepository)
        } else {
            emptyList()
        }

        // OpenF1 reports who is actually at the track, including any stand-in driver, so that
        // list is authoritative and needs no further filtering.
        if (participants.isNotEmpty()) {
            return participants.sortedWith(driverDisplayOrder).map { mapToDto(it) }
        }

        // Falling back to the stored line-up. The season driver list also contains reserve and
        // rookie FP1 drivers; they have no constructor, so drop them rather than letting them
        // share one "no team" slot in the dropdown.
        val allDrivers = driverRepository.findAll().toList()
        val racingDrivers = allDrivers.filter { it.constructor != null }
        val driversSource = racingDrivers.ifEmpty { allDrivers }

        // Keep at most two drivers per team. Picking them by start number is arbitrary and
        // drops a race driver as soon as a reserve stood in for a race, so rank on the
        // standings instead: a stand-in with one or two races always ends up further down.
        val perTeamCount = mutableMapOf<String?, Int>()
        val filtered = driversSource
            .sortedWith(raceSeatOrder)
            .filter { driver ->
                val teamId = driver.constructor?.id
                val count = perTeamCount.getOrDefault(teamId, 0)
                if (count < 2) {
                    perTeamCount[teamId] = count + 1
                    true
                } else {
                    false
                }
            }

        return filtered.sortedWith(driverDisplayOrder).map { mapToDto(it) }
    }

    /** Most likely to hold a race seat first; drivers outside the standings come last. */
    private val raceSeatOrder = compareBy<Driver>(
        { it.constructor?.name.orEmpty() },
        { it.standingsPosition ?: Int.MAX_VALUE },
        { it.permanentNumber?.toIntOrNull() ?: Int.MAX_VALUE },
        { it.familyName },
        { it.givenName }
    )

    private val driverDisplayOrder = compareBy<Driver>(
        { it.constructor?.name.orEmpty() },
        { it.permanentNumber?.toIntOrNull() ?: Int.MAX_VALUE },
        { it.familyName },
        { it.givenName }
    )

    private fun mapToDto(driver: Driver): DriverDto {
        return DriverDto(
            id = driver.id,
            code = driver.code,
            number = driver.permanentNumber,
            firstName = driver.givenName,
            lastName = driver.familyName,
            nationality = driver.nationality,
            constructorId = driver.constructor?.id,
            constructorName = driver.constructor?.name,
            profilePictureUrl = driver.profilePictureUrl
        )
    }
}
