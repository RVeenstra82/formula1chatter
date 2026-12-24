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
            ?: throw IllegalStateException("Not authenticated")

        val username = when (val principal = authentication.principal) {
            is UserDetails -> {
                if (principal.username == "anonymousUser") throw IllegalStateException("Not authenticated")
                principal.username
            }
            is String -> {
                if (principal == "anonymousUser") throw IllegalStateException("Not authenticated")
                principal
            }
            else -> throw IllegalStateException("Not authenticated. Please use a JWT token for API requests.")
        }

        return username.toLongOrNull() ?: throw IllegalStateException("Invalid user ID in token")
    }
}
