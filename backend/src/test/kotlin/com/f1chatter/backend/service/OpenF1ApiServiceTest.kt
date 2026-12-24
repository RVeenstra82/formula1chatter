package com.f1chatter.backend.service

import com.f1chatter.backend.repository.DriverRepository
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.springframework.web.client.RestTemplate

class OpenF1ApiServiceTest {
    @Test
    fun `updateDriverProfilePictures tolerates API failure and continues`() {
        val repo = mockk<DriverRepository>(relaxed = true)
        val rt = mockk<RestTemplate>()
        val client = mockk<OpenF1HttpClient>()

        // No rate-limit pauses in the test, and stop after the first error.
        val service = OpenF1ApiService(
            driverRepository = repo,
            restTemplate = rt,
            openF1HttpClient = client,
            delayBetweenDriversMs = 0,
            delayBetweenCallsMs = 0,
            maxErrorsBeforeStop = 1
        )

        // fail connection test: return empty list from wrapper client
        every { client.getList(any(), any()) } returns emptyList()
        // No exception thrown
        service.updateDriverProfilePictures()
        assertNotNull(service)
    }
}
