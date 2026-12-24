package com.f1chatter.backend.config

import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary
import javax.sql.DataSource

@Configuration
class DatabaseConfig {

    private val logger = LoggerFactory.getLogger(DatabaseConfig::class.java)

    @Bean
    @Primary
    @ConfigurationProperties("spring.datasource")
    fun dataSourceProperties(): DataSourceProperties {
        val properties = DataSourceProperties()

        // Get the DATABASE_URL from environment
        val databaseUrl = System.getenv("DATABASE_URL")
        logger.info("DATABASE_URL from environment: ${databaseUrl?.take(URL_LOG_PREFIX_LENGTH)}...")

        if (databaseUrl != null && databaseUrl.startsWith(POSTGRES_SCHEME)) {
            val (username, password) = resolveCredentials(databaseUrl)

            // Create a clean JDBC URL without credentials
            val cleanUrl = createCleanJdbcUrl(databaseUrl)
            properties.url = cleanUrl
            properties.username = username
            properties.password = password

            logger.info("Clean JDBC URL: ${cleanUrl.take(CLEAN_URL_LOG_PREFIX_LENGTH)}...")
        }

        return properties
    }

    /**
     * Separate DB_USERNAME/DB_PASSWORD win; otherwise the credentials are read
     * out of the userinfo part of DATABASE_URL.
     */
    private fun resolveCredentials(databaseUrl: String): Pair<String?, String?> {
        val dbUsername = System.getenv("DB_USERNAME")
        val dbPassword = System.getenv("DB_PASSWORD")

        if (dbUsername != null && dbPassword != null) {
            logger.info("Using separate DB_USERNAME and DB_PASSWORD environment variables")
            return dbUsername to dbPassword
        }

        logger.info("Extracting username and password from DATABASE_URL")
        return try {
            parseCredentialsFromUrl(databaseUrl) ?: (null to null)
        } catch (e: IndexOutOfBoundsException) {
            logger.warn("Failed to parse credentials from DATABASE_URL: ${e.message}")
            // If parsing fails, use the separate environment variables or defaults
            (dbUsername ?: DEFAULT_DB_USER) to (dbPassword ?: DEFAULT_DB_PASSWORD)
        }
    }

    private fun parseCredentialsFromUrl(databaseUrl: String): Pair<String, String>? {
        val urlParts = databaseUrl.substring(POSTGRES_SCHEME.length)
        val atIndex = urlParts.indexOf("@")
        if (atIndex <= 0) return null

        val credentials = urlParts.substring(0, atIndex)
        val colonIndex = credentials.indexOf(":")
        if (colonIndex <= 0) return null

        logger.info("Extracted username and password from DATABASE_URL")
        return credentials.substring(0, colonIndex) to credentials.substring(colonIndex + 1)
    }

    private fun createCleanJdbcUrl(databaseUrl: String): String {
        // Remove credentials from the URL and convert to JDBC format
        val urlWithoutProtocol = databaseUrl.substring(POSTGRES_SCHEME.length)
        val atIndex = urlWithoutProtocol.indexOf("@")

        return if (atIndex > 0) {
            // Extract the part after @ (host:port/database)
            val hostAndDatabase = urlWithoutProtocol.substring(atIndex + 1)
            "jdbc:postgresql://$hostAndDatabase?sslmode=require"
        } else {
            // No credentials in URL, just convert protocol
            databaseUrl.replace(POSTGRES_SCHEME, "jdbc:postgresql://") + "?sslmode=require"
        }
    }

    @Bean
    @Primary
    fun dataSource(properties: DataSourceProperties): DataSource {
        return properties.initializeDataSourceBuilder().build()
    }

    private companion object {
        const val POSTGRES_SCHEME = "postgresql://"
        const val DEFAULT_DB_USER = "postgres"
        const val DEFAULT_DB_PASSWORD = "postgres"

        // Only a prefix of the URL is logged: the rest carries credentials.
        const val URL_LOG_PREFIX_LENGTH = 20
        const val CLEAN_URL_LOG_PREFIX_LENGTH = 50
    }
}
