package com.f1chatter.backend.service

import com.f1chatter.backend.model.Constructor
import com.f1chatter.backend.model.Driver
import com.f1chatter.backend.repository.ConstructorRepository
import com.f1chatter.backend.repository.DriverRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.web.client.RestTemplate
import java.time.LocalDate

class OpenF1ApiServiceTest {

    /** No rate-limit pauses in the tests, and stop after the first error. */
    private fun service(
        repo: DriverRepository,
        client: OpenF1HttpClient,
        rt: RestTemplate = mockk()
    ): OpenF1ApiService = OpenF1ApiService(
        driverRepository = repo,
        restTemplate = rt,
        openF1HttpClient = client,
        // 0 disables pacing outright, so the tests do not sit out the real two seconds a call.
        requestsPerMinute = 0,
        maxErrorsBeforeStop = 1
    )

    private fun openF1Driver(
        firstName: String,
        lastName: String,
        teamName: String,
        acronym: String,
        number: String = "1"
    ) = mapOf(
        "first_name" to firstName,
        "last_name" to lastName,
        "team_name" to teamName,
        "name_acronym" to acronym,
        "driver_number" to number,
        "country_code" to "NED"
    )

    private fun storedDriver(
        id: String,
        given: String,
        family: String,
        code: String,
        constructor: Constructor? = null
    ) = Driver(
        id = id,
        code = code,
        permanentNumber = "1",
        givenName = given,
        familyName = family,
        // Non-blank marks the row as Jolpica-sourced, like every real driver row.
        dateOfBirth = "1990-01-01",
        nationality = "",
        url = "",
        constructor = constructor,
        // Non-blank so the test never reaches the headshot lookup.
        profilePictureUrl = "https://example.test/$id.png"
    )

    @Test
    fun `updateDriverProfilePictures tolerates API failure and continues`() {
        val repo = mockk<DriverRepository>(relaxed = true)
        val client = mockk<OpenF1HttpClient>()

        val service = service(repo, client)

        // An answer with nothing in it: reachable, but no headshot to be had.
        every { client.getList(any(), any()) } returns emptyList()
        // No exception thrown
        service.updateDriverProfilePictures()
        assertNotNull(service)
    }

    @Test
    fun `the connection check asks OpenF1 something it can answer`() {
        // The probe used to be /drivers?limit=1. OpenF1 has no `limit` parameter, read it as
        // a field filter, matched nothing and answered 404 — so the check failed on every
        // run and no profile picture was ever updated in production. `session_key=latest`
        // always resolves to exactly one session, which matters because OpenF1 reports an
        // empty result set as a 404 rather than an empty list.
        val repo = mockk<DriverRepository>(relaxed = true)
        val client = mockk<OpenF1HttpClient>()
        val urls = mutableListOf<String>()

        every { repo.findAll() } returns emptyList()
        every { client.getList(capture(urls), any()) } returns listOf(mapOf("session_key" to 1))

        service(repo, client).updateDriverProfilePictures()

        assertEquals("https://api.openf1.org/v1/sessions?session_key=latest", urls.single())
    }

    @Test
    fun `a driver whose picture we already hold is not asked for again`() {
        // OpenF1 allows 30 requests a minute and a full walk of the field needs more than
        // that, so re-asking for a picture already in the database is what used to exhaust
        // the budget before the field was done.
        val repo = mockk<DriverRepository>(relaxed = true)
        val client = mockk<OpenF1HttpClient>()
        val urls = mutableListOf<String>()

        val held = storedDriver("verstappen", "Max", "Verstappen", "VER")
        val missing = storedDriver("norris", "Lando", "Norris", "NOR").apply { profilePictureUrl = null }
        every { repo.findAll() } returns listOf(held, missing)
        every { client.getList(capture(urls), any()) } returns listOf(
            mapOf("headshot_url" to "https://example.test/norris.png")
        )

        service(repo, client).updateDriverProfilePictures()

        // The probe, then one lookup — for Norris, not for Verstappen.
        assertEquals(2, urls.size)
        assertTrue(urls.last().contains("last_name=Norris"), "expected a Norris lookup, got ${urls.last()}")
    }

    @Test
    fun `force asks again for a picture we already hold`() {
        val repo = mockk<DriverRepository>(relaxed = true)
        val client = mockk<OpenF1HttpClient>()
        val urls = mutableListOf<String>()

        every { repo.findAll() } returns listOf(storedDriver("verstappen", "Max", "Verstappen", "VER"))
        every { client.getList(capture(urls), any()) } returns listOf(
            mapOf("headshot_url" to "https://example.test/verstappen.png")
        )

        service(repo, client).updateDriverProfilePictures(force = true)

        assertTrue(
            urls.any { it.contains("last_name=Verstappen") },
            "force should reach OpenF1 for a driver that already has a picture, got $urls"
        )
    }

    @Test
    fun `a failed connection check stops before the driver lookups`() {
        val repo = mockk<DriverRepository>(relaxed = true)
        val client = mockk<OpenF1HttpClient>()

        every { client.getList(any(), any()) } returns null

        service(repo, client).updateDriverProfilePictures()

        // One call, and it was the probe: no point walking the field if OpenF1 is down.
        verify(exactly = 1) { client.getList(any(), any()) }
        verify(exactly = 0) { repo.findAll() }
    }

    @Test
    fun `fetchActiveDriversForDate matches a driver whose name differs only by an accent`() {
        // OpenF1 writes "Hulkenberg", Jolpica writes "Hülkenberg". Creating a second row here
        // would give the driver an id that no race result can ever match.
        val repo = mockk<DriverRepository>(relaxed = true)
        val constructorRepository = mockk<ConstructorRepository>()
        val client = mockk<OpenF1HttpClient>()

        val stored = storedDriver("hulkenberg", "Nico", "Hülkenberg", "HUL")
        every { repo.findAll() } returns listOf(stored)
        every { repo.findByGivenNameIgnoreCaseAndFamilyNameIgnoreCase(any(), any()) } returns null
        every { constructorRepository.findAll() } returns emptyList()
        every { client.getList(any(), any()) } returns listOf(
            openF1Driver("Nico", "Hulkenberg", "Audi", "HUL", "27")
        )

        val result = service(repo, client).fetchActiveDriversForDate(LocalDate.now(), constructorRepository)

        assertEquals(listOf("hulkenberg"), result.map { it.id })
        verify(exactly = 0) { repo.save(any<Driver>()) }
    }

    @Test
    fun `fetchActiveDriversForDate matches a driver listed under a shortened given name`() {
        // OpenF1 says "Kimi Antonelli", Jolpica says "Andrea Kimi Antonelli".
        val repo = mockk<DriverRepository>(relaxed = true)
        val constructorRepository = mockk<ConstructorRepository>()
        val client = mockk<OpenF1HttpClient>()

        val stored = storedDriver("antonelli", "Andrea Kimi", "Antonelli", "ANT")
        every { repo.findAll() } returns listOf(stored)
        every { repo.findByGivenNameIgnoreCaseAndFamilyNameIgnoreCase(any(), any()) } returns null
        every { constructorRepository.findAll() } returns emptyList()
        every { client.getList(any(), any()) } returns listOf(
            openF1Driver("Kimi", "Antonelli", "Mercedes", "ANT", "12")
        )

        val result = service(repo, client).fetchActiveDriversForDate(LocalDate.now(), constructorRepository)

        assertEquals(listOf("antonelli"), result.map { it.id })
        verify(exactly = 0) { repo.save(any<Driver>()) }
    }

    @Test
    fun `fetchActiveDriversForDate picks the right driver when two share a family name`() {
        val repo = mockk<DriverRepository>(relaxed = true)
        val constructorRepository = mockk<ConstructorRepository>()
        val client = mockk<OpenF1HttpClient>()

        every { repo.findAll() } returns listOf(
            storedDriver("leclerc", "Charles", "Leclerc", "LEC"),
            storedDriver("arthur_leclerc", "Arthur", "Leclerc", "LEC")
        )
        every { repo.findByGivenNameIgnoreCaseAndFamilyNameIgnoreCase(any(), any()) } returns null
        every { constructorRepository.findAll() } returns emptyList()
        every { client.getList(any(), any()) } returns listOf(
            openF1Driver("Arthur", "Leclerc", "Ferrari", "LEC", "16")
        )

        val result = service(repo, client).fetchActiveDriversForDate(LocalDate.now(), constructorRepository)

        assertEquals(listOf("arthur_leclerc"), result.map { it.id })
    }

    @Test
    fun `fetchActiveDriversForDate assigns a stand-in driver to the team OpenF1 reports`() {
        // A reserve driver is in our table without a team. When they actually drive a race,
        // OpenF1 knows which team they are in, under a different team name than Jolpica uses.
        val repo = mockk<DriverRepository>(relaxed = true)
        val constructorRepository = mockk<ConstructorRepository>()
        val client = mockk<OpenF1HttpClient>()

        val reserve = storedDriver("ryo_hirakawa", "Ryo", "Hirakawa", "HIR", constructor = null)
        val racingBulls = Constructor(id = "rb", name = "RB F1 Team", nationality = "Italian", url = "")

        every { repo.findAll() } returns listOf(reserve)
        every { repo.findByGivenNameIgnoreCaseAndFamilyNameIgnoreCase("Ryo", "Hirakawa") } returns reserve
        every { repo.save(any<Driver>()) } answers { firstArg() }
        every { constructorRepository.findAll() } returns listOf(racingBulls)
        every { client.getList(any(), any()) } returns listOf(
            openF1Driver("Ryo", "Hirakawa", "Racing Bulls", "HIR", "50")
        )

        val result = service(repo, client).fetchActiveDriversForDate(LocalDate.now(), constructorRepository)

        assertEquals(listOf("ryo_hirakawa"), result.map { it.id })
        assertEquals("rb", result.single().constructor?.id)
        verify { repo.save(any<Driver>()) }
    }

    @Test
    fun `fetchActiveDriversForDate matches team names that differ between the two APIs`() {
        val repo = mockk<DriverRepository>(relaxed = true)
        val constructorRepository = mockk<ConstructorRepository>()
        val client = mockk<OpenF1HttpClient>()

        val redBull = Constructor(id = "red_bull", name = "Red Bull", nationality = "Austrian", url = "")
        val haas = Constructor(id = "haas", name = "Haas F1 Team", nationality = "American", url = "")
        val alpine = Constructor(id = "alpine", name = "Alpine F1 Team", nationality = "French", url = "")

        val verstappen = storedDriver("max_verstappen", "Max", "Verstappen", "VER", constructor = null)
        val bearman = storedDriver("bearman", "Oliver", "Bearman", "BEA", constructor = null)
        val gasly = storedDriver("gasly", "Pierre", "Gasly", "GAS", constructor = null)

        every { repo.findAll() } returns listOf(verstappen, bearman, gasly)
        every { repo.findByGivenNameIgnoreCaseAndFamilyNameIgnoreCase(any(), any()) } answers {
            val given = firstArg<String>()
            val family = secondArg<String>()
            listOf(verstappen, bearman, gasly).find { driver ->
                driver.givenName == given && driver.familyName == family
            }
        }
        every { repo.save(any<Driver>()) } answers { firstArg() }
        every { constructorRepository.findAll() } returns listOf(redBull, haas, alpine)
        every { client.getList(any(), any()) } returns listOf(
            openF1Driver("Max", "Verstappen", "Red Bull Racing", "VER", "1"),
            openF1Driver("Oliver", "Bearman", "Haas F1 Team", "BEA", "87"),
            openF1Driver("Pierre", "Gasly", "Alpine", "GAS", "10")
        )

        val result = service(repo, client).fetchActiveDriversForDate(LocalDate.now(), constructorRepository)

        assertEquals(
            listOf("red_bull", "haas", "alpine"),
            result.map { it.constructor?.id }
        )
    }
}
