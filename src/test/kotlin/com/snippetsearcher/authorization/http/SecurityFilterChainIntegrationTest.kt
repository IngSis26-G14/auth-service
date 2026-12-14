package com.snippetsearcher.authorization.http

import com.snippetsearcher.authorization.PostgreSqlIntegrationTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.Mockito.*
import org.springframework.http.MediaType
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.*
import kotlin.test.assertEquals

class SecurityFilterChainIntegrationTest : PostgreSqlIntegrationTest() {
    private val snippet = "00000000-0000-0000-0000-000000000001"
    private val key = "test-only-key-with-at-least-32-characters"
    private val registration = """{"snippetId":"$snippet","ownerId":"auth0|owner"}"""
    private fun human() = jwt().jwt { it.subject("auth0|owner").claim("https://printscript.example/user", true) }

    @Test fun `internal endpoints reject missing and incorrect keys`() {
        for (supplied in listOf(null, "incorrect")) {
            val register = post("/internal/permissions/register").contentType(MediaType.APPLICATION_JSON).content(registration)
            val lookup = get("/internal/permissions/$snippet/owner")
            val unregister = delete("/internal/permissions/$snippet").param("requesterId", "auth0|owner")
            if (supplied != null) {
                register.header("X-API-Key", supplied)
                unregister.header("X-API-Key", supplied)
                lookup.header("X-API-Key", supplied)
            }
            mvc.perform(register).andExpect(status().isUnauthorized)
            mvc.perform(unregister).andExpect(status().isUnauthorized)
            mvc.perform(lookup).andExpect(status().isUnauthorized)
        }
        assertEquals(0, jdbc.queryForObject("select count(*) from snippet_permissions", Int::class.java))
    }

    @Test fun `user bearer token alone cannot authenticate either internal operation`() {
        mvc.perform(post("/internal/permissions/register").header("Authorization", "Bearer user-token")
            .contentType(MediaType.APPLICATION_JSON).content(registration)).andExpect(status().isUnauthorized)
        mvc.perform(delete("/internal/permissions/$snippet").header("Authorization", "Bearer user-token")
            .param("requesterId", "auth0|owner")).andExpect(status().isUnauthorized)
        mvc.perform(get("/internal/permissions/$snippet/owner").header("Authorization", "Bearer user-token"))
            .andExpect(status().isUnauthorized)
        mvc.perform(get("/internal/permissions/$snippet/owner").with(human()))
            .andExpect(status().isUnauthorized)
        verifyNoInteractions(jwtDecoder)
        // Even an already authenticated human principal cannot bypass the API-key filter.
        mvc.perform(post("/internal/permissions/register").with(human())
            .contentType(MediaType.APPLICATION_JSON).content(registration)).andExpect(status().isUnauthorized)
    }

    @ParameterizedTest
    @ValueSource(strings = ["/users/me", "/users", "/auth/validate", "/permissions", "/permissions/00000000-0000-0000-0000-000000000001", "/permissions/00000000-0000-0000-0000-000000000001/users"])
    fun `user retrieval routes reject missing JWT and API key alone`(path: String) {
        mvc.perform(get(path)).andExpect(status().isUnauthorized)
        mvc.perform(get(path).header("X-API-Key", key)).andExpect(status().isUnauthorized)
    }

    @Test fun `user mutation routes reject API key alone`() {
        mvc.perform(post("/permissions/grant").header("X-API-Key", key)
            .contentType(MediaType.APPLICATION_JSON)
            .content("""{"snippetId":"$snippet","targetUserEmail":"reader@example.com"}"""))
            .andExpect(status().isUnauthorized)
        mvc.perform(delete("/permissions/{snippet}/users/{user}", snippet, "auth0|reader")
            .header("X-API-Key", key)).andExpect(status().isUnauthorized)
    }

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `machine or missing human claim is forbidden on all user routes`(missingClaim: Boolean) {
        val machine = jwt().jwt {
            it.subject("client@clients")
            if (!missingClaim) it.claim("https://printscript.example/user", false)
        }
        for (path in listOf("/auth/validate", "/users/me", "/users", "/permissions", "/permissions/$snippet", "/permissions/$snippet/users")) {
            mvc.perform(get(path).with(machine)).andExpect(status().isForbidden)
        }
        mvc.perform(post("/permissions/grant").with(machine).contentType(MediaType.APPLICATION_JSON)
            .content("""{"snippetId":"$snippet","targetUserEmail":"reader@example.com"}"""))
            .andExpect(status().isForbidden)
        mvc.perform(delete("/permissions/{snippet}/users/{user}", snippet, "auth0|reader").with(machine))
            .andExpect(status().isForbidden)
        assertEquals(0, jdbc.queryForObject("select count(*) from users", Int::class.java))
    }

    @Test fun `bearer filter uses controlled decoder and provisions human subject`() {
        val decoded = Jwt.withTokenValue("human-fixture").header("alg", "RS256")
            .subject("auth0|owner").claim("https://printscript.example/user", true).build()
        `when`(jwtDecoder.decode("human-fixture")).thenReturn(decoded)
        mvc.perform(get("/users/me").header("Authorization", "Bearer human-fixture"))
            .andExpect(status().isOk).andExpect(jsonPath("$.userId").value("auth0|owner"))
        verify(jwtDecoder).decode("human-fixture")
    }

    @Test fun `unauthorized methods and unknown routes are denied even with credentials`() {
        mvc.perform(put("/users/me").with(human())).andExpect(status().isForbidden)
        mvc.perform(post("/auth/validate").with(human())).andExpect(status().isForbidden)
        mvc.perform(post("/actuator/health").with(human())).andExpect(status().isForbidden)
        mvc.perform(get("/unknown").with(human())).andExpect(status().isForbidden)
        mvc.perform(get("/internal/permissions/register").header("X-API-Key", key)).andExpect(status().isForbidden)
        mvc.perform(post("/internal/unknown").header("X-API-Key", key)).andExpect(status().isForbidden)
    }
}
