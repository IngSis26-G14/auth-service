package com.snippetsearcher.authorization.controllers

import com.snippetsearcher.authorization.models.users.dto.FoundUsersDto
import com.snippetsearcher.authorization.models.users.dto.UserResponse
import com.snippetsearcher.authorization.security.AuthenticatedUserProvider
import com.snippetsearcher.authorization.services.UserService
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/users")
class UserController(
    private val userService: UserService,
    private val authenticatedUserProvider: AuthenticatedUserProvider,
) {

    @GetMapping("/me")
    fun getCurrentUser(
        @AuthenticationPrincipal jwt: Jwt,
    ): UserResponse {

        return userService.getOrCreateUser(
            authenticatedUserProvider.getUserId(jwt),
            authenticatedUserProvider.getEmail(jwt),
            authenticatedUserProvider.getName(jwt),
        )
    }

    @GetMapping
    fun searchUsers(
        @AuthenticationPrincipal jwt: Jwt,

        @RequestParam(required = false)
        email: String?,

        @RequestParam(defaultValue = "0")
        page: Int,

        @RequestParam(defaultValue = "10")
        pageSize: Int,
    ): FoundUsersDto {

        if (page < 0 || pageSize !in 1..100) {
            throw ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Invalid pagination parameters"
            )
        }

        val userId = authenticatedUserProvider.getUserId(jwt)

        if (email.isNullOrBlank()) {
            return FoundUsersDto(
                totalCount = 0,
                users = emptyList(),
            )
        }

        return userService.searchUsersWithPagination(
            userId,
            email,
            page,
            pageSize,
        )
    }
}