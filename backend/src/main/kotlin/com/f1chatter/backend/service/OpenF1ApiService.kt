package com.f1chatter.backend.service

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
import org.springframework.web.client.RestTemplate
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.LocalDate

@Service
class OpenF1ApiService(
    private val driverRepository: DriverRepository,
    private val restTemplate: RestTemplate,
    private val openF1HttpClient: OpenF1HttpClient,
    @param:Value("\${openf1.api.rate-limit.delay-between-drivers-ms:500}")
    private val delayBetweenDriversMs: Long = DEFAULT_DELAY_BETWEEN_DRIVERS_MS,
    @param:Value("\${openf1.api.rate-limit.delay-between-calls-ms:200}")
    private val delayBetweenCallsMs: Long = DEFAULT_DELAY_BETWEEN_CALLS_MS,
    @param:Value("\${openf1.api.rate-limit.max-errors-before-stop:5}")
    private val maxErrorsBeforeStop: Int = DEFAULT_MAX_ERRORS_BEFORE_STOP
) {
    private val logger = KotlinLogging.logger {}
    private val baseUrl = "https://api.openf1.org/v1"

    /**
     * Updates profile pictures for all drivers using OpenF1 API
     */
    fun updateDriverProfilePictures() {
        logger.info { "Starting to update driver profile pictures from OpenF1 API" }

        // Test API connection first
        if (!testApiConnection()) {
            logger.error { "OpenF1 API connection test failed. Skipping profile picture updates." }
            return
        }

        val drivers = driverRepository.findAll()
        var updatedCount = 0
        var skippedCount = 0
        var errorCount = 0

        for ((index, driver) in drivers.withIndex()) {
            try {
                // Add longer delay between drivers to avoid rate limiting
                if (index > 0) {
                    Thread.sleep(delayBetweenDriversMs)
                }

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
                "skipped $skippedCount drivers, errors: $errorCount"
        }
    }

    /**
     * Tests the connection to OpenF1 API
     */
    private fun testApiConnection(): Boolean {
        return try {
            val testUrl = "$baseUrl/drivers?limit=1"
            val response = makeApiRequest(testUrl, List::class.java)
            response != null
        } catch (e: Exception) {
            logger.error(e) { "Failed to connect to OpenF1 API" }
            false
        }
    }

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

        return makeApiRequest(url, List::class.java)
            ?.firstOrNull()
            .headshotUrl()
            ?.also { logger.debug { "Found headshot URL for ${driver.familyName} by name: $it" } }
    }

    private fun headshotByLastName(driver: Driver): String? {
        // Add delay between API calls for the same driver
        Thread.sleep(delayBetweenCallsMs)

        logger.debug { "Searching for driver by last name only: ${driver.familyName}" }
        val response = makeApiRequest("$baseUrl/drivers?last_name=${driver.familyName.urlEncoded()}", List::class.java)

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
        return makeApiRequest("$baseUrl/drivers?driver_number=$driverNumber", List::class.java)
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
     * This uses the date filter which reflects drivers present that day.
     * Also creates unknown drivers in DB and sets profile pictures.
     */
    fun fetchActiveDriversForDate(
        date: LocalDate,
        constructorRepository: ConstructorRepository
    ): List<Driver> = fetchActiveDrivers("$baseUrl/drivers?date=$date", constructorRepository)

    private fun fetchActiveDrivers(url: String, constructorRepository: ConstructorRepository): List<Driver> {
        val response = makeApiRequest(url, List::class.java) ?: return emptyList()

        val seenDriverIds = mutableSetOf<String>()
        val participants = mutableListOf<Driver>()

        response.forEach { item ->
            val map = item as? Map<*, *> ?: return@forEach
            val firstName = map["first_name"]?.toString()?.trim() ?: return@forEach
            val lastName = map["last_name"]?.toString()?.trim() ?: return@forEach

            val driver = findOrCreateDriver(map, firstName, lastName, constructorRepository)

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
        constructorRepository: ConstructorRepository
    ): Driver {
        // Compute a stable id candidate based on Ergast-like pattern
        val candidateId = (firstName.take(1) + lastName).lowercase()

        // Try to find existing driver (prefer name match to avoid duplicate IDs)
        val existing = driverRepository.findByGivenNameIgnoreCaseAndFamilyNameIgnoreCase(firstName, lastName)
            ?: driverRepository.findById(candidateId).orElse(null)

        if (existing != null) {
            backfillProfilePicture(existing)
            return existing
        }

        val teamName = map["team_name"]?.toString()
        val driver = Driver(
            id = candidateId,
            code = map["name_acronym"]?.toString()
                ?: map["broadcast_name"]?.toString()?.take(DRIVER_CODE_LENGTH).orEmpty(),
            // we store the current number as fallback; may be null
            permanentNumber = map["driver_number"]?.toString(),
            givenName = firstName,
            familyName = lastName,
            dateOfBirth = "",
            nationality = map["country_code"]?.toString().orEmpty(),
            url = ""
        )

        // Attach constructor by name if exists
        if (!teamName.isNullOrBlank()) {
            constructorRepository.findByNameIgnoreCase(teamName)?.let { driver.constructor = it }
        }

        // Fetch headshot immediately
        driver.profilePictureUrl = fetchDriverHeadshotUrl(driver)

        return driverRepository.save(driver)
    }

    private fun backfillProfilePicture(driver: Driver) {
        if (!driver.profilePictureUrl.isNullOrBlank()) return

        val headUrl = fetchDriverHeadshotUrl(driver)
        if (!headUrl.isNullOrBlank()) {
            driver.profilePictureUrl = headUrl
            driverRepository.save(driver)
        }
    }

    /**
     * Makes an API request to OpenF1
     */
    private fun <T> makeApiRequest(url: String, responseType: Class<T>): T? {
        try {
            logger.debug { "Making API request to: $url" }

            val headers = HttpHeaders()
            headers.set("User-Agent", "F1Chatter/1.0")

            if (responseType == List::class.java) {
                @Suppress("UNCHECKED_CAST")
                return openF1HttpClient.getList(url, headers) as T?
            }
            val entity = HttpEntity<Any>(headers)
            val response: ResponseEntity<T> = restTemplate.exchange(url, HttpMethod.GET, entity, responseType)
            return if (response.statusCode.is2xxSuccessful) response.body else null
        } catch (e: Exception) {
            logger.error(e) { "Error making API request to: $url" }
            return null
        }
    }

    private companion object {
        const val DEFAULT_DELAY_BETWEEN_DRIVERS_MS = 500L
        const val DEFAULT_DELAY_BETWEEN_CALLS_MS = 200L
        const val DEFAULT_MAX_ERRORS_BEFORE_STOP = 5

        /** OpenF1 broadcast names fall back to a three-letter code. */
        const val DRIVER_CODE_LENGTH = 3
    }
}
