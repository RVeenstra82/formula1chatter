package com.f1chatter.backend.service

import com.f1chatter.backend.model.User
import com.f1chatter.backend.repository.AuthTokenRepository
import com.f1chatter.backend.repository.PredictionRepository
import com.f1chatter.backend.repository.SentReminderRepository
import com.f1chatter.backend.repository.UserRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.data.repository.findByIdOrNull
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken
import org.springframework.security.oauth2.core.user.DefaultOAuth2User
import java.util.NoSuchElementException

class UserServiceTest {

    private lateinit var userRepository: UserRepository
    private lateinit var predictionRepository: PredictionRepository
    private lateinit var authTokenRepository: AuthTokenRepository
    private lateinit var sentReminderRepository: SentReminderRepository
    private lateinit var userService: UserService

    @BeforeEach
    fun setup() {
        userRepository = mockk()
        predictionRepository = mockk()
        authTokenRepository = mockk(relaxed = true)
        sentReminderRepository = mockk(relaxed = true)
        userService = UserService(
            userRepository,
            predictionRepository,
            authTokenRepository,
            sentReminderRepository
        )
        mockkStatic("org.springframework.data.repository.CrudRepositoryExtensionsKt")
    }

    @Test
    fun `processOAuthPostLogin creates new user when user doesn't exist`() {
        // Arrange
        val facebookId = "123456789"
        val name = "John Doe"
        val email = "john@example.com"
        val profilePictureUrl = "https://graph.facebook.com/$facebookId/picture?type=large"

        val attributes = mapOf(
            "id" to facebookId,
            "name" to name,
            "email" to email
        )

        val principal = mockk<DefaultOAuth2User>()
        every { principal.attributes } returns attributes

        val auth = mockk<OAuth2AuthenticationToken>()
        every { auth.principal } returns principal

        // No existing user, under either identifier
        every { userRepository.findByFacebookId(facebookId) } returns null
        every { userRepository.findByEmail(email) } returns null

        val userSlot = slot<User>()
        val savedUser = User(
            id = 1L,
            facebookId = facebookId,
            name = name,
            email = email,
            profilePictureUrl = profilePictureUrl
        )
        every { userRepository.save(capture(userSlot)) } returns savedUser

        // Act
        val result = userService.processOAuthPostLogin(auth)

        // Assert
        verify { userRepository.findByFacebookId(facebookId) }
        verify { userRepository.save(any()) }

        assertEquals(facebookId, userSlot.captured.facebookId)
        assertEquals(name, userSlot.captured.name)
        assertEquals(email, userSlot.captured.email)
        assertEquals(profilePictureUrl, userSlot.captured.profilePictureUrl)

        assertEquals(1L, result.id)
        assertEquals(name, result.name)
        assertEquals(email, result.email)
        assertEquals(profilePictureUrl, result.profilePictureUrl)
    }

    @Test
    fun `processOAuthPostLogin returns existing user when user exists`() {
        // Arrange
        val facebookId = "123456789"
        val name = "John Doe"
        val email = "john@example.com"
        val profilePictureUrl = "https://graph.facebook.com/$facebookId/picture?type=large"

        val attributes = mapOf(
            "id" to facebookId,
            "name" to name,
            "email" to email
        )

        val principal = mockk<DefaultOAuth2User>()
        every { principal.attributes } returns attributes

        val auth = mockk<OAuth2AuthenticationToken>()
        every { auth.principal } returns principal

        // Existing user
        val existingUser = User(
            id = 1L,
            facebookId = facebookId,
            name = name,
            email = email,
            profilePictureUrl = profilePictureUrl
        )
        every { userRepository.findByFacebookId(facebookId) } returns existingUser
        every { userRepository.save(any()) } returns existingUser

        // Act
        val result = userService.processOAuthPostLogin(auth)

        // Assert
        verify { userRepository.findByFacebookId(facebookId) }
        verify { userRepository.save(any()) }

        assertEquals(1L, result.id)
        assertEquals(name, result.name)
        assertEquals(email, result.email)
        assertEquals(profilePictureUrl, result.profilePictureUrl)
    }

    @Test
    fun `processOAuthPostLogin marks a newly created Facebook account as verified`() {
        val facebookId = "987654321"
        val email = "verified@example.com"

        val principal = mockk<DefaultOAuth2User>()
        every { principal.attributes } returns mapOf(
            "id" to facebookId,
            "name" to "Jane Doe",
            "email" to email
        )
        val auth = mockk<OAuth2AuthenticationToken>()
        every { auth.principal } returns principal

        every { userRepository.findByFacebookId(facebookId) } returns null
        every { userRepository.findByEmail(email) } returns null

        val userSlot = slot<User>()
        every { userRepository.save(capture(userSlot)) } answers { userSlot.captured.copy(id = 7L) }

        userService.processOAuthPostLogin(auth)

        // Facebook only releases addresses it has verified itself, so these
        // accounts must not be asked to confirm again.
        assertTrue(userSlot.captured.emailVerified)
    }

    @Test
    fun `processOAuthPostLogin links a Facebook login to an existing email account`() {
        val facebookId = "555555555"
        val email = "existing@example.com"

        val principal = mockk<DefaultOAuth2User>()
        every { principal.attributes } returns mapOf(
            "id" to facebookId,
            "name" to "Facebook Name",
            "email" to email
        )
        val auth = mockk<OAuth2AuthenticationToken>()
        every { auth.principal } returns principal

        val existing = User(
            id = 3L,
            facebookId = null,
            name = "Email Name",
            email = email,
            profilePictureUrl = null,
            passwordHash = "hash",
            emailVerified = true
        )
        every { userRepository.findByFacebookId(facebookId) } returns null
        every { userRepository.findByEmail(email) } returns existing

        val userSlot = slot<User>()
        every { userRepository.save(capture(userSlot)) } answers { userSlot.captured }

        val result = userService.processOAuthPostLogin(auth)

        // One account, not two: the predictions must not end up split over a
        // second profile with the same address.
        assertEquals(3L, result.id)
        assertEquals(facebookId, userSlot.captured.facebookId)
        assertEquals("hash", userSlot.captured.passwordHash)
        assertEquals("Email Name", userSlot.captured.name)
    }

    @Test
    fun `processOAuthPostLogin falls back to a local address when Facebook shares none`() {
        val facebookId = "111222333"

        val principal = mockk<DefaultOAuth2User>()
        every { principal.attributes } returns mapOf("id" to facebookId, "name" to "No Email")
        val auth = mockk<OAuth2AuthenticationToken>()
        every { auth.principal } returns principal

        every { userRepository.findByFacebookId(facebookId) } returns null

        val userSlot = slot<User>()
        every { userRepository.save(capture(userSlot)) } answers { userSlot.captured.copy(id = 9L) }

        userService.processOAuthPostLogin(auth)

        assertEquals("$facebookId@f1chatter.local", userSlot.captured.email)
        verify(exactly = 0) { userRepository.findByEmail(any()) }
    }

    @Test
    fun `deleteUserAndData removes outstanding auth tokens`() {
        val userId = 4L
        val user = User(
            id = userId,
            facebookId = null,
            name = "Leaving User",
            email = "leaving@example.com",
            profilePictureUrl = null
        )

        every { userRepository.findByIdOrNull(userId) } returns user
        every { predictionRepository.findByUserId(userId) } returns emptyList()
        every { userRepository.delete(user) } returns Unit

        userService.deleteUserAndData(userId)

        verify { authTokenRepository.deleteByUserId(userId) }
        verify { userRepository.delete(user) }
    }

    @Test
    fun `getUserById returns user when found`() {
        // Arrange
        val userId = 1L
        val user = User(
            id = userId,
            facebookId = "123456789",
            name = "John Doe",
            email = "john@example.com",
            profilePictureUrl = "https://example.com/profile.jpg"
        )

        every { userRepository.findByIdOrNull(userId) } returns user
        every { userRepository.findByIdOrNull(userId) } returns user
        every { userRepository.findByIdOrNull(userId) } returns user

        // Act
        val result = userService.getUserById(userId)

        // Assert
        verify { userRepository.findByIdOrNull(userId) }

        assertEquals(userId, result.id)
        assertEquals(user.name, result.name)
        assertEquals(user.email, result.email)
        assertEquals(user.profilePictureUrl, result.profilePictureUrl)
    }

    @Test
    fun `getUserById throws exception when user not found`() {
        // Arrange
        val userId = 1L

        every { userRepository.findByIdOrNull(userId) } returns null

        // Act & Assert
        assertThrows<NoSuchElementException> {
            userService.getUserById(userId)
        }

        verify { userRepository.findByIdOrNull(userId) }
    }
}
