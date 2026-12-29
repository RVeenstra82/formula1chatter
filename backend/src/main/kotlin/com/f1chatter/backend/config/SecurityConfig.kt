package com.f1chatter.backend.config

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
class SecurityConfig(
    private val jwtAuthenticationFilter: JwtAuthenticationFilter,
    @param:org.springframework.beans.factory.annotation.Value("\${app.frontend-url}") private val frontendUrl: String,
    @param:org.springframework.beans.factory.annotation.Value(
        "\${app.cors.allowed-origins}"
    ) private val allowedOrigins: List<String>
) {

    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http
            .cors { it.configurationSource(corsConfigurationSource()) }
            .csrf { it.disable() }
            // Matchers use servlet-relative paths (context-path /api is stripped)
            .authorizeHttpRequests { auth ->
                auth
                    // Email sign-in and recovery: reachable without a token by
                    // definition, and each one rate-limited in the service layer.
                    .requestMatchers(
                        HttpMethod.POST,
                        "/auth/register",
                        "/auth/login",
                        "/auth/verify-email",
                        "/auth/resend-verification",
                        "/auth/forgot-password",
                        "/auth/reset-password",
                        // Stopping reminder mail must work from the inbox,
                        // without signing in; the token only ever switches
                        // mail off, never on.
                        "/auth/unsubscribe-reminders"
                    ).permitAll()
                    .requestMatchers("/auth/user").authenticated()
                    .requestMatchers("/predictions/user/**").authenticated()
                    .requestMatchers("/sprint-predictions/user/**").authenticated()
                    // Endpoints below expose participant names, so they stay behind login.
                    // AntPathMatcher's `/**` also matches the bare path, so this one pattern
                    // covers /leaderboard as well as /leaderboard/history.
                    .requestMatchers("/predictions/leaderboard/**").authenticated()
                    .requestMatchers("/predictions/race/*/results").authenticated()
                    .requestMatchers("/sprint-predictions/sprint-race/*/results").authenticated()
                    .requestMatchers(HttpMethod.POST, "/predictions/**").authenticated()
                    .requestMatchers(HttpMethod.POST, "/sprint-predictions/**").authenticated()
                    .requestMatchers(HttpMethod.DELETE, "/users/me").authenticated()
                    // Everything under /users/me is about the caller's own
                    // account, so none of it is reachable without a token.
                    .requestMatchers("/users/me/**").authenticated()
                    // The stats page is gated in the UI; without this the API
                    // still hands out player names and scores to anyone asking.
                    .requestMatchers("/stats/**").authenticated()
                    .requestMatchers("/**").permitAll()
            }
            .exceptionHandling { exceptions ->
                exceptions.authenticationEntryPoint(apiAuthenticationEntryPoint())
            }
            .oauth2Login { oauth2 ->
                oauth2
                    .defaultSuccessUrl("/auth/oauth2/callback", true)
                    .failureUrl("/auth/login-failed")
                    .authorizationEndpoint { auth ->
                        auth.baseUri("/oauth2/authorization")
                    }
            }
            .logout { logout ->
                logout
                    .logoutUrl("/logout")
                    .logoutSuccessUrl("$frontendUrl/")
                    .invalidateHttpSession(true)
                    .deleteCookies("JSESSIONID")
                    .permitAll()
            }
            .sessionManagement { session ->
                session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
            }
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter::class.java)

        return http.build()
    }

    /**
     * Returns 401 with JSON body for unauthenticated API requests
     * instead of redirecting to the OAuth2 login page.
     */
    private fun apiAuthenticationEntryPoint() = AuthenticationEntryPoint {
            _: HttpServletRequest,
            response: HttpServletResponse,
            _,
        ->
        response.status = HttpServletResponse.SC_UNAUTHORIZED
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        response.writer.write("""{"error":"Not authenticated. Please use a JWT token for API requests."}""")
    }

    /**
     * BCrypt at the Spring Security default strength (10). It is deliberately
     * slow and salts every hash, so a stolen `users` table cannot be run
     * through a rainbow table, and raising the cost later only means raising
     * this number — existing hashes carry their own strength.
     */
    @Bean
    fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder()

    @Bean
    fun corsConfigurationSource(): CorsConfigurationSource {
        val configuration = CorsConfiguration()
        configuration.allowedOrigins = allowedOrigins
        configuration.allowedMethods = listOf("GET", "POST", "PUT", "DELETE", "OPTIONS")
        configuration.allowedHeaders = listOf("*")
        configuration.allowCredentials = true
        configuration.exposedHeaders = listOf("Set-Cookie")

        val source = UrlBasedCorsConfigurationSource()
        source.registerCorsConfiguration("/**", configuration)
        return source
    }
}
