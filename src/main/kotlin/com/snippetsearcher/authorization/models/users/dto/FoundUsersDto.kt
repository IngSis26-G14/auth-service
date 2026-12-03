package com.snippetsearcher.authorization.models.users.dto

data class FoundUsersDto(
    val totalCount: Int,
    val users: List<UIUserResponse>,
)
