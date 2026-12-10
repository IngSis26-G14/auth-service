package com.snippetsearcher.authorization.security

import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException

@Component
class AuthenticatedUserProvider(
    @Value("\${auth0.claims.namespace}")
    private val namespace: String,
) {

    fun getUserId(jwt: Jwt): String {

        if (jwt.getClaimAsBoolean("$namespace/user") != true) {
            throw ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "User access token required"
            )
        }

        return jwt.subject
            ?.takeIf { it.isNotBlank() }
            ?: throw ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Missing token subject"
            )
    }

    fun getEmail(jwt: Jwt): String? =
        jwt.getClaimAsString("$namespace/email")

    fun getName(jwt: Jwt): String? =
        jwt.getClaimAsString("$namespace/name")
}