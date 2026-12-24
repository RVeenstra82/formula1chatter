package com.f1chatter.backend.config

import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary
import javax.sql.DataSource

/**
 * Builds the DataSource from the `DATABASE_URL` the hosting provider injects (see
 * [DatabaseUrlParser] for the accepted formats).
 *
 * Credentials come from `DB_USERNAME`/`DB_PASSWORD` when both are set, otherwise they are taken
 * from the URL. The JDBC URL handed to Spring never contains credentials.
 */
@Configuration
class DatabaseConfig {

    private val logger = LoggerFactory.getLogger(DatabaseConfig::class.java)

    @Bean
    @Primary
    @ConfigurationProperties("spring.datasource")
    fun dataSourceProperties(): DataSourceProperties {
        val properties = DataSourceProperties()

        val parsed = DatabaseUrlParser.parse(System.getenv("DATABASE_URL"))
        if (parsed == null) {
            logger.info("No usable DATABASE_URL set; falling back to spring.datasource.* configuration")
            return properties
        }

        properties.url = parsed.jdbcUrl

        val envUsername = System.getenv("DB_USERNAME")
        val envPassword = System.getenv("DB_PASSWORD")
        if (!envUsername.isNullOrBlank() && !envPassword.isNullOrBlank()) {
            properties.username = envUsername
            properties.password = envPassword
            logger.info("Using DB_USERNAME and DB_PASSWORD environment variables")
        } else {
            properties.username = parsed.username
            properties.password = parsed.password
            if (parsed.username == null) {
                logger.warn("DATABASE_URL contains no credentials and DB_USERNAME/DB_PASSWORD are not set")
            } else {
                logger.info("Extracted credentials for user '{}' from DATABASE_URL", parsed.username)
            }
        }

        logger.info("Resolved JDBC URL: {}", properties.url)
        return properties
    }

    @Bean
    @Primary
    fun dataSource(properties: DataSourceProperties): DataSource {
        return properties.initializeDataSourceBuilder().build()
    }
}
