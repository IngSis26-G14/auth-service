package com.snippetsearcher.authorization.models.permission.dto

import java.util.UUID

data class GrantPermissionRequest(
    val snippetId: UUID,
    @field:jakarta.validation.constraints.NotBlank
    @field:jakarta.validation.constraints.Email
    @field:jakarta.validation.constraints.Size(max = 255)
    val targetUserEmail: String,
)
