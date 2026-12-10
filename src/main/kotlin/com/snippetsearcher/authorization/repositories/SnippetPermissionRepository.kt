package com.snippetsearcher.authorization.repositories

import com.snippetsearcher.authorization.models.permission.SnippetPermission
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository
import java.util.UUID

@Repository
interface SnippetPermissionRepository : JpaRepository<SnippetPermission, UUID> {
    fun findBySnippetIdAndUserId(snippetId: UUID, userId: String): SnippetPermission?

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select p from SnippetPermission p where p.snippetId = :snippetId and p.permission = com.snippetsearcher.authorization.models.permission.PermissionType.OWNER")
    fun lockOwner(snippetId: UUID): SnippetPermission?

    fun findBySnippetId(snippetId: UUID): List<SnippetPermission>

    fun findByUserId(userId: String): List<SnippetPermission>
}
