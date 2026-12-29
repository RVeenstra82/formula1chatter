package com.f1chatter.backend.service

import com.f1chatter.backend.dto.UserDto
import com.f1chatter.backend.model.User
import com.f1chatter.backend.repository.AuthTokenRepository
import com.f1chatter.backend.repository.PredictionRepository
import com.f1chatter.backend.repository.SentReminderRepository
import com.f1chatter.backend.repository.UserRepository
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.data.repository.findByIdOrNull
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.NoSuchElementException

@Service
class UserService(
    private val userRepository: UserRepository,
    private val predictionRepository: PredictionRepository,
    private val authTokenRepository: AuthTokenRepository,
    private val sentReminderRepository: SentReminderRepository
) {
    private val logger = KotlinLogging.logger {}

    fun processOAuthPostLogin(auth: OAuth2AuthenticationToken): UserDto {
        val attributes = auth.principal.attributes
        val facebookId = attributes["id"].toString()

        val user = userRepository.findByFacebookId(facebookId)
            ?: linkOrCreateFromOAuth(facebookId, attributes)

        val savedUser = userRepository.save(user)

        logger.info { "OAuth login completed for user ${savedUser.id}" }

        return UserDto(
            id = checkNotNull(savedUser.id),
            name = savedUser.name,
            email = savedUser.email,
            profilePictureUrl = savedUser.profilePictureUrl
        )
    }

    /**
     * Resolves the account for a Facebook login we have not seen before.
     *
     * If the address Facebook hands us already belongs to an account that
     * registered with a password, the two are the same person and the Facebook
     * id is attached to that account — otherwise the insert would collide with
     * the unique email index, and the user would end up with their predictions
     * split over two profiles. Facebook only releases addresses it has
     * verified itself, so this does not let a Facebook login claim an address
     * its owner never confirmed.
     */
    private fun linkOrCreateFromOAuth(facebookId: String, attributes: Map<String, Any>): User {
        val name = attributes["name"].toString()
        val profilePictureUrl = "https://graph.facebook.com/$facebookId/picture?type=large"
        val email = (attributes["email"] as? String)?.takeIf { it.isNotBlank() }?.trim()?.lowercase()

        val existingByEmail = email?.let { userRepository.findByEmail(it) }
        if (existingByEmail != null) {
            logger.info { "Linking Facebook login to existing account ${existingByEmail.id}" }
            return existingByEmail.copy(
                facebookId = facebookId,
                emailVerified = true,
                profilePictureUrl = existingByEmail.profilePictureUrl ?: profilePictureUrl
            )
        }

        return User(
            facebookId = facebookId,
            name = name,
            // Facebook only shares an address when the `email` scope is granted;
            // without it we mint a local placeholder so the column stays unique.
            email = email ?: "$facebookId@f1chatter.local",
            profilePictureUrl = profilePictureUrl,
            // Facebook verifies the addresses it releases, and the placeholder
            // is not an address anyone can receive mail on, so neither needs a
            // confirmation round of our own.
            emailVerified = true,
            createdAt = Instant.now()
        )
    }

    fun getUserById(id: Long): UserDto {
        val user = userRepository.findByIdOrNull(id)
            ?: throw NoSuchElementException("User not found with id: $id")

        // Log the id, never the name or email: this runs on every auth check
        // and would otherwise write personal data into the logs continuously.
        logger.debug { "Loaded user ${user.id}" }

        return UserDto(
            id = checkNotNull(user.id),
            name = user.name,
            email = user.email,
            profilePictureUrl = user.profilePictureUrl
        )
    }

    fun findByFacebookId(facebookId: String): UserDto? {
        val user = userRepository.findByFacebookId(facebookId) ?: return null
        return UserDto(
            id = checkNotNull(user.id),
            name = user.name,
            email = user.email,
            profilePictureUrl = user.profilePictureUrl
        )
    }

    /**
     * Transactional for two reasons: the predictions, the tokens and the user
     * row must disappear together or not at all, and Spring Data's derived
     * `deleteBy…` queries refuse to run without a transaction at all.
     */
    @Transactional
    fun deleteUserAndData(userId: Long) {
        val user = userRepository.findByIdOrNull(userId)
            ?: throw NoSuchElementException("User not found with id: $userId")
        // Remove all predictions for this user
        val userPredictions = predictionRepository.findByUserId(userId)
        if (userPredictions.isNotEmpty()) {
            predictionRepository.deleteAll(userPredictions)
        }
        // Any outstanding verification or reset links go too: they point at a
        // user row that is about to disappear, and they are personal data in
        // their own right (AVG art. 17).
        authTokenRepository.deleteByUserId(userId)
        // The reminder markers point at this user row too, and would hold the
        // delete back on their foreign key.
        sentReminderRepository.deleteByUserId(userId)
        // Finally delete the user
        userRepository.delete(user)
    }
}
