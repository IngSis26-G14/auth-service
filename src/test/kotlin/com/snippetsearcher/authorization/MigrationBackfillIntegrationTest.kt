package com.snippetsearcher.authorization

import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import org.testcontainers.postgresql.PostgreSQLContainer
import java.sql.DriverManager
import java.util.UUID
import kotlin.test.assertEquals

class MigrationBackfillIntegrationTest {
    @Test fun `V2 backfills only actual owners without changing permissions`() {
        PostgreSQLContainer("postgres:16.6-alpine").use { postgres ->
            postgres.start()
            val v1 = Flyway.configure().dataSource(postgres.jdbcUrl, postgres.username, postgres.password)
                .locations("classpath:db/migration").target("1").load()
            v1.migrate()
            val owned = UUID.randomUUID()
            val unowned = UUID.randomUUID()
            DriverManager.getConnection(postgres.jdbcUrl, postgres.username, postgres.password).use { connection ->
                connection.prepareStatement("insert into users(id, email) values ('owner', 'owner@example.com'), ('reader', 'reader@example.com')").executeUpdate()
                connection.prepareStatement("insert into snippet_permissions(id, snippet_id, user_id, permission) values (?, ?, 'owner', 'OWNER'), (?, ?, 'reader', 'WRITE'), (?, ?, 'reader', 'READ')").use { statement ->
                    statement.setObject(1, UUID.randomUUID()); statement.setObject(2, owned)
                    statement.setObject(3, UUID.randomUUID()); statement.setObject(4, owned)
                    statement.setObject(5, UUID.randomUUID()); statement.setObject(6, unowned)
                    statement.executeUpdate()
                }
            }
            Flyway.configure().dataSource(postgres.jdbcUrl, postgres.username, postgres.password)
                .locations("classpath:db/migration").load().migrate()
            DriverManager.getConnection(postgres.jdbcUrl, postgres.username, postgres.password).use { connection ->
                connection.prepareStatement("select owner_id, state from snippet_ownership_lifecycle where snippet_id = ?").use { statement ->
                    statement.setObject(1, owned)
                    statement.executeQuery().use { result ->
                        kotlin.test.assertTrue(result.next())
                        assertEquals("owner", result.getString(1))
                        assertEquals("REGISTERED", result.getString(2))
                        kotlin.test.assertFalse(result.next())
                    }
                }
                connection.createStatement().executeQuery("select count(*) from snippet_ownership_lifecycle").use { result ->
                    result.next(); assertEquals(1, result.getInt(1))
                }
                connection.createStatement().executeQuery("select permission, count(*) from snippet_permissions group by permission order by permission").use { result ->
                    val counts = mutableMapOf<String, Int>()
                    while (result.next()) counts[result.getString(1)] = result.getInt(2)
                    assertEquals(mapOf("OWNER" to 1, "READ" to 1, "WRITE" to 1), counts)
                }
                connection.createStatement().executeQuery("select count(*) from users").use { result ->
                    result.next(); assertEquals(2, result.getInt(1))
                }
            }
        }
    }
}
