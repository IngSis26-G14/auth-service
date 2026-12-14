package com.snippetsearcher.authorization.controllers

import com.snippetsearcher.authorization.models.snippet.dto.RegisterSnippetRequest
import com.snippetsearcher.authorization.services.PermissionService
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import java.util.UUID

@RestController
@RequestMapping("/internal/permissions")
class InternalPermissionController(
    private val permissionService: PermissionService,
) {

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    fun registerSnippet(
        @jakarta.validation.Valid @RequestBody request: RegisterSnippetRequest,
    ) {

        permissionService.registerSnippet(
            snippetId = request.snippetId,
            ownerId = request.ownerId,
        )
    }

    @DeleteMapping("/{snippetId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun unregisterSnippet(
        @PathVariable snippetId: UUID,
        @RequestParam requesterId: String,
    ) {

        permissionService.unregisterSnippet(
            snippetId = snippetId,
            requesterId = requesterId,
        )
    }
    data class OwnerResponse(val snippetId: UUID, val ownerId: String)

    @GetMapping("/{snippetId}/owner")
    fun getOwner(@PathVariable snippetId: UUID): OwnerResponse =
        OwnerResponse(snippetId, permissionService.getInternalOwner(snippetId))
}