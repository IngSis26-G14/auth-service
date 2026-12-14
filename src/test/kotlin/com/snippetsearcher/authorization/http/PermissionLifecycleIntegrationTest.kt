package com.snippetsearcher.authorization.http

import com.snippetsearcher.authorization.PostgreSqlIntegrationTest
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.*
import kotlin.test.assertEquals

class PermissionLifecycleIntegrationTest : PostgreSqlIntegrationTest() {
    private val snippet = "00000000-0000-0000-0000-000000000001"
    private val owner = "auth0|user1"
    private val reader = "auth0|user2"
    private val key = "test-only-key-with-at-least-32-characters"

    // Mock authenticated principals exercise authorization, not JWT cryptography.
    private fun human(id: String) = jwt().jwt {
        it.subject(id)
            .claim("https://printscript.example/user", true)
            .claim("https://printscript.example/email", if (id == owner) "one@example.com" else "two@example.com")
            .claim("https://printscript.example/name", id)
    }

    private fun permission(id: String, level: String?, read: Boolean, write: Boolean, owns: Boolean) {
        val result = mvc.perform(get("/permissions/$snippet").with(human(id)))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.snippetId").value(snippet))
            .andExpect(jsonPath("$.userId").value(id))
            .andExpect(jsonPath("$.canRead").value(read))
            .andExpect(jsonPath("$.canWrite").value(write))
            .andExpect(jsonPath("$.isOwner").value(owns))
        if (level == null) result.andExpect(jsonPath("$.permission").value(org.hamcrest.Matchers.nullValue()))
        else result.andExpect(jsonPath("$.permission").value(level))
    }

    @Test fun `complete HTTP permission lifecycle`() {
        mvc.perform(get("/auth/validate").with(human(owner)))
            .andExpect(status().isOk).andExpect(jsonPath("$.userId").value(owner))
        mvc.perform(get("/users/me").with(human(reader)))
            .andExpect(status().isOk).andExpect(jsonPath("$.userId").value(reader))
        mvc.perform(post("/internal/permissions/register").header("X-API-Key", key)
            .contentType(MediaType.APPLICATION_JSON).content("""{"snippetId":"$snippet","ownerId":"$owner"}"""))
            .andExpect(status().isCreated)
        mvc.perform(get("/internal/permissions/$snippet/owner").header("X-API-Key", key))
            .andExpect(status().isOk).andExpect(jsonPath("$.snippetId").value(snippet))
            .andExpect(jsonPath("$.ownerId").value(owner))
        permission(owner, "OWNER", true, true, true)
        permission(reader, null, false, false, false)

        val grant = """{"snippetId":"$snippet","targetUserEmail":"two@example.com"}"""
        mvc.perform(post("/permissions/grant").with(human(reader))
            .param("requesterId", owner).contentType(MediaType.APPLICATION_JSON).content(grant))
            .andExpect(status().isForbidden).andExpect(jsonPath("$.status").value(403))
        permission(reader, null, false, false, false)
        mvc.perform(post("/permissions/grant").with(human(owner))
            .contentType(MediaType.APPLICATION_JSON).content(grant)).andExpect(status().isNoContent)
        permission(reader, "READ", true, false, false)

        mvc.perform(get("/permissions/$snippet/users").with(human(reader))).andExpect(status().isForbidden)
        mvc.perform(get("/permissions/$snippet/users").with(human(owner)))
            .andExpect(status().isOk).andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].ownerId").value(reader))
        mvc.perform(delete("/internal/permissions/$snippet").header("X-API-Key", key)
            .param("requesterId", reader)).andExpect(status().isForbidden)
        mvc.perform(delete("/permissions/{snippet}/users/{user}", snippet, reader).with(human(reader))
            .param("requesterId", owner)).andExpect(status().isForbidden)
        permission(reader, "READ", true, false, false)
        mvc.perform(delete("/permissions/{snippet}/users/{user}", snippet, owner).with(human(owner)))
            .andExpect(status().isBadRequest)
        permission(owner, "OWNER", true, true, true)
        mvc.perform(delete("/permissions/{snippet}/users/{user}", snippet, reader).with(human(owner)))
            .andExpect(status().isNoContent)
        permission(reader, null, false, false, false)
        mvc.perform(delete("/internal/permissions/$snippet").header("X-API-Key", key)
            .param("requesterId", owner)).andExpect(status().isNoContent)
        assertEquals(0, jdbc.queryForObject("select count(*) from snippet_permissions", Int::class.java))
        assertEquals(2, jdbc.queryForObject("select count(*) from users", Int::class.java))
        mvc.perform(get("/internal/permissions/$snippet/owner").header("X-API-Key", key))
            .andExpect(status().isNotFound)
        mvc.perform(get("/internal/permissions/00000000-0000-0000-0000-000000000099/owner").header("X-API-Key", key))
            .andExpect(status().isNotFound)
        permission(owner, null, false, false, false)
    }
}
