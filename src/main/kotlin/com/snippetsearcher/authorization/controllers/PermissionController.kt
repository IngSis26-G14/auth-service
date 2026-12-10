package com.snippetsearcher.authorization.controllers

import com.snippetsearcher.authorization.models.permission.dto.GrantPermissionRequest
import com.snippetsearcher.authorization.models.permission.dto.PermissionResponse
import com.snippetsearcher.authorization.models.permission.dto.SnippetPermissionInfo
import com.snippetsearcher.authorization.security.AuthenticatedUserProvider
import com.snippetsearcher.authorization.services.PermissionService
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.*
import java.util.UUID

@RestController
@RequestMapping("/permissions")
class PermissionController(
    private val permissionService: PermissionService,
    private val authenticatedUserProvider: AuthenticatedUserProvider,
) {

    @GetMapping
    fun getAccessibleSnippets(
        @AuthenticationPrincipal jwt: Jwt,
    ): List<SnippetPermissionInfo> {

        val userId =
            authenticatedUserProvider.getUserId(jwt)

        return permissionService
            .getUserAccessibleSnippets(userId)
    }

    @GetMapping("/{snippetId}")
    fun getPermission(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable snippetId: UUID,
    ): PermissionResponse {

        val userId =
            authenticatedUserProvider.getUserId(jwt)

        return permissionService
            .getUserPermission(userId, snippetId)
    }

    @PostMapping("/grant")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun grantPermission(
        @AuthenticationPrincipal jwt: Jwt,
        @jakarta.validation.Valid @RequestBody request: GrantPermissionRequest,
    ) {

        val requesterId =
            authenticatedUserProvider.getUserId(jwt)

        permissionService.grantPermission(
            requesterId = requesterId,
            snippetId = request.snippetId,
            targetUserEmail = request.targetUserEmail,
        )
    }

    @DeleteMapping("/{snippetId}/users/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun revokePermission(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable snippetId: UUID,
        @PathVariable userId: String,
    ) {

        val requesterId =
            authenticatedUserProvider.getUserId(jwt)

        permissionService.revokePermission(
            requesterId = requesterId,
            snippetId = snippetId,
            targetUserId = userId,
        )
    }

    @GetMapping("/{snippetId}/users")
    fun getSnippetPermissions(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable snippetId: UUID,
    ): List<SnippetPermissionInfo> {

        val requesterId =
            authenticatedUserProvider.getUserId(jwt)

        return permissionService.getSnippetPermissions(
            requesterId,
            snippetId,
        )
    }
}