package com.f1chatter.backend.config

import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.stereotype.Component

@Component
class AuthenticationHelper {

    /**
     * Resolves the caller from the JWT only.
     *
     * The OAuth2 session principal is deliberately not accepted here. CSRF
     * protection is disabled and the session cookie is SameSite=None, so
     * honouring a session on state-changing endpoints would make them
     * reachable from another origin with the victim's cookie attached. The
     * session exists purely to carry the OAuth2 handshake; afterwards every
     * API call authenticates with the bearer token.
     */
    fun getAuthenticatedUserId(): Long {
        val authentication = SecurityContextHolder.getContext().authentication
            ?: error(NOT_AUTHENTICATED)

        val username = when (val principal = authentication.principal) {
            is UserDetails -> {
                check(principal.username != ANONYMOUS_USER) { NOT_AUTHENTICATED }
                principal.username
            }
            is String -> {
                check(principal != ANONYMOUS_USER) { NOT_AUTHENTICATED }
                principal
            }
            else -> error("$NOT_AUTHENTICATED. Please use a JWT token for API requests.")
        }

        return username.toLongOrNull() ?: error("Invalid user ID in token")
    }

    private companion object {
        const val NOT_AUTHENTICATED = "Not authenticated"
        const val ANONYMOUS_USER = "anonymousUser"
    }
}
