package com.f1chatter.backend.config

import com.f1chatter.backend.service.JwtService
import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.core.env.Environment
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.userdetails.User
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter

@Component
class JwtAuthenticationFilter(
    private val jwtService: JwtService,
    private val environment: Environment
) : OncePerRequestFilter() {

    private val log = KotlinLogging.logger {}

    private val isDevProfile: Boolean by lazy {
        environment.activeProfiles.contains("dev")
    }

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        val authHeader = request.getHeader("Authorization")
        val token = jwtService.extractTokenFromHeader(authHeader)

        if (token != null) {
            // Handle TestUser authentication — dev profile only
            if (token == "test-token" && isDevProfile) {
                log.debug { "TestUser authentication detected (dev profile)" }

                val userDetails: UserDetails = User.builder()
                    .username("0") // TestUser userId
                    .password("")
                    .authorities("USER")
                    .build()

                val authToken = UsernamePasswordAuthenticationToken(
                    userDetails,
                    null,
                    userDetails.authorities
                )
                authToken.details = WebAuthenticationDetailsSource().buildDetails(request)
                SecurityContextHolder.getContext().authentication = authToken

                log.debug { "TestUser authentication successful" }
            } else if (token != "test-token" && jwtService.isTokenValid(token)) {
                val userId = jwtService.extractUserId(token)
                val username = jwtService.extractUsername(token)
                val email = jwtService.extractEmail(token)

                if (userId != null && username != null && email != null) {
                    val userDetails: UserDetails = User.builder()
                        .username(userId.toString())
                        .password("")
                        .authorities(SimpleGrantedAuthority("USER"))
                        .build()

                    val authToken = UsernamePasswordAuthenticationToken(
                        userDetails,
                        null,
                        userDetails.authorities
                    )
                    authToken.details = WebAuthenticationDetailsSource().buildDetails(request)
                    SecurityContextHolder.getContext().authentication = authToken

                    log.debug { "JWT authentication successful for user: $username" }
                }
            } else {
                log.debug { "Invalid JWT token" }
            }
        }

        filterChain.doFilter(request, response)
    }
}
