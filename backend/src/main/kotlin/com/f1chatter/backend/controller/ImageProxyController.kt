package com.f1chatter.backend.controller

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.client.RestTemplate
import java.net.URI

@RestController
@RequestMapping("/images")
class ImageProxyController(
    @param:Qualifier("imageProxyRestTemplate") private val restTemplate: RestTemplate
) {
    private val logger = KotlinLogging.logger {}

    private val allowedHosts = setOf(
        "www.formula1.com",
        "formula1.com",
        "media.formula1.com",
        "content-api.formula1.com",
        "fom-website.azureedge.net"
    )

    @GetMapping("/proxy")
    fun proxy(@RequestParam("src") src: String): ResponseEntity<ByteArray> {
        val uri = allowedUriOrNull(src)
            ?: return ResponseEntity.status(HttpStatus.FORBIDDEN).build()

        return try {
            val response = restTemplate.getForEntity(uri, ByteArray::class.java)
            val body = response.body

            if (body != null && body.size > MAX_BYTES) {
                ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build()
            } else {
                val headers = HttpHeaders()
                headers.contentType = detectContentType(uri.path)
                headers.cacheControl = "public, max-age=$CACHE_MAX_AGE_SECONDS"
                ResponseEntity(body, headers, response.statusCode)
            }
        } catch (e: Exception) {
            logger.warn { "Image proxy upstream call failed for host ${uri.host}: ${e.message}" }
            ResponseEntity.status(HttpStatus.BAD_GATEWAY).build()
        }
    }

    /** Only https URLs on the allow-list may be fetched. */
    private fun allowedUriOrNull(src: String): URI? {
        val uri = try {
            URI(src)
        } catch (e: IllegalArgumentException) {
            logger.debug { "Rejected unparseable proxy source: ${e.message}" }
            return null
        }

        return uri.takeIf { it.scheme?.lowercase() == "https" && it.host in allowedHosts }
    }

    private fun detectContentType(path: String): MediaType {
        return when {
            path.endsWith(".png", ignoreCase = true) -> MediaType.IMAGE_PNG
            path.endsWith(".jpg", ignoreCase = true) ||
                path.endsWith(".jpeg", ignoreCase = true) -> MediaType.IMAGE_JPEG
            path.endsWith(".webp", ignoreCase = true) -> MediaType.parseMediaType("image/webp")
            else -> MediaType.IMAGE_JPEG
        }
    }

    private companion object {
        /** Refuse anything larger than a plausible driver portrait. */
        const val MAX_BYTES = 5 * 1024 * 1024

        private const val CACHE_MAX_AGE_SECONDS = 86_400 // 24h
    }
}
