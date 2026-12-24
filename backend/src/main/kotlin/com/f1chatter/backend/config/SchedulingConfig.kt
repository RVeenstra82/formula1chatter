package com.f1chatter.backend.config

import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile
import org.springframework.scheduling.annotation.EnableScheduling

/**
 * Enables the `@Scheduled` data sync jobs.
 *
 * Disabled under the `seed` profile: those jobs re-fetch the season from Jolpica and would
 * overwrite the data [TestDataSeeder] just put in place.
 */
@Configuration
@EnableScheduling
@Profile("!seed")
class SchedulingConfig
