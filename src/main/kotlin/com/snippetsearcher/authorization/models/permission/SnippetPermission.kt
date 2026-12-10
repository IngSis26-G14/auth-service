package com.snippetsearcher.authorization.models.permission

import com.snippetsearcher.authorization.models.users.User
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.util.UUID

@Entity
@Table(
    name = "snippet_permissions",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uq_snippet_user",
            columnNames = ["snippet_id", "user_id"]
        )
    ]
)
class SnippetPermission(
    @Id
    val id: UUID = UUID.randomUUID(),

    val snippetId: UUID,

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    var user: User,

    @Enumerated(EnumType.STRING)
    var permission: PermissionType,
) {
    constructor() : this(
        UUID.randomUUID(),
        UUID.randomUUID(),
        User(),
        PermissionType.READ
    )
}