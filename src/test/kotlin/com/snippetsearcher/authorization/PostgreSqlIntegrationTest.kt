package com.snippetsearcher.authorization

import org.junit.jupiter.api.BeforeEach
import org.springframework.test.annotation.DirtiesContext
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer

@SpringBootTest(properties = [
    "spring.security.oauth2.resourceserver.jwt.issuer-uri=https://issuer.example.invalid/",
    "spring.security.oauth2.resourceserver.jwt.audiences[0]=https://printscript-api",
    "auth0.claims.namespace=https://printscript.example",
    "app.security.service-api-key=test-only-key-with-at-least-32-characters",
    "app.security.allowed-origins=http://localhost:3000",
])
@AutoConfigureMockMvc
@Testcontainers
// Each class restarts the container; discard its context so no cached datasource uses an old port.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
abstract class PostgreSqlIntegrationTest {
    @BeforeEach
    fun clearTestDatabase() {
        // The dynamic properties below always point to this disposable container.
        jdbc.update("delete from snippet_permissions")
        jdbc.update("delete from snippet_ownership_lifecycle")
        jdbc.update("delete from users")
    }

    // This context test does not exercise JWT decoding or contact a live Auth0 tenant.
    @MockitoBean
    lateinit var jwtDecoder: JwtDecoder

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mvc: MockMvc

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
