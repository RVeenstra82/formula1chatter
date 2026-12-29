package com.f1chatter.backend.controller

import com.f1chatter.backend.dto.DriverDto
import com.f1chatter.backend.service.DriverService
import com.f1chatter.backend.service.OpenF1ApiService
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.core.env.Environment
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.client.RestTemplate

@RestController
@RequestMapping("/drivers")
class DriverController(
    private val driverService: DriverService,
    private val openF1ApiService: OpenF1ApiService,
    private val restTemplate: RestTemplate,
    private val environment: Environment
) {
    private val logger = KotlinLogging.logger {}

    private val isDevProfile: Boolean by lazy {
        environment.activeProfiles.contains("dev")
    }

    @GetMapping
    fun getAllDrivers(): ResponseEntity<List<DriverDto>> {
        val drivers = driverService.getAllDrivers()
        return ResponseEntity.ok(drivers)
    }

    @GetMapping("/{id}")
    fun getDriverById(@PathVariable id: String): ResponseEntity<DriverDto> {
        return try {
            val driver = driverService.getDriverById(id)
            ResponseEntity.ok(driver)
        } catch (e: Exception) {
            logger.debug(e) { "No driver found for id $id" }
            ResponseEntity.notFound().build()
        }
    }

    /**
     * Maintenance trigger. Unauthenticated callers could otherwise start a loop
     * over every driver against an external API, which is a free way to exhaust
     * the instance. Production refreshes profile pictures through the scheduled
     * sync and the UPDATE_PROFILE_PICTURES_ON_STARTUP flag instead.
     */
    @PostMapping("/update-profile-pictures")
    fun updateDriverProfilePictures(
        /** Ask OpenF1 again for pictures we already hold; otherwise only the gaps are filled. */
        @RequestParam(required = false, defaultValue = "false") force: Boolean
    ): ResponseEntity<Map<String, String>> {
        if (!isDevProfile) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build()
        }
        return try {
            openF1ApiService.updateDriverProfilePictures(force)
            ResponseEntity.ok(mapOf("message" to "Driver profile pictures updated successfully"))
        } catch (e: Exception) {
            logger.error(e) { "Failed to update driver profile pictures" }
            ResponseEntity.internalServerError().body(mapOf("error" to "Failed to update driver profile pictures"))
        }
    }

    @GetMapping("/test-openf1-connection")
    fun testOpenF1Connection(): ResponseEntity<Map<String, Any>> {
        if (!isDevProfile) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build()
        }
        return try {
            // `session_key=latest` always resolves to exactly one session. OpenF1 reports an
            // empty result set as a 404, so a probe that can come back empty reads as an
            // outage — which is exactly what the old `?limit=1` probe did on every call,
            // since OpenF1 has no `limit` parameter and matched it against no driver.
            val testUrl = "https://api.openf1.org/v1/sessions?session_key=latest"
            val response = restTemplate.getForObject(testUrl, List::class.java)

            if (response != null) {
                ResponseEntity.ok(
                    mapOf(
                        "status" to "success",
                        "message" to "OpenF1 API connection successful",
                        "sampleData" to response.take(1)
                    )
                )
            } else {
                ResponseEntity.ok(
                    mapOf(
                        "status" to "error",
                        "message" to "OpenF1 API returned no data"
                    )
                )
            }
        } catch (e: Exception) {
            ResponseEntity.ok(
                mapOf(
                    "status" to "error",
                    "message" to "Failed to connect to OpenF1 API",
                    "error" to (e.message ?: "Unknown error")
                )
            )
        }
    }

    @GetMapping("/active/{raceId}")
    fun getActiveDriversForRace(@PathVariable raceId: String): ResponseEntity<List<DriverDto>> {
        return try {
            val drivers = driverService.getActiveDriversForRace(raceId)
            ResponseEntity.ok(drivers)
        } catch (e: Exception) {
            logger.debug(e) { "No active drivers found for race $raceId" }
            ResponseEntity.notFound().build()
        }
    }
}
