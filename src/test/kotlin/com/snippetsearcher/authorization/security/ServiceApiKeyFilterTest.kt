package com.snippetsearcher.authorization.security

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.core.context.SecurityContextHolder
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ServiceApiKeyFilterTest {
    private val key = "test-only-key-with-at-least-32-characters"
    @AfterEach fun clearContext() = SecurityContextHolder.clearContext()
    @Test fun `missing and incorrect keys fail closed`() {
        for (supplied in listOf(null, "incorrect")) {
            val request = MockHttpServletRequest()
            supplied?.let { request.addHeader("X-API-Key", it) }
            val response = MockHttpServletResponse()
            var called = false
            ServiceApiKeyFilter(key).doFilter(request, response) { _, _ -> called = true }
            assertEquals(401, response.status)
            assertFalse(called)
        }
    }
    @Test fun `correct key creates dedicated authority without credentials`() {
        val request = MockHttpServletRequest().apply { addHeader("X-API-Key", key) }
        var called = false
        ServiceApiKeyFilter(key).doFilter(request, MockHttpServletResponse()) { _, _ -> called = true }
        assertTrue(called)
        val authentication = requireNotNull(SecurityContextHolder.getContext().authentication)
        assertEquals(listOf("ROLE_INTERNAL_SERVICE"), authentication.authorities.map { it.authority })
        assertEquals(null, authentication.credentials)
    }
    @Test fun `empty short and placeholder keys are rejected`() {
        for (invalid in listOf("", "short", "placeholder".repeat(5))) {
            assertThrows<IllegalArgumentException> { ServiceApiKeyFilter(invalid) }
        }
    }
}
