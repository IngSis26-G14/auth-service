package com.snippetsearcher.authorization.controllers

import com.snippetsearcher.authorization.models.ValidateTokenResponse
import com.snippetsearcher.authorization.security.AuthenticatedUserProvider
import com.snippetsearcher.authorization.services.UserService
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/auth")
class AuthController(
    private val userService: UserService,
    private val authenticatedUserProvider: AuthenticatedUserProvider,
) {

    @GetMapping("/validate")
    fun validateToken(
        @AuthenticationPrincipal jwt: Jwt,
    ): ValidateTokenResponse {

        val userId = authenticatedUserProvider.getUserId(jwt)
        val email = authenticatedUserProvider.getEmail(jwt)
        val name = authenticatedUserProvider.getName(jwt)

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