package com.f1chatter.backend.service

import com.f1chatter.backend.model.Constructor
import com.f1chatter.backend.model.Driver
import com.f1chatter.backend.repository.ConstructorRepository
import com.f1chatter.backend.repository.DriverRepository
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Service
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestTemplate
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.Normalizer
import java.time.LocalDate

@Service
class OpenF1ApiService(
    private val driverRepository: DriverRepository,
    private val restTemplate: RestTemplate,
    private val openF1HttpClient: OpenF1HttpClient,
    @param:Value("\${openf1.api.rate-limit.requests-per-minute:30}")
    private val requestsPerMinute: Int = DEFAULT_REQUESTS_PER_MINUTE,
    @param:Value("\${openf1.api.rate-limit.max-errors-before-stop:5}")
    private val maxErrorsBeforeStop: Int = DEFAULT_MAX_ERRORS_BEFORE_STOP
) {
    private val logger = KotlinLogging.logger {}
    private val baseUrl = "https://api.openf1.org/v1"

    /**
     * OpenF1 allows 30 requests a minute and answers 429 once you pass it. The old pacing —
     * 200 ms between a driver's lookups, 500 ms between drivers — worked out at roughly 85 a
     * minute, so a full walk ran out of budget after half a dozen drivers and every lookup
     * after that failed.
     */
    private val minRequestIntervalMs: Long =
        if (requestsPerMinute > 0) MILLIS_PER_MINUTE / requestsPerMinute else 0L

    private var lastPacedRequestAtMs = 0L

    /**
     * The reachability probe. `session_key=latest` always resolves to exactly one session,
     * which matters because OpenF1 reports an empty result set as a 404 — a probe that can
     * legitimately come back empty would read as an outage.
     */
    private val healthCheckUrl = "$baseUrl/sessions?session_key=latest"

    /**
     * Stores a headshot URL on every driver that has none.
     *
     * @param force ask OpenF1 again for drivers whose picture we already hold. Off by
     *   default: the stored URL is the whole point of storing it, and a full walk costs
     *   more requests than OpenF1's minute budget allows.
     */
    fun updateDriverProfilePictures(force: Boolean = false) {
        logger.info { "Starting to update driver profile pictures from OpenF1 API (force=$force)" }

        // Test API connection first
        if (!testApiConnection()) {
            logger.error {
                "OpenF1 API connection test failed ($healthCheckUrl). Skipping profile picture updates."
            }
            return
        }

        val allDrivers = driverRepository.findAll()
        val drivers = if (force) allDrivers else allDrivers.filter { it.profilePictureUrl.isNullOrBlank() }
        val alreadyHeld = allDrivers.size - drivers.size
        var updatedCount = 0
        var skippedCount = 0
        var errorCount = 0

        for (driver in drivers) {
            try {
                val headshotUrl = fetchDriverHeadshotUrl(driver)
                if (headshotUrl != null && headshotUrl != driver.profilePictureUrl) {
                    driver.profilePictureUrl = headshotUrl
                    driverRepository.save(driver)
                    updatedCount++
                    logger.info { "Updated profile picture for driver: ${driver.givenName} ${driver.familyName}" }
                } else if (headshotUrl == null) {
                    skippedCount++
                    logger.debug { "No headshot URL found for driver: ${driver.givenName} ${driver.familyName}" }
                }
            } catch (e: Exception) {
                errorCount++
                logger.error(
                    e
                ) { "Failed to update profile picture for driver: ${driver.givenName} ${driver.familyName}" }

                // If we get too many errors, stop to avoid overwhelming the API
                if (errorCount >= maxErrorsBeforeStop) {
                    logger.warn {
                        "Too many errors encountered, stopping profile picture updates to avoid rate limiting"
                    }
                    break
                }
            }
        }

        logger.info {
            "Completed updating driver profile pictures. Updated $updatedCount drivers, " +
                "no headshot for $skippedCount drivers, already held for $alreadyHeld, errors: $errorCount"
        }
    }

    /**
     * Spaces out the headshot lookups so a full walk stays inside OpenF1's minute budget.
     *
     * Only the bulk walk goes through here. The race-day driver lookup sits on a request
     * thread, where a wait of a second or two would be felt by whoever is opening the page,
     * and it makes a single call rather than three per driver.
     */
    @Synchronized
    private fun pacedRequest(url: String): List<*>? {
        val waitMs = lastPacedRequestAtMs + minRequestIntervalMs - System.currentTimeMillis()
        if (waitMs > 0) {
            Thread.sleep(waitMs)
        }
        lastPacedRequestAtMs = System.currentTimeMillis()
        return makeApiRequest(url, List::class.java)
    }

    /**
     * Tests the connection to OpenF1 API.
     *
     * This used to ask for `/drivers?limit=1`. OpenF1 has no `limit` parameter and reads an
     * unknown one as a field filter, so it matched no driver and answered 404 — meaning the
     * check failed on every run and profile pictures were never updated, whatever
     * `UPDATE_PROFILE_PICTURES_ON_STARTUP` was set to.
     *
     * [makeApiRequest] already swallows every failure, so there is nothing left to catch here.
     */
    private fun testApiConnection(): Boolean = makeApiRequest(healthCheckUrl, List::class.java) != null

    /**
     * Fetches the headshot URL for a specific driver from OpenF1 API
     */
    private fun fetchDriverHeadshotUrl(driver: Driver): String? {
        val fullName = "${driver.givenName} ${driver.familyName}"
        return try {
            headshotByFullName(driver)
                ?: headshotByLastName(driver)
                ?: headshotByPermanentNumber(driver)
                ?: null.also { logger.warn { "No headshot URL found for driver: $fullName" } }
        } catch (e: Exception) {
            logger.error(e) { "Error fetching headshot URL for driver: $fullName" }
            null
        }
    }

    /** Preferred: OpenF1 keys on the *current* race number, not the permanent one. */
    private fun headshotByFullName(driver: Driver): String? {
        val url = "$baseUrl/drivers" +
            "?first_name=${driver.givenName.urlEncoded()}&last_name=${driver.familyName.urlEncoded()}"
        logger.debug { "Searching for driver by name: ${driver.givenName} ${driver.familyName}" }

        return pacedRequest(url)
            ?.firstOrNull()
            .headshotUrl()
            ?.also { logger.debug { "Found headshot URL for ${driver.familyName} by name: $it" } }
    }

    private fun headshotByLastName(driver: Driver): String? {
        logger.debug { "Searching for driver by last name only: ${driver.familyName}" }
        val response = pacedRequest("$baseUrl/drivers?last_name=${driver.familyName.urlEncoded()}")

        // Find the best match by comparing first names
        return response
            ?.find { (it as? Map<*, *>)?.get("first_name")?.toString().equals(driver.givenName, ignoreCase = true) }
            .headshotUrl()
            ?.also { logger.debug { "Found headshot URL for ${driver.familyName} by last name match: $it" } }
    }

    /** Last resort; the permanent number may differ from the number raced this season. */
    private fun headshotByPermanentNumber(driver: Driver): String? {
        val driverNumber = driver.permanentNumber?.toIntOrNull() ?: return null

        logger.debug { "Fallback: searching for driver by permanent number: $driverNumber" }
        return pacedRequest("$baseUrl/drivers?driver_number=$driverNumber")
            ?.firstOrNull()
            .headshotUrl()
            ?.also { logger.debug { "Found headshot URL for ${driver.familyName} by permanent number: $it" } }
    }

    private fun Any?.headshotUrl(): String? =
        (this as? Map<*, *>)?.get("headshot_url")?.toString()?.takeIf { it.isNotBlank() }

    private fun String.urlEncoded(): String = URLEncoder.encode(this, StandardCharsets.UTF_8.toString())

    /**
     * Fetch actual participating drivers for a given meeting (race) from OpenF1.
     * If a driver is not in our DB, create it and attach constructor if possible.
     */
    fun fetchActiveDriversForMeeting(
        meetingKey: Int?,
        constructorRepository: ConstructorRepository
    ): List<Driver> {
        val targetUrl = if (meetingKey != null) {
            "$baseUrl/drivers?meeting_key=$meetingKey"
        } else {
            "$baseUrl/drivers?session_key=*"
        }
        return fetchActiveDrivers(targetUrl, constructorRepository)
    }

    /**
     * Fetch actual participating drivers for a given date (race day) from OpenF1.
     * This uses the date filter which reflects drivers present that day, so it picks up
     * stand-in drivers that the season-long Jolpica line-up does not know about yet.
     */
    fun fetchActiveDriversForDate(
        date: LocalDate,
        constructorRepository: ConstructorRepository
    ): List<Driver> = fetchActiveDrivers("$baseUrl/drivers?date=$date", constructorRepository)

    /**
     * Maps an OpenF1 /drivers response onto our Driver entities.
     *
     * Matching an OpenF1 driver onto an existing row matters a lot: race results are stored
     * under Jolpica's driverId, so every driver we fail to recognise becomes a duplicate row
     * with an id that can never match a result, and predictions on it silently score zero.
     */
    private fun fetchActiveDrivers(url: String, constructorRepository: ConstructorRepository): List<Driver> {
        val response = makeApiRequest(url, List::class.java) ?: return emptyList()

        // Load once: this runs per request on race day and the table is small. Drivers we
        // create are appended, because OpenF1 lists a driver once per session.
        val knownDrivers = driverRepository.findAll().toMutableList()
        val constructors = constructorRepository.findAll().toList()

        val seenDriverIds = mutableSetOf<String>()
        val participants = mutableListOf<Driver>()

        response.forEach { item ->
            val map = item as? Map<*, *> ?: return@forEach
            val firstName = map["first_name"]?.toString()?.trim() ?: return@forEach
            val lastName = map["last_name"]?.toString()?.trim() ?: return@forEach
            if (firstName.isBlank() || lastName.isBlank()) return@forEach

            val driver = findOrCreateDriver(map, firstName, lastName, knownDrivers, constructors)

            if (seenDriverIds.add(driver.id)) {
                participants.add(driver)
            }
        }

        return participants
    }

    private fun findOrCreateDriver(
        map: Map<*, *>,
        firstName: String,
        lastName: String,
        knownDrivers: MutableList<Driver>,
        constructors: List<Constructor>
    ): Driver {
        val teamName = map["team_name"]?.toString()
        val code = map["name_acronym"]?.toString()
            ?: map["broadcast_name"]?.toString()?.take(DRIVER_CODE_LENGTH).orEmpty()

        val existing = resolveDriver(firstName, lastName, code, knownDrivers)
        if (existing != null) {
            backfillFromSession(existing, teamName, constructors)
            return existing
        }

        // Ergast-style id as the closest guess; warn loudly because a guessed id that differs
        // from Jolpica's means predictions on this driver will not score.
        val newId = "${normalizeName(firstName)}_${normalizeName(lastName)}"
        logger.warn {
            "Creating driver '$firstName $lastName' with generated id '$newId' from OpenF1; " +
                "it is not in the Jolpica line-up, so scoring may not match until the driver sync picks it up"
        }

        val driver = Driver(
            id = newId,
            code = code,
            // we store the current number as fallback; may be null
            permanentNumber = map["driver_number"]?.toString(),
            givenName = firstName,
            familyName = lastName,
            dateOfBirth = "",
            nationality = map["country_code"]?.toString().orEmpty(),
            url = ""
        )
        driver.constructor = resolveConstructor(teamName, constructors)
        driver.profilePictureUrl = fetchDriverHeadshotUrl(driver)

        val saved = driverRepository.save(driver)
        knownDrivers.add(saved)
        return saved
    }

    /**
     * Fills in what only this weekend's session data can tell us about a driver we already
     * know: a stand-in sits in our table as a reserve without a team, and OpenF1 knows who
     * they are driving for. An already known team is never overwritten.
     */
    private fun backfillFromSession(driver: Driver, teamName: String?, constructors: List<Constructor>) {
        var dirty = false

        if (driver.constructor == null) {
            val constructor = resolveConstructor(teamName, constructors)
            if (constructor != null) {
                driver.constructor = constructor
                dirty = true
            }
        }

        if (driver.profilePictureUrl.isNullOrBlank()) {
            val headUrl = fetchDriverHeadshotUrl(driver)
            if (!headUrl.isNullOrBlank()) {
                driver.profilePictureUrl = headUrl
                dirty = true
            }
        }

        if (dirty) {
            driverRepository.save(driver)
        }
    }

    /**
     * Finds the stored driver an OpenF1 entry refers to, tolerating the spelling differences
     * between the two APIs: OpenF1 drops diacritics ("Hulkenberg" vs "Hülkenberg") and uses
     * short given names ("Kimi" vs "Andrea Kimi").
     */
    private fun resolveDriver(
        firstName: String,
        lastName: String,
        code: String,
        knownDrivers: List<Driver>
    ): Driver? =
        driverRepository.findByGivenNameIgnoreCaseAndFamilyNameIgnoreCase(firstName, lastName)
            ?: matchOnFamilyName(firstName, lastName, knownDrivers)
            ?: matchOnCode(code, knownDrivers)

    /** Matches on the accent-stripped family name, falling back on the given names. */
    private fun matchOnFamilyName(firstName: String, lastName: String, knownDrivers: List<Driver>): Driver? {
        val familyKey = normalizeName(lastName)
        val sameFamily = knownDrivers.filter { normalizeName(it.familyName) == familyKey }

        if (sameFamily.size == 1) return sameFamily.first()

        // Two Leclercs on the grid: pick the one whose given names overlap.
        val tokens = givenNameTokens(firstName)
        val byGivenName = sameFamily.filter { givenNameTokens(it.givenName).intersect(tokens).isNotEmpty() }
        return if (byGivenName.isEmpty()) null else preferApiSourced(byGivenName)
    }

    /** A driver code is unique within a season, so an unambiguous hit is a safe last resort. */
    private fun matchOnCode(code: String, knownDrivers: List<Driver>): Driver? {
        if (code.isBlank()) return null
        return knownDrivers.singleOrNull { it.code.equals(code, ignoreCase = true) }
    }

    /**
     * Prefers a row that came from Jolpica (those always carry a date of birth) over one we
     * created ourselves from OpenF1, so we collapse onto the id that results use.
     */
    private fun preferApiSourced(candidates: List<Driver>): Driver =
        candidates.firstOrNull { it.dateOfBirth.isNotBlank() } ?: candidates.first()

    /**
     * Resolves an OpenF1 team name onto a stored constructor. The two APIs disagree on team
     * naming ("Red Bull Racing" vs "Red Bull", "Racing Bulls" vs "RB F1 Team"), so compare on a
     * canonical key and fall back to an explicit alias table.
     */
    private fun resolveConstructor(teamName: String?, constructors: List<Constructor>): Constructor? {
        if (teamName.isNullOrBlank()) return null

        constructors.firstOrNull { it.name.equals(teamName, ignoreCase = true) }?.let { return it }

        val key = canonicalTeamKey(teamName)
        val wanted = TEAM_ALIASES[key] ?: key

        val match = constructors.firstOrNull {
            canonicalTeamKey(it.name) == wanted || canonicalTeamKey(it.id) == wanted
        }

        if (match == null) {
            logger.warn { "Could not match OpenF1 team '$teamName' (key '$wanted') to a known constructor" }
        }
        return match
    }

    /** Lowercases and strips accents and punctuation so names compare across both APIs. */
    private fun normalizeName(value: String): String =
        stripAccents(value).replace(NON_ALPHANUMERIC, "")

    private fun givenNameTokens(value: String): Set<String> =
        stripAccents(value).split(NON_ALPHANUMERIC).filter { it.isNotBlank() }.toSet()

    private fun stripAccents(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(DIACRITICS, "")
            .lowercase()

    /**
     * Drops the marketing suffixes teams carry in one API but not the other:
     * "Haas F1 Team" -> "haas", "Red Bull Racing" -> "redbull", "Alpine F1 Team" -> "alpine".
     */
    private fun canonicalTeamKey(value: String): String {
        var tokens = stripAccents(value).split(NON_ALPHANUMERIC).filter { it.isNotBlank() }
        while (tokens.size > 1 && tokens.last() in TEAM_SUFFIXES) {
            tokens = tokens.dropLast(1)
        }
        return tokens.joinToString("")
    }

    /**
     * Makes an API request to OpenF1
     */
    private fun <T> makeApiRequest(url: String, responseType: Class<T>): T? {
        logger.debug { "Making API request to: $url" }

        val headers = HttpHeaders()
        headers.set("User-Agent", "F1Chatter/1.0")

        return try {
            if (responseType == List::class.java) {
                @Suppress("UNCHECKED_CAST")
                openF1HttpClient.getList(url, headers) as T?
            } else {
                val entity = HttpEntity<Any>(headers)
                val response: ResponseEntity<T> = restTemplate.exchange(url, HttpMethod.GET, entity, responseType)
                if (response.statusCode.is2xxSuccessful) response.body else null
            }
        } catch (e: HttpClientErrorException.NotFound) {
            // OpenF1 reports an empty result set as a 404, which is routine for a driver it
            // does not know and is already handled by the caller falling through to the next
            // lookup. Logging it at ERROR buried the failures that do matter under stacktraces.
            logger.debug(e) { "OpenF1 has no results for: $url" }
            null
        } catch (e: Exception) {
            logger.error(e) { "Error making API request to: $url" }
            null
        }
    }

    private companion object {
        const val MILLIS_PER_MINUTE = 60_000L

        /** OpenF1's documented ceiling, quoted back in its own 429 body. */
        const val DEFAULT_REQUESTS_PER_MINUTE = 30
        const val DEFAULT_MAX_ERRORS_BEFORE_STOP = 5

        /** OpenF1 broadcast names fall back to a three-letter code. */
        const val DRIVER_CODE_LENGTH = 3

        val DIACRITICS = "\\p{M}".toRegex()
        val NON_ALPHANUMERIC = "[^a-z0-9]+".toRegex()

        /** Trailing words that one API carries and the other does not. */
        val TEAM_SUFFIXES = setOf("f1", "team", "racing")

        /** Teams the two APIs name so differently that normalising is not enough. */
        val TEAM_ALIASES = mapOf(
            "racingbulls" to "rb",
            "visacashapprb" to "rb",
            "alphatauri" to "rb",
            "kicksauber" to "sauber",
            "stake" to "sauber"
        )
    }
}
