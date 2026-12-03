package com.snippetsearcher.authorization.models

data class ValidateTokenResponse(
    val userId: String,
    val email: String?,
    val name: String?,
)
