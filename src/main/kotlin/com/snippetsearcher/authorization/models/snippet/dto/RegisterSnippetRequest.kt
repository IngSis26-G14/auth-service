package com.snippetsearcher.authorization.models.snippet.dto

import java.util.UUID

data class RegisterSnippetRequest(
    val snippetId: UUID,
    val ownerId: String,
)
