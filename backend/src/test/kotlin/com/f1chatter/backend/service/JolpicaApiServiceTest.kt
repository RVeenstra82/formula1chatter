package com.f1chatter.backend.service

import com.f1chatter.backend.model.Constructor
import com.f1chatter.backend.model.Driver
import com.f1chatter.backend.model.Race
import com.f1chatter.backend.repository.ApiCacheRepository
import com.f1chatter.backend.repository.ConstructorRepository
import com.f1chatter.backend.repository.DriverRepository
import com.f1chatter.backend.repository.RaceRepository
import com.f1chatter.backend.repository.SprintRaceRepository
import com.fasterxml.jackson.databind.ObjectMapper
import io.mockk.CapturingSlot
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.data.repository.findByIdOrNull
import org.springframework.web.client.RestTemplate
import java.time.LocalDate
import java.time.LocalTime

class JolpicaApiServiceTest {

    private lateinit var restTemplate: RestTemplate
    private lateinit var objectMapper: ObjectMapper
    private lateinit var raceRepository: RaceRepository
    private lateinit var sprintRaceRepository: SprintRaceRepository
    private lateinit var driverRepository: DriverRepository
    private lateinit var constructorRepository: ConstructorRepository
    private lateinit var apiCacheRepository: ApiCacheRepository
    private lateinit var service: JolpicaApiService

    @BeforeEach
    fun setup() {
        restTemplate = mockk()
        objectMapper = ObjectMapper()
        raceRepository = mockk(relaxed = true)
        sprintRaceRepository = mockk(relaxed = true)
        driverRepository = mockk(relaxed = true)
        constructorRepository = mockk(relaxed = true)
        apiCacheRepository = mockk(relaxed = true)
        service = JolpicaApiService(
            restTemplate,
            objectMapper,
            raceRepository,
            sprintRaceRepository,
            driverRepository,
            constructorRepository,
            apiCacheRepository,
            baseUrl = "https://api.ergast.com/api/f1",
            requestsPerSecond = 1000,
            maxRetries = 0
        )
        mockkStatic("org.springframework.data.repository.CrudRepositoryExtensionsKt")
    }

    @Test
    fun `fetchCurrentSeasonRaces saves returned races`() {
        every { raceRepository.findBySeason(any()) } returns emptyList()
        every { raceRepository.save(any<Race>()) } answers { firstArg() }

        val races = listOf(
            mapOf(
                "round" to "1",
                "raceName" to "Test GP",
                "Circuit" to mapOf("circuitId" to "c1", "circuitName" to "C1"),
                "date" to LocalDate.now().toString(),
                "time" to "12:00:00Z",
                "circuit" to "ignored",
                "Location" to "ignored",
                "Circuit" to mapOf(
                    "circuitId" to "c1",
                    "circuitName" to "C1",
                    "Location" to mapOf("locality" to "City", "country" to "Country")
                )
            )
        )
        val response = mapOf(
            "MRData" to mapOf(
                "RaceTable" to mapOf(
                    "Races" to races
                )
            )
        )
        every { restTemplate.getForObject(any<String>(), Map::class.java) } returns response

        val raceSlot: CapturingSlot<Race> = slot()
        every { raceRepository.save(capture(raceSlot)) } answers { raceSlot.captured }

        service.fetchCurrentSeasonRaces()

        verify { raceRepository.save(any<Race>()) }
        val saved = raceSlot.captured
        assertEquals("Test GP", saved.raceName)
        assertEquals("c1", saved.circuitId)
    }

    @Test
    fun `fetchDriversForSeason imports drivers constructors and assigns`() {
        every { driverRepository.findAll() } returns emptyList() andThen listOf(
            Driver(
                id = "max",
                code = "VER",
                permanentNumber = "1",
                givenName = "Max",
                familyName = "Verstappen",
                dateOfBirth = "1997-09-30",
                nationality = "Dutch",
                url = ""
            ),
            Driver(
                id = "sergio",
                code = "PER",
                permanentNumber = "11",
                givenName = "Sergio",
                familyName = "Perez",
                dateOfBirth = "1990-01-26",
                nationality = "Mexican",
                url = ""
            )
        )
        every { constructorRepository.findAll() } returns emptyList()

        every { restTemplate.getForObject(any<String>(), Map::class.java) } returnsMany listOf(
            driversResponse(),
            constructorsResponse(),
            standingsResponse()
        )

        val savedDrivers = mutableListOf<Driver>()
        every { driverRepository.save(capture(savedDrivers)) } answers { firstArg() }
        every { constructorRepository.save(any<Constructor>()) } answers { firstArg() }
        every { driverRepository.findByIdOrNull(any()) } answers {
            savedDrivers.find { driver -> driver.id == secondArg<String>() }
        }
        every { constructorRepository.findByIdOrNull("rb") } returns
            Constructor("rb", "Red Bull Racing", "Austrian", "")

        service.fetchDriversForSeason(2024)

        // two drivers saved and assigned
        verify(atLeast = 2) { driverRepository.save(any<Driver>()) }
        // after assignment, constructor on driver should be set
        assertEquals("rb", savedDrivers.first().constructor?.id)
    }

    @Test
    fun `fetchDriversForSeason follows pagination so no driver is dropped`() {
        // Jolpica caps a page at 30 drivers while a season can list more, so the importer
        // must keep paging; otherwise the tail of the alphabet (Verstappen) never arrives.
        every { driverRepository.findAll() } returns emptyList()
        every { constructorRepository.findAll() } returns emptyList()

        fun driver(id: String, given: String, family: String) = mapOf(
            "driverId" to id,
            "code" to family.take(3).uppercase(),
            "permanentNumber" to "1",
            "givenName" to given,
            "familyName" to family,
            "dateOfBirth" to "1997-09-30",
            "nationality" to "Dutch",
            "url" to ""
        )

        fun driverPage(total: String, drivers: List<Map<String, String>>) = mapOf(
            "MRData" to mapOf(
                "total" to total,
                "DriverTable" to mapOf("Drivers" to drivers)
            )
        )

        val emptyConstructors = mapOf(
            "MRData" to mapOf("ConstructorTable" to mapOf("Constructors" to emptyList<Map<*, *>>()))
        )
        val emptyStandings = mapOf(
            "MRData" to mapOf("StandingsTable" to mapOf("StandingsLists" to emptyList<Map<*, *>>()))
        )

        every { restTemplate.getForObject(any<String>(), Map::class.java) } returnsMany listOf(
            driverPage("3", listOf(driver("albon", "Alexander", "Albon"), driver("norris", "Lando", "Norris"))),
            driverPage("3", listOf(driver("max_verstappen", "Max", "Verstappen"))),
            emptyConstructors,
            emptyStandings
        )

        val savedDrivers = mutableListOf<Driver>()
        every { driverRepository.save(capture(savedDrivers)) } answers { firstArg() }

        service.fetchDriversForSeason(2026, forceRefresh = true)

        assertEquals(
            listOf("albon", "norris", "max_verstappen"),
            savedDrivers.map { it.id }
        )
    }

    @Test
    fun `fetchDriversForSeason keeps the profile picture of an existing driver`() {
        // The sync used to delete and recreate every driver, throwing away the OpenF1
        // headshot we fetched separately.
        val existing = Driver(
            id = "norris",
            code = "NOR",
            permanentNumber = "4",
            givenName = "Lando",
            familyName = "Norris",
            dateOfBirth = "1999-11-13",
            nationality = "British",
            url = ""
        )
        existing.profilePictureUrl = "https://example.test/norris.png"

        every { driverRepository.findAll() } returns listOf(existing)
        every { constructorRepository.findAll() } returns emptyList()

        val driversResponse = mapOf(
            "MRData" to mapOf(
                "DriverTable" to mapOf(
                    "Drivers" to listOf(
                        mapOf(
                            "driverId" to "norris",
                            "code" to "NOR",
                            "permanentNumber" to "4",
                            "givenName" to "Lando",
                            "familyName" to "Norris",
                            "dateOfBirth" to "1999-11-13",
                            "nationality" to "British",
                            "url" to ""
                        )
                    )
                )
            )
        )
        val emptyConstructors = mapOf(
            "MRData" to mapOf("ConstructorTable" to mapOf("Constructors" to emptyList<Map<*, *>>()))
        )
        val emptyStandings = mapOf(
            "MRData" to mapOf("StandingsTable" to mapOf("StandingsLists" to emptyList<Map<*, *>>()))
        )

        every { restTemplate.getForObject(any<String>(), Map::class.java) } returnsMany listOf(
            driversResponse,
            emptyConstructors,
            emptyStandings
        )

        val savedDrivers = mutableListOf<Driver>()
        every { driverRepository.save(capture(savedDrivers)) } answers { firstArg() }

        service.fetchDriversForSeason(2026, forceRefresh = true)

        assertEquals("https://example.test/norris.png", savedDrivers.single().profilePictureUrl)
        verify(exactly = 0) { driverRepository.deleteAll(any<List<Driver>>()) }
    }

    @Test
    fun `fetchDriversForSeason removes drivers that are no longer in the season line-up`() {
        // A duplicate row created from OpenF1 under a non-Jolpica id must not linger, because
        // predictions on that id can never match a race result.
        val stale = Driver(
            id = "nhulkenberg",
            code = "HUL",
            permanentNumber = "27",
            givenName = "Nico",
            familyName = "Hulkenberg",
            dateOfBirth = "",
            nationality = "",
            url = ""
        )

        every { driverRepository.findAll() } returns listOf(stale)
        every { constructorRepository.findAll() } returns emptyList()

        val driversResponse = mapOf(
            "MRData" to mapOf(
                "DriverTable" to mapOf(
                    "Drivers" to listOf(
                        mapOf(
                            "driverId" to "hulkenberg",
                            "code" to "HUL",
                            "permanentNumber" to "27",
                            "givenName" to "Nico",
                            "familyName" to "Hülkenberg",
                            "dateOfBirth" to "1987-08-19",
                            "nationality" to "German",
                            "url" to ""
                        )
                    )
                )
            )
        )
        val emptyConstructors = mapOf(
            "MRData" to mapOf("ConstructorTable" to mapOf("Constructors" to emptyList<Map<*, *>>()))
        )
        val emptyStandings = mapOf(
            "MRData" to mapOf("StandingsTable" to mapOf("StandingsLists" to emptyList<Map<*, *>>()))
        )

        every { restTemplate.getForObject(any<String>(), Map::class.java) } returnsMany listOf(
            driversResponse,
            emptyConstructors,
            emptyStandings
        )

        val deleted = slot<List<Driver>>()
        every { driverRepository.save(any<Driver>()) } answers { firstArg() }
        every { driverRepository.deleteAll(capture(deleted)) } returns Unit

        service.fetchDriversForSeason(2026, forceRefresh = true)

        assertEquals(listOf("nhulkenberg"), deleted.captured.map { it.id })
    }

    @Test
    fun `fetchDriversForSeason does not prune when a page failed`() {
        // A partial fetch must never be mistaken for "these drivers no longer exist".
        val existing = Driver(
            id = "norris",
            code = "NOR",
            permanentNumber = "4",
            givenName = "Lando",
            familyName = "Norris",
            dateOfBirth = "1999-11-13",
            nationality = "British",
            url = ""
        )

        every { driverRepository.findAll() } returns listOf(existing)
        every { constructorRepository.findAll() } returns emptyList()

        val firstPage = mapOf(
            "MRData" to mapOf(
                "total" to "3",
                "DriverTable" to mapOf(
                    "Drivers" to listOf(
                        mapOf(
                            "driverId" to "albon",
                            "code" to "ALB",
                            "permanentNumber" to "23",
                            "givenName" to "Alexander",
                            "familyName" to "Albon",
                            "dateOfBirth" to "1996-03-23",
                            "nationality" to "Thai",
                            "url" to ""
                        )
                    )
                )
            )
        )
        val emptyConstructors = mapOf(
            "MRData" to mapOf("ConstructorTable" to mapOf("Constructors" to emptyList<Map<*, *>>()))
        )
        val emptyStandings = mapOf(
            "MRData" to mapOf("StandingsTable" to mapOf("StandingsLists" to emptyList<Map<*, *>>()))
        )

        every { restTemplate.getForObject(any<String>(), Map::class.java) } returnsMany listOf(
            firstPage,
            null, // second page fails
            emptyConstructors,
            emptyStandings
        )
        every { driverRepository.save(any<Driver>()) } answers { firstArg() }

        service.fetchDriversForSeason(2026, forceRefresh = true)

        verify(exactly = 0) { driverRepository.deleteAll(any<List<Driver>>()) }
    }

    @Test
    fun `updateRaceResults fills podium and fastest lap and marks completed`() {
        val race = Race(
            id = "2024-1",
            season = 2024,
            round = 1,
            raceName = "Test GP",
            circuitId = "c1",
            circuitName = "C1",
            country = "",
            locality = "",
            date = LocalDate.now(),
            time = LocalTime.NOON,
            firstPlaceDriverId = null,
            secondPlaceDriverId = null,
            thirdPlaceDriverId = null,
            fastestLapDriverId = null,
            driverOfTheDayId = null,
            raceCompleted = false
        )
        every { raceRepository.findByIdOrNull("2024-1") } returns race

        val results = listOf(
            mapOf("Driver" to mapOf("driverId" to "d1"), "FastestLap" to mapOf("rank" to "1")),
            mapOf("Driver" to mapOf("driverId" to "d2")),
            mapOf("Driver" to mapOf("driverId" to "d3"))
        )
        val response = mapOf(
            "MRData" to mapOf(
                "RaceTable" to mapOf(
                    "Races" to listOf(mapOf("Results" to results))
                )
            )
        )
        every { restTemplate.getForObject(any<String>(), Map::class.java) } returns response
        every { raceRepository.save(any<Race>()) } answers { firstArg() }

        service.updateRaceResults("2024-1")

        verify { raceRepository.save(any()) }
    }

    private fun driversResponse() = mapOf(
        "MRData" to mapOf(
            "DriverTable" to mapOf(
                "Drivers" to listOf(
                    mapOf(
                        "driverId" to "max",
                        "code" to "VER",
                        "permanentNumber" to "1",
                        "givenName" to "Max",
                        "familyName" to "Verstappen",
                        "dateOfBirth" to "1997-09-30",
                        "nationality" to "Dutch",
                        "url" to ""
                    ),
                    mapOf(
                        "driverId" to "sergio",
                        "code" to "PER",
                        "permanentNumber" to "11",
                        "givenName" to "Sergio",
                        "familyName" to "Perez",
                        "dateOfBirth" to "1990-01-26",
                        "nationality" to "Mexican",
                        "url" to ""
                    )
                )
            )
        )
    )

    private fun constructorsResponse() = mapOf(
        "MRData" to mapOf(
            "ConstructorTable" to mapOf(
                "Constructors" to listOf(
                    mapOf(
                        "constructorId" to "rb",
                        "name" to "Red Bull Racing",
                        "nationality" to "Austrian",
                        "url" to ""
                    )
                )
            )
        )
    )

    private fun standingsResponse() = mapOf(
        "MRData" to mapOf(
            "StandingsTable" to mapOf(
                "StandingsLists" to listOf(
                    mapOf(
                        "DriverStandings" to listOf(
                            mapOf(
                                "Driver" to mapOf("driverId" to "max"),
                                "Constructors" to listOf(mapOf("constructorId" to "rb"))
                            ),
                            mapOf(
                                "Driver" to mapOf("driverId" to "sergio"),
                                "Constructors" to listOf(mapOf("constructorId" to "rb"))
                            )
                        )
                    )
                )
            )
        )
    )
}
