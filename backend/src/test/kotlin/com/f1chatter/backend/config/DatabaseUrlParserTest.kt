package com.f1chatter.backend.config

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class DatabaseUrlParserTest {

    @Test
    fun `parses a Neon connection string without duplicating the query string`() {
        val parsed = DatabaseUrlParser.parse(
            "postgresql://f1user:secret@ep-cool-bird-123.eu-central-1.aws.neon.tech/neondb" +
                "?sslmode=require&channel_binding=require"
        )

        assertNotNull(parsed)
        assertEquals(
            "jdbc:postgresql://ep-cool-bird-123.eu-central-1.aws.neon.tech/neondb?sslmode=require",
            parsed!!.jdbcUrl
        )
        assertEquals("f1user", parsed.username)
        assertEquals("secret", parsed.password)
    }

    @Test
    fun `parses a Render style postgres url and adds sslmode`() {
        val parsed = DatabaseUrlParser.parse(
            "postgres://f1user:secret@dpg-abc123.frankfurt-postgres.render.com:5432/f1chatter"
        )

        assertEquals(
            "jdbc:postgresql://dpg-abc123.frankfurt-postgres.render.com:5432/f1chatter?sslmode=require",
            parsed!!.jdbcUrl
        )
        assertEquals("f1user", parsed.username)
        assertEquals("secret", parsed.password)
    }

    @Test
    fun `keeps an explicit sslmode and other supported parameters`() {
        val parsed = DatabaseUrlParser.parse(
            "postgresql://u:p@host/db?sslmode=verify-full&ApplicationName=f1chatter"
        )

        assertEquals(
            "jdbc:postgresql://host/db?sslmode=verify-full&ApplicationName=f1chatter",
            parsed!!.jdbcUrl
        )
    }

    @Test
    fun `handles passwords containing reserved characters`() {
        val parsed = DatabaseUrlParser.parse("postgresql://f1user:p%40ss%3Aword@host/db")

        assertEquals("jdbc:postgresql://host/db?sslmode=require", parsed!!.jdbcUrl)
        assertEquals("f1user", parsed.username)
        assertEquals("p@ss:word", parsed.password)
    }

    @Test
    fun `passes through a url that is already in JDBC form`() {
        val url = "jdbc:postgresql://host:5432/db?sslmode=require"
        val parsed = DatabaseUrlParser.parse(url)

        assertEquals(url, parsed!!.jdbcUrl)
        assertNull(parsed.username)
        assertNull(parsed.password)
    }

    @Test
    fun `returns null for blank or unsupported urls`() {
        assertNull(DatabaseUrlParser.parse(null))
        assertNull(DatabaseUrlParser.parse("  "))
        assertNull(DatabaseUrlParser.parse("mysql://user:pass@host/db"))
    }
}
