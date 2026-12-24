package com.f1chatter.backend.config

import com.f1chatter.backend.model.Race
import com.f1chatter.backend.repository.RaceRepository
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.time.LocalTime

/**
 * Tests that SecurityConfig correctly enforces authentication on protected endpoints.
 *
 * These tests verify the actual Spring Security filter chain — not controller logic.
 * An unauthenticated request to a protected endpoint MUST return 401, not 200 or 400.
 * If a test here expects 401 but gets 200 or 400, the SecurityConfig is misconfigured.
 *
 * NOTE: All requests must include .contextPath("/api") because the servlet context-path
 * is /api. Spring Security matchers match against servlet-relative paths (without /api).
 *
 * NOTE: the public endpoints asserted here must return 200, which means they need data to
 * return. The H2 test database starts empty, so setup() seeds an upcoming race; without it
 * GET /races/next correctly 404s and the test would fail for a reason unrelated to security.
 * The race is dated relative to today so the suite does not expire with a hard-coded season.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SecurityConfigTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var raceRepository: RaceRepository

    @BeforeEach
    fun setup() {
        val raceDate = LocalDate.now().plusDays(7)
        raceRepository.save(
            Race(
                id = "${raceDate.year}-99",
                season = raceDate.year,
                round = 99,
                raceName = "Security Test Grand Prix",
                circuitId = "security-test-circuit",
                circuitName = "Security Test Circuit",
                country = "Testland",
                locality = "Testville",
                date = raceDate,
                time = LocalTime.of(14, 0)
            )
        )
    }

    private val predictionJson = """
        {
            "firstPlaceDriverId": "verstappen",
            "secondPlaceDriverId": "norris",
            "thirdPlaceDriverId": "leclerc",
            "fastestLapDriverId": "hamilton",
            "driverOfTheDayId": "russell"
        }
    """.trimIndent()

    private val sprintPredictionJson = """
        {
            "firstPlaceDriverId": "verstappen",
            "secondPlaceDriverId": "norris",
            "thirdPlaceDriverId": "leclerc"
        }
    """.trimIndent()

    // ===== Endpoints that MUST require authentication =====

    @Test
    fun `POST predictions requires authentication`() {
        mockMvc.perform(
            post("/api/predictions/2026-1").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content(predictionJson)
        ).andExpect(status().isUnauthorized)
    }

    @Test
    fun `POST sprint-predictions requires authentication`() {
        mockMvc.perform(
            post("/api/sprint-predictions/2026-1").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content(sprintPredictionJson)
        ).andExpect(status().isUnauthorized)
    }

    @Test
    fun `DELETE users-me requires authentication`() {
        mockMvc.perform(delete("/api/users/me").contextPath("/api"))
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `GET auth-user requires authentication`() {
        mockMvc.perform(get("/api/auth/user").contextPath("/api"))
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `GET predictions-user requires authentication`() {
        mockMvc.perform(get("/api/predictions/user/2026-1").contextPath("/api"))
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `GET sprint-predictions-user requires authentication`() {
        mockMvc.perform(get("/api/sprint-predictions/user/1/sprint-race/2026-1").contextPath("/api"))
            .andExpect(status().isUnauthorized)
    }

    // ===== Endpoints that MUST be publicly accessible =====

    @Test
    fun `GET races current-season is publicly accessible`() {
        mockMvc.perform(get("/api/races/current-season").contextPath("/api"))
            .andExpect(status().isOk)
    }

    @Test
    fun `GET races-next is publicly accessible`() {
        // setup() seeds an upcoming race, so this must be a real 200 — a 404 here would
        // mean the endpoint stopped resolving, which accepting 404 would hide.
        mockMvc.perform(get("/api/races/next").contextPath("/api"))
            .andExpect(status().isOk)
    }

    @Test
    fun `GET drivers is publicly accessible`() {
        mockMvc.perform(get("/api/drivers").contextPath("/api"))
            .andExpect(status().isOk)
    }

    @Test
    fun `GET leaderboard is publicly accessible`() {
        mockMvc.perform(get("/api/predictions/leaderboard").contextPath("/api"))
            .andExpect(status().isOk)
    }

    @Test
    fun `GET stats requires authentication`() {
        // Stats expose player names and scores, so the API must gate them too,
        // not just the page that renders them.
        mockMvc.perform(get("/api/stats/overview").contextPath("/api"))
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `GET stats user-comparison requires authentication`() {
        mockMvc.perform(get("/api/stats/user-comparison").contextPath("/api"))
            .andExpect(status().isUnauthorized)
    }
}
