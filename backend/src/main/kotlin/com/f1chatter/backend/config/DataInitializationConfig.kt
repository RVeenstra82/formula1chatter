package com.f1chatter.backend.config

import com.f1chatter.backend.service.DataSyncService
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.ApplicationListener
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Profile

/**
 * Pulls the live season from Jolpica on startup. Disabled under the `seed` profile, where
 * [TestDataSeeder] supplies the data instead and a live sync would overwrite it.
 */
@Configuration
@Profile("!seed")
class DataInitializationConfig(
    private val dataSyncService: DataSyncService
) : ApplicationListener<ApplicationReadyEvent> {

    override fun onApplicationEvent(event: ApplicationReadyEvent) {
        dataSyncService.initializeData()
    }
}
