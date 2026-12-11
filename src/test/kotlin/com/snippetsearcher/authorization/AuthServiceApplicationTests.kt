package com.snippetsearcher.authorization

import org.junit.jupiter.api.Test
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import kotlin.test.assertEquals

class AuthServiceApplicationTests : PostgreSqlIntegrationTest() {
    @Test
    fun contextLoads() {
        // Startup also runs Flyway and Hibernate's ddl-auto=validate against PostgreSQL.
        assertEquals(1, jdbc.queryForObject(
            "select count(*) from flyway_schema_history where version = '1' and success = true",
            Int::class.java,
        ))
        assertEquals(0, jdbc.queryForObject("select count(*) from users", Int::class.java))
        assertEquals(0, jdbc.queryForObject("select count(*) from snippet_permissions", Int::class.java))
    }

    @Test
    fun `public health is accessible`() {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk)
    }

    @Test
    fun `user endpoints require JWT authentication even with an internal key`() {
        mvc.perform(get("/users/me")).andExpect(status().isUnauthorized)
        mvc.perform(get("/users/me").header("X-API-Key", "test-only-key-with-at-least-32-characters"))
            .andExpect(status().isUnauthorized)
    }

}
