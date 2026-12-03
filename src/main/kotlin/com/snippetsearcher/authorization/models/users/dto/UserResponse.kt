package com.snippetsearcher.authorization.models.users.dto

data class UserResponse(
    val userId: String,
    val email: String?,
    val name: String?,
)
