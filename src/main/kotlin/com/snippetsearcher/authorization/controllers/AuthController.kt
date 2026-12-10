package com.snippetsearcher.authorization.controllers

import com.snippetsearcher.authorization.models.ValidateTokenResponse
import com.snippetsearcher.authorization.services.UserService
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/auth")
class AuthController(
    private val userService: UserService,

    @Value("\${auth0.claims.namespace}")
    private val namespace: String,
) {

    @GetMapping("/validate")
    fun validateToken(
        @AuthenticationPrincipal jwt: Jwt,
    ): ValidateTokenResponse {

        if (jwt.getClaimAsBoolean("$namespace/user") != true) {
            throw ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "User access token required"
            )
        }

        val userId = jwt.subject
            ?: throw ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Missing token subject"
            )

        val email =
            jwt.getClaimAsString("$namespace/email")

        val name =
            jwt.getClaimAsString("$namespace/name")

        val user = userService.getOrCreateUser(
            userId,
            email,
            name,
        )

        return ValidateTokenResponse(
            userId = user.userId,
            email = user.email,
            name = user.name,
        )
    }
}