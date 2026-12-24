package com.f1chatter.backend.model

import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table

@Entity
@Table(
    name = "drivers",
    indexes = [
        Index(name = "idx_drivers_code", columnList = "code"),
        Index(name = "idx_drivers_constructor_id", columnList = "constructor_id")
    ]
)
data class Driver(
    @Id
    val id: String,

    val code: String,
    val permanentNumber: String?,
    val givenName: String,
    val familyName: String,
    val dateOfBirth: String,
    val nationality: String,
    val url: String,

    @ManyToOne(fetch = jakarta.persistence.FetchType.EAGER)
    @JoinColumn(name = "constructor_id")
    var constructor: Constructor? = null,

    var profilePictureUrl: String? = null,

    /**
     * Position in the current season's driver standings, or null for a driver who has not
     * started a race yet. Used to tell a team's race drivers apart from reserve drivers who
     * only stood in for a race or two, since a stand-in always ends up further down.
     */
    var standingsPosition: Int? = null
)
