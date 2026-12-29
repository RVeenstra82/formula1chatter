package com.f1chatter.backend.config

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * Tests that SecurityConfig correctly enforces authentication on protected endpoints.
 *
 * These tests verify the actual Spring Security filter chain — not controller logic.
 * An unauthenticated request to a protected endpoint MUST return 401, not 200 or 400.
 * If a test here expects 401 but gets 200 or 400, the SecurityConfig is misconfigured.
 *
 * NOTE: All requests must include .contextPath("/api") because the servlet context-path
 * is /api. Spring Security matchers match against servlet-relative paths (without /api).
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityConfigTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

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
    fun `GET users-me-preferences requires authentication`() {
        mockMvc.perform(get("/api/users/me/preferences").contextPath("/api"))
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `PUT users-me-preferences requires authentication`() {
        mockMvc.perform(
            put("/api/users/me/preferences").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"raceReminderEmails": false}""")
        ).andExpect(status().isUnauthorized)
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

    // ===== Endpoints exposing participant names require authentication =====

    @Test
    fun `GET leaderboard requires authentication`() {
        mockMvc.perform(get("/api/predictions/leaderboard").contextPath("/api"))
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `GET race results requires authentication`() {
        mockMvc.perform(get("/api/predictions/race/2026-1/results").contextPath("/api"))
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `GET sprint race results requires authentication`() {
        mockMvc.perform(
            get("/api/sprint-predictions/sprint-race/2026-1/results").contextPath("/api")
        ).andExpect(status().isUnauthorized)
    }

    // ===== Endpoints that MUST be publicly accessible =====

    @Test
    fun `GET races current-season is publicly accessible`() {
        mockMvc.perform(get("/api/races/current-season").contextPath("/api"))
            .andExpect(status().isOk)
    }

    @Test
    fun `GET races-next is publicly accessible`() {
        // /races/next legitimately 404s when no upcoming race exists (e.g. after the
        // final round of a season), so only the absence of 401/403 proves public access.
        val status = mockMvc.perform(get("/api/races/next").contextPath("/api"))
            .andReturn().response.status

        assertTrue(
            status == 200 || status == 404,
            "Expected 200 or 404 for a public endpoint, but was $status"
        )
    }

    @Test
    fun `GET drivers is publicly accessible`() {
        mockMvc.perform(get("/api/drivers").contextPath("/api"))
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

    // ===== Email sign-in endpoints, which have to be reachable without a token =====

    @Test
    fun `POST auth register is reachable without authentication`() {
        // An empty body is used on purpose: a 400 from bean validation proves
        // the request reached the controller rather than being turned away by
        // the filter chain, without creating an account as a side effect.
        mockMvc.perform(
            post("/api/auth/register").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
        )
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `POST auth unsubscribe-reminders is reachable without authentication`() {
        // Stopping reminder mail has to work straight from the inbox. An empty
        // body proves the request reached the controller rather than the
        // filter chain, without consuming a real token.
        mockMvc.perform(
            post("/api/auth/unsubscribe-reminders").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
        )
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `POST auth login is reachable without authentication`() {
        mockMvc.perform(
            post("/api/auth/login").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
        )
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `POST auth forgot-password is reachable without authentication`() {
        mockMvc.perform(
            post("/api/auth/forgot-password").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
        )
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `POST auth reset-password is reachable without authentication`() {
        mockMvc.perform(
            post("/api/auth/reset-password").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
        )
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `POST auth verify-email is reachable without authentication`() {
        mockMvc.perform(
            post("/api/auth/verify-email").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
        )
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `GET auth user still requires authentication`() {
        mockMvc.perform(get("/api/auth/user").contextPath("/api"))
            .andExpect(status().isUnauthorized)
    }
}
