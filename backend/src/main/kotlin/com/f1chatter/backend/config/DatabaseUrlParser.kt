package com.f1chatter.backend.config

import org.slf4j.LoggerFactory
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * A `DATABASE_URL` split into the parts Spring needs: a credential-free JDBC URL plus the
 * username and password as separate values.
 */
data class ParsedDatabaseUrl(
    val jdbcUrl: String,
    val username: String?,
    val password: String?
)

/**
 * Translates the connection strings hosting providers hand out into JDBC URLs.
 *
 * Supported input formats:
 *  - `postgresql://user:pass@host:port/db?sslmode=require` (Neon, Supabase)
 *  - `postgres://user:pass@host:port/db`                   (Render, Heroku-style)
 *  - `jdbc:postgresql://host:port/db?...`                  (passed through untouched)
 */
object DatabaseUrlParser {

    private val logger = LoggerFactory.getLogger(DatabaseUrlParser::class.java)

    private const val JDBC_PREFIX = "jdbc:postgresql:"
    private val SUPPORTED_SCHEMES = listOf("postgresql://", "postgres://")

    /** libpq options that the PostgreSQL JDBC driver does not understand. */
    private val UNSUPPORTED_JDBC_PARAMS = setOf("channel_binding")

    /**
     * Returns the parsed connection details, or `null` when [databaseUrl] is blank or uses a
     * scheme we do not recognise.
     */
    fun parse(databaseUrl: String?): ParsedDatabaseUrl? {
        if (databaseUrl.isNullOrBlank()) {
            return null
        }

        if (databaseUrl.startsWith(JDBC_PREFIX)) {
            return ParsedDatabaseUrl(databaseUrl, username = null, password = null)
        }

        val scheme = SUPPORTED_SCHEMES.firstOrNull { databaseUrl.startsWith(it) }
        if (scheme == null) {
            logger.warn(
                "DATABASE_URL has an unsupported scheme; expected one of {} or '{}'",
                SUPPORTED_SCHEMES,
                JDBC_PREFIX
            )
            return null
        }

        val remainder = databaseUrl.substring(scheme.length)
        // The password itself may contain '@', so split on the last one.
        val credentialSeparator = remainder.lastIndexOf('@')
        val authority = if (credentialSeparator >= 0) remainder.substring(credentialSeparator + 1) else remainder

        var username: String? = null
        var password: String? = null
        if (credentialSeparator > 0) {
            val credentials = remainder.substring(0, credentialSeparator)
            val colonIndex = credentials.indexOf(':')
            if (colonIndex >= 0) {
                username = decode(credentials.substring(0, colonIndex))
                password = decode(credentials.substring(colonIndex + 1))
            } else {
                username = decode(credentials)
            }
        }

        return ParsedDatabaseUrl(buildJdbcUrl(authority), username, password)
    }

    /**
     * Builds `jdbc:postgresql://host:port/db?<params>` from the credential-free part of the URL.
     *
     * Query parameters are preserved except for driver-incompatible ones, and `sslmode=require`
     * is added when the source URL does not already specify an sslmode.
     */
    private fun buildJdbcUrl(authority: String): String {
        val queryIndex = authority.indexOf('?')
        val hostAndDatabase = if (queryIndex >= 0) authority.substring(0, queryIndex) else authority
        val rawQuery = if (queryIndex >= 0) authority.substring(queryIndex + 1) else ""

        val params = LinkedHashMap<String, String>()
        rawQuery.split('&')
            .filter { it.isNotBlank() }
            .forEach { param ->
                val separator = param.indexOf('=')
                val key = if (separator >= 0) param.substring(0, separator) else param
                val value = if (separator >= 0) param.substring(separator + 1) else ""
                if (key in UNSUPPORTED_JDBC_PARAMS) {
                    logger.debug("Dropping unsupported JDBC parameter '{}'", key)
                } else {
                    params[key] = value
                }
            }

        params.putIfAbsent("sslmode", "require")

        val query = params.entries.joinToString("&") { "${it.key}=${it.value}" }
        return "$JDBC_PREFIX//${hostAndDatabase.trimEnd('/')}?$query"
    }

    private fun decode(value: String): String = URLDecoder.decode(value, StandardCharsets.UTF_8)
}
