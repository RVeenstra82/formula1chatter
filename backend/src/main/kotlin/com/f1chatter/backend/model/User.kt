package com.f1chatter.backend.model

import jakarta.persistence.CascadeType
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.OneToMany
import jakarta.persistence.Table

@Entity
@Table(
    name = "users",
    indexes = [
        Index(name = "idx_users_facebook_id", columnList = "facebookId", unique = true),
        Index(name = "idx_users_email", columnList = "email")
    ]
)
data class User(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,

    val facebookId: String,
    val name: String,
    val email: String,
    val profilePictureUrl: String?,

    @OneToMany(mappedBy = "user", cascade = [CascadeType.ALL], orphanRemoval = true)
    val predictions: MutableList<Prediction> = mutableListOf()
) {
    companion object {
        val TEST_USER = User(
            id = 0L,
            facebookId = "test-user",
            name = "Test User",
            email = "testuser@f1chatter.com",
            profilePictureUrl = null
        )
    }
}
