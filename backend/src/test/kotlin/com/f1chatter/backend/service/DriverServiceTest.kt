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
        val d1 = sampleDriver("mverstappen", "VER", "1", "Max", "Verstappen", "NL", team)
        val d2 = sampleDriver("sperez", "PER", "11", "Sergio", "Perez", "MX", team)
        val d3 = sampleDriver("reserve", "RES", "99", "Reserve", "Driver", "", team)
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
        val d1 = sampleDriver("lhamilton", "HAM", "44", "Lewis", "Hamilton", "GB", team)
        val d2 = sampleDriver("grussell", "RUS", "63", "George", "Russell", "GB", team)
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
        val lawson = Driver(id = "lawson", code = "LAW", permanentNumber = "30", givenName = "Liam", familyName = "Lawson", dateOfBirth = "", nationality = "NZ", url = "", constructor = team, profilePictureUrl = null)
        val hadjar = Driver(id = "hadjar", code = "HAD", permanentNumber = "6", givenName = "Isack", familyName = "Hadjar", dateOfBirth = "", nationality = "FR", url = "", constructor = team, profilePictureUrl = null)
        val fp1Rookie = Driver(id = "jak_crawford", code = "CRA", permanentNumber = "34", givenName = "Jak", familyName = "Crawford", dateOfBirth = "", nationality = "US", url = "", constructor = null, profilePictureUrl = null)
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
        val ocon = Driver(id = "ocon", code = "OCO", permanentNumber = "31", givenName = "Esteban", familyName = "Ocon", dateOfBirth = "", nationality = "FR", url = "", constructor = haas, profilePictureUrl = null, standingsPosition = 17)
        val bearman = Driver(id = "bearman", code = "BEA", permanentNumber = "87", givenName = "Oliver", familyName = "Bearman", dateOfBirth = "", nationality = "GB", url = "", constructor = haas, profilePictureUrl = null, standingsPosition = 13)
        val hirakawa = Driver(id = "ryo_hirakawa", code = "HIR", permanentNumber = "50", givenName = "Ryo", familyName = "Hirakawa", dateOfBirth = "", nationality = "JP", url = "", constructor = haas, profilePictureUrl = null, standingsPosition = 21)
        val camara = Driver(id = "rafael_camara", code = "CAM", permanentNumber = "51", givenName = "Rafael", familyName = "Camara", dateOfBirth = "", nationality = "BR", url = "", constructor = haas, profilePictureUrl = null, standingsPosition = 25)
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
        val hadjar = Driver(id = "hadjar", code = "HAD", permanentNumber = "6", givenName = "Isack", familyName = "Hadjar", dateOfBirth = "", nationality = "FR", url = "", constructor = team, profilePictureUrl = null)
        val standIn = Driver(id = "ryo_hirakawa", code = "HIR", permanentNumber = "50", givenName = "Ryo", familyName = "Hirakawa", dateOfBirth = "", nationality = "JP", url = "", constructor = team, profilePictureUrl = null)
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
        nationality: String,
        team: Constructor
    ) = Driver(
        id = id,
        code = code,
        permanentNumber = number,
        givenName = givenName,
        familyName = familyName,
        dateOfBirth = "",
        nationality = nationality,
        url = "",
        constructor = team,
        profilePictureUrl = null
    )
}
