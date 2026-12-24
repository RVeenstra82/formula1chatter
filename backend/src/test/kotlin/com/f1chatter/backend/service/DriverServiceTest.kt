package com.f1chatter.backend.service

import com.f1chatter.backend.model.Constructor
import com.f1chatter.backend.model.Driver
import com.f1chatter.backend.model.Race
import com.f1chatter.backend.repository.ConstructorRepository
import com.f1chatter.backend.repository.DriverRepository
import com.f1chatter.backend.repository.RaceRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.data.repository.findByIdOrNull
import java.time.LocalDate
import java.time.LocalTime

class DriverServiceTest {

    private lateinit var driverRepository: DriverRepository
    private lateinit var raceRepository: RaceRepository
    private lateinit var constructorRepository: ConstructorRepository
    private lateinit var openF1ApiService: OpenF1ApiService
    private lateinit var driverService: DriverService

    @BeforeEach
    fun setUp() {
        driverRepository = mockk()
        raceRepository = mockk()
        constructorRepository = mockk(relaxed = true)
        openF1ApiService = mockk()
        driverService = DriverService(driverRepository, raceRepository, constructorRepository, openF1ApiService)
        mockkStatic("org.springframework.data.repository.CrudRepositoryExtensionsKt")
    }

    @Test
    fun `getActiveDriversForRace uses DB fallback for future race and limits to 2 per team`() {
        val raceId = "2025-01"
        val futureRace = sampleRace(raceId, LocalDate.now().plusDays(10))

        every { raceRepository.findByIdOrNull(raceId) } returns futureRace
        every { openF1ApiService.fetchActiveDriversForDate(any(), any()) } returns emptyList()

        val team = Constructor(id = "rb", name = "Red Bull Racing", nationality = "NL", url = "")
        val d1 = sampleDriver("mverstappen", "VER", "1", "Max", "Verstappen", team)
        val d2 = sampleDriver("sperez", "PER", "11", "Sergio", "Perez", team)
        val d3 = sampleDriver("reserve", "RES", "99", "Reserve", "Driver", team)
        every { driverRepository.findAll() } returns listOf(d1, d2, d3)

        val result = driverService.getActiveDriversForRace(raceId)

        // Only 2 per team should be returned
        assertEquals(2, result.size)
        // Ensure stable ordering by constructor then number then name
        assertEquals(listOf("mverstappen", "sperez"), result.map { it.id })
        verify(exactly = 0) { openF1ApiService.fetchActiveDriversForDate(any(), any()) }
    }

    @Test
    fun `getActiveDriversForRace uses OpenF1 list on race day`() {
        val raceId = "2025-02"
        val todayRace = sampleRace(raceId, LocalDate.now())
        every { raceRepository.findByIdOrNull(raceId) } returns todayRace

        val team = Constructor(id = "mer", name = "Mercedes", nationality = "DE", url = "")
        val d1 = sampleDriver("lhamilton", "HAM", "44", "Lewis", "Hamilton", team)
        val d2 = sampleDriver("grussell", "RUS", "63", "George", "Russell", team)
        every {
            openF1ApiService.fetchActiveDriversForDate(todayRace.date, constructorRepository)
        } returns listOf(d1, d2)

        val result = driverService.getActiveDriversForRace(raceId)

        assertEquals(2, result.size)
        assertEquals(setOf("lhamilton", "grussell"), result.map { it.id }.toSet())
        verify { openF1ApiService.fetchActiveDriversForDate(todayRace.date, constructorRepository) }
    }

    @Test
    fun `getActiveDriversForRace leaves out reserve drivers without a team`() {
        // The season driver list from Jolpica also contains rookies who only drove FP1. They
        // have no constructor and must not take up slots in the prediction dropdown.
        val raceId = "2026-03"
        val futureRace = sampleRace(raceId, LocalDate.now().plusDays(10))
        every { raceRepository.findByIdOrNull(raceId) } returns futureRace

        val team = Constructor(id = "rb", name = "RB F1 Team", nationality = "IT", url = "")
        val lawson = sampleDriver("lawson", "LAW", "30", "Liam", "Lawson", team)
        val hadjar = sampleDriver("hadjar", "HAD", "6", "Isack", "Hadjar", team)
        val fp1Rookie = sampleDriver("jak_crawford", "CRA", "34", "Jak", "Crawford", team = null)
        every { driverRepository.findAll() } returns listOf(fp1Rookie, lawson, hadjar)

        val result = driverService.getActiveDriversForRace(raceId)

        assertEquals(listOf("hadjar", "lawson"), result.map { it.id })
    }

    @Test
    fun `getActiveDriversForRace prefers race drivers over a reserve who stood in`() {
        // Jolpica's standings list every driver who started a race, so a team can have more
        // than two. Ranking on start number dropped Bearman (87) for stand-in Hirakawa (50);
        // the standings position is what actually tells a race seat from a one-off.
        val raceId = "2026-05"
        val futureRace = sampleRace(raceId, LocalDate.now().plusDays(10))
        every { raceRepository.findByIdOrNull(raceId) } returns futureRace

        val haas = Constructor(id = "haas", name = "Haas F1 Team", nationality = "US", url = "")
        val ocon = sampleDriver("ocon", "OCO", "31", "Esteban", "Ocon", haas, standingsPosition = 17)
        val bearman = sampleDriver("bearman", "BEA", "87", "Oliver", "Bearman", haas, standingsPosition = 13)
        val hirakawa = sampleDriver("ryo_hirakawa", "HIR", "50", "Ryo", "Hirakawa", haas, standingsPosition = 21)
        val camara = sampleDriver("rafael_camara", "CAM", "51", "Rafael", "Camara", haas, standingsPosition = 25)
        every { driverRepository.findAll() } returns listOf(ocon, hirakawa, camara, bearman)

        val result = driverService.getActiveDriversForRace(raceId)

        assertEquals(listOf("ocon", "bearman"), result.map { it.id })
    }

    @Test
    fun `getActiveDriversForRace keeps a stand-in driver reported by OpenF1`() {
        // OpenF1 reports who is actually at the track, so a substitute for an injured driver
        // must come through untouched even though the stored line-up disagrees.
        val raceId = "2026-04"
        val todayRace = sampleRace(raceId, LocalDate.now())
        every { raceRepository.findByIdOrNull(raceId) } returns todayRace

        val team = Constructor(id = "rb", name = "RB F1 Team", nationality = "IT", url = "")
        val hadjar = sampleDriver("hadjar", "HAD", "6", "Isack", "Hadjar", team)
        val standIn = sampleDriver("ryo_hirakawa", "HIR", "50", "Ryo", "Hirakawa", team)
        every { openF1ApiService.fetchActiveDriversForDate(todayRace.date, constructorRepository) } returns
            listOf(hadjar, standIn)

        val result = driverService.getActiveDriversForRace(raceId)

        assertEquals(setOf("hadjar", "ryo_hirakawa"), result.map { it.id }.toSet())
    }

    private fun sampleRace(id: String, date: LocalDate): Race {
        return Race(
            id = id,
            season = date.year,
            round = 1,
            raceName = "Sample GP",
            circuitId = "c1",
            circuitName = "C",
            country = "",
            locality = "",
            date = date,
            time = LocalTime.NOON,
            firstPlaceDriverId = null,
            secondPlaceDriverId = null,
            thirdPlaceDriverId = null,
            fastestLapDriverId = null,
            driverOfTheDayId = null,
            raceCompleted = false
        )
    }

    @Suppress("LongParameterList") // mirrors the Driver entity's own fields
    private fun sampleDriver(
        id: String,
        code: String,
        number: String,
        givenName: String,
        familyName: String,
        team: Constructor?,
        standingsPosition: Int? = null
    ) = Driver(
        id = id,
        code = code,
        permanentNumber = number,
        givenName = givenName,
        familyName = familyName,
        dateOfBirth = "",
        nationality = "",
        url = "",
        constructor = team,
        profilePictureUrl = null,
        standingsPosition = standingsPosition
    )
}
