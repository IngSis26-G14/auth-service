package com.snippetsearcher.authorization.security

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.server.ResponseStatusException
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AuthenticatedUserProviderTest {
    private val provider = AuthenticatedUserProvider("https://printscript.example")
    private fun token(human: Boolean) = Jwt.withTokenValue("fixture")
        .header("alg", "RS256").subject("auth0|user1")
        .claim("https://printscript.example/user", human).build()

    @Test fun `human subject is preserved`() {
        assertEquals("auth0|user1", provider.getUserId(token(true)))
    }
    @Test fun `machine token is forbidden`() {
        assertEquals(403, assertThrows<ResponseStatusException> {
            provider.getUserId(token(false))
        }.statusCode.value())
    }
    @Test fun `optional claims may be absent`() {
        assertNull(provider.getEmail(token(true)))
        assertNull(provider.getName(token(true)))
    }
    @Test fun `blank subject is unauthorized`() {
        val jwt = Jwt.withTokenValue("fixture").header("alg", "RS256")
            .subject(" ").claim("https://printscript.example/user", true).build()
        assertEquals(401, assertThrows<ResponseStatusException> {
            provider.getUserId(jwt)
        }.statusCode.value())
    }
}
