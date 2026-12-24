package com.f1chatter.backend.controller

import com.f1chatter.backend.service.JwtService
import com.f1chatter.backend.service.UserService
import com.fasterxml.jackson.databind.ObjectMapper
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.beans.factory.annotation.Value
import org.springframework.core.env.Environment
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken
import org.springframework.security.oauth2.core.user.OAuth2User
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

@RestController
@RequestMapping("/auth")
class AuthController(
    private val userService: UserService,
    private val jwtService: JwtService,
    private val environment: Environment,
    private val objectMapper: ObjectMapper,
    @param:Value("\${app.frontend-url}") private val frontendUrl: String
) {
    private val logger = KotlinLogging.logger {}

    private val isDevProfile: Boolean by lazy {
        environment.activeProfiles.contains("dev")
    }

    @GetMapping("/user")
    fun getUser(
        @AuthenticationPrincipal principal: OAuth2User?,
        @RequestHeader("Authorization", required = false) authHeader: String?
    ): ResponseEntity<Any> {
        logger.info { "AuthController.getUser called" }

        // Try JWT authentication first
        resolveJwtUser(jwtService.extractTokenFromHeader(authHeader))?.let { return ResponseEntity.ok(it) }

        // Fallback to OAuth2 authentication (for the OAuth2 callback)
        if (principal != null) {
            logger.debug { "OAuth2 principal resolved" }

            val auth = OAuth2AuthenticationToken(principal, emptyList(), "facebook")
            val user = userService.processOAuthPostLogin(auth)

            // Generate JWT token for the user
            val jwtToken = jwtService.generateToken(user.id, user.name, user.email)

            logger.info { "OAuth2 authentication successful for user ${user.id}" }

            // Return both user data and JWT token
            return ResponseEntity.ok(
                mapOf(
                    "user" to user,
                    "token" to jwtToken
                )
            )
        }

        logger.warn { "No valid authentication found, returning 401" }
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
    }

    /**
     * Resolves the caller from a bearer token, or null when the token is
     * missing, invalid, or points at a user that no longer exists.
     */
    private fun resolveJwtUser(token: String?): Any? {
        if (token == null) return null

        // Handle TestUser authentication — dev profile only
        if (token == TEST_TOKEN) return testUserOrNull()

        if (!jwtService.isTokenValid(token)) return null
        val userId = jwtService.extractUserId(token) ?: return null

        return try {
            userService.getUserById(userId).also {
                logger.debug { "JWT authentication successful for user ${it.id}" }
            }
        } catch (e: Exception) {
            logger.warn { "JWT authentication failed: ${e.message}" }
            null
        }
    }

    /** The fixed test identity, available on the dev profile only. */
    private fun testUserOrNull(): Map<String, Any?>? {
        if (!isDevProfile) return null

        logger.info { "TestUser authentication successful (dev profile)" }
        return mapOf(
            "id" to 0L,
            "name" to "Test User",
            "email" to "testuser@f1chatter.com",
            "profilePictureUrl" to null
        )
    }

    @GetMapping("/login-failed")
    fun loginFailed(): ResponseEntity<Map<String, String>> {
        logger.warn { "Login failed endpoint called" }
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(mapOf("error" to "Login failed"))
    }

    @GetMapping("/status")
    fun getAuthStatus(@AuthenticationPrincipal principal: OAuth2User?): ResponseEntity<Map<String, Any>> {
        logger.info { "Auth status check - principal: ${principal != null}" }
        return if (principal != null) {
            ResponseEntity.ok(mapOf("authenticated" to true))
        } else {
            ResponseEntity.ok(mapOf("authenticated" to false))
        }
    }

    @GetMapping("/oauth2/callback")
    fun oauthCallback(@AuthenticationPrincipal principal: OAuth2User?): ResponseEntity<String> {
        logger.info { "OAuth2 callback endpoint called with principal: ${principal != null}" }

        if (principal != null) {
            logger.debug { "OAuth2 callback - principal resolved" }

            val auth = OAuth2AuthenticationToken(principal, emptyList(), "facebook")
            val user = userService.processOAuthPostLogin(auth)

            // Generate JWT token for the user
            val jwtToken = jwtService.generateToken(user.id, user.name, user.email)

            logger.info { "OAuth2 callback successful for user ${user.id}" }

            // Redirect to frontend with token and safely-serialized user JSON
            val userMap = mapOf(
                "id" to user.id,
                "name" to user.name,
                "email" to user.email,
                "profilePictureUrl" to user.profilePictureUrl.orEmpty()
            )
            val userJson = objectMapper.writeValueAsString(userMap)
            val encodedUserJson = URLEncoder.encode(userJson, StandardCharsets.UTF_8.toString())

            // The token goes in the URL fragment, not the query string. A query
            // string reaches browser history, server and CDN access logs, and
            // the Referer header of every external request the landing page
            // makes. Fragments are never sent to any server.
            val redirectUrl = "$frontendUrl/#token=$jwtToken&user=$encodedUserJson"

            return ResponseEntity.status(HttpStatus.FOUND)
                .header("Location", redirectUrl)
                .build()
        }

        logger.warn { "OAuth2 callback failed - no principal" }
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
            .header("Content-Type", "text/html")
            .body("<html><body><h1>Login failed</h1></body></html>")
    }

    @GetMapping("/test-oauth")
    fun testOAuth(): ResponseEntity<Any> {
        if (!isDevProfile) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build()
        }
        logger.info { "OAuth2 test endpoint called" }
        return ResponseEntity.ok(
            mapOf(
                "message" to "OAuth2 endpoint accessible",
                "timestamp" to System.currentTimeMillis()
            )
        )
    }

    @GetMapping("/test-facebook-config")
    fun testFacebookConfig(
        @Value("\${spring.security.oauth2.client.registration.facebook.client-id:}") clientId: String,
        @Value("\${spring.security.oauth2.client.registration.facebook.client-secret:}") clientSecret: String,
        @Value("\${spring.security.oauth2.client.registration.facebook.redirect-uri:}") redirectUri: String
    ): ResponseEntity<Any> {
        if (!isDevProfile) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build()
        }
        logger.info { "Facebook config test endpoint called" }

        val config = mutableMapOf<String, Any>()

        config["clientIdConfigured"] = clientId.isNotBlank() && clientId != "dummy-client-id"
        config["clientSecretConfigured"] = clientSecret.isNotBlank() && clientSecret != "dummy-client-secret"
        config["redirectUriTemplate"] = redirectUri
        config["expectedRedirectUri"] = "https://formula1chatter.onrender.com/api/login/oauth2/code/facebook"
        config["successRedirectUrl"] = "https://formula1chatter.vercel.app/"

        config["oauth2AuthorizationUrl"] = "https://formula1chatter.onrender.com/api/oauth2/authorization/facebook"
        config["oauth2CallbackUrl"] = "https://formula1chatter.onrender.com/api/login/oauth2/code/facebook"

        return ResponseEntity.ok(config)
    }

    private companion object {
        const val TEST_TOKEN = "test-token"
    }
}
