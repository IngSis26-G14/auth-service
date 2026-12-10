package com.snippetsearcher.authorization

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.test.assertEquals

@SpringBootTest(properties = [
    "spring.security.oauth2.resourceserver.jwt.issuer-uri=https://issuer.example.invalid/",
    "spring.security.oauth2.resourceserver.jwt.audiences[0]=https://printscript-api",
    "auth0.claims.namespace=https://printscript.example",
    "app.security.service-api-key=test-only-key-with-at-least-32-characters",
    "app.security.allowed-origins=http://localhost:3000",
])
@AutoConfigureMockMvc
@Testcontainers
class AuthServiceApplicationTests {
    // This context test does not exercise JWT decoding or contact a live Auth0 tenant.
    @MockitoBean
    lateinit var jwtDecoder: JwtDecoder

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mvc: MockMvc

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

    companion object {
        @Container
        @JvmField
        val postgres = PostgreSQLContainer("postgres:16.6-alpine")
            .withDatabaseName("auth_service_test")
            .withUsername("test")
            .withPassword("test")

        @DynamicPropertySource
        @JvmStatic
        fun databaseProperties(registry: DynamicPropertyRegistry) {
            registry.add("spring.datasource.url", postgres::getJdbcUrl)
            registry.add("spring.datasource.username", postgres::getUsername)
            registry.add("spring.datasource.password", postgres::getPassword)
        }
    }
}
