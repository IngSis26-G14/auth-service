package com.snippetsearcher.authorization.models.snippet.dto

import java.util.UUID

data class RegisterSnippetRequest(
    val snippetId: UUID,
    @field:jakarta.validation.constraints.NotBlank
    @field:jakarta.validation.constraints.Size(max = 255)
    val ownerId: String,
)
