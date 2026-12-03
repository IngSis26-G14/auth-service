package com.snippetsearcher.authorization.models.permission.dto

import java.util.UUID

data class GrantPermissionRequest(
    val snippetId: UUID,
    val targetUserEmail: String,
)
