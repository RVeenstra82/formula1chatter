package com.f1chatter.backend.controller

import com.f1chatter.backend.config.AuthenticationHelper
import com.f1chatter.backend.config.SecurityConfig
import com.f1chatter.backend.dto.SprintPredictionDto
import com.f1chatter.backend.service.JwtService
import com.f1chatter.backend.service.SprintPredictionService
import com.f1chatter.backend.service.UserService
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.*
import java.util.NoSuchElementException

@WebMvcTest(SprintPredictionController::class)
@Import(SecurityConfig::class, AuthenticationHelper::class)
class SprintPredictionControllerTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @MockitoBean
    private lateinit var sprintPredictionService: SprintPredictionService

    @MockitoBean
    private lateinit var jwtService: JwtService

    @MockitoBean
    private lateinit var userService: UserService

    private val predictionJson = """
        {
            "firstPlaceDriverId": "verstappen",
            "secondPlaceDriverId": "norris",
            "thirdPlaceDriverId": "leclerc"
        }
    """.trimIndent()

    @Test
    @WithMockUser(username = "42")
    fun `should forbid reading another users sprint prediction`() {
        mockMvc.perform(get("/api/sprint-predictions/user/99/sprint-race/2026-1").contextPath("/api"))
            .andExpect(status().isForbidden)

        verify(sprintPredictionService, never()).getUserSprintPredictionForRace(any(), any())
    }

    @Test
    @WithMockUser(username = "42")
    fun `should allow reading your own sprint prediction`() {
        whenever(sprintPredictionService.getUserSprintPredictionForRace(eq(42L), eq("2026-1")))
            .thenReturn(
                SprintPredictionDto(
                    firstPlaceDriverId = "verstappen",
                    secondPlaceDriverId = "norris",
                    thirdPlaceDriverId = "leclerc"
                )
            )

        mockMvc.perform(get("/api/sprint-predictions/user/42/sprint-race/2026-1").contextPath("/api"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.firstPlaceDriverId").value("verstappen"))
    }

    @Test
    fun `should return 401 when saving sprint prediction without authentication`() {
        mockMvc.perform(
            post("/api/sprint-predictions/2026-1").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content(predictionJson)
        )
            .andExpect(status().isUnauthorized)
    }

    @Test
    @WithMockUser(username = "42")
    fun `should accept sprint prediction from authenticated user with valid numeric ID`() {
        whenever(sprintPredictionService.saveSprintPrediction(eq(42L), eq("2026-1"), any<SprintPredictionDto>()))
            .thenThrow(NoSuchElementException("User not found"))

        mockMvc.perform(
            post("/api/sprint-predictions/2026-1").contextPath("/api")
                .contentType(MediaType.APPLICATION_JSON)
                .content(predictionJson)
        )
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.error").value("User not found"))
    }
}
