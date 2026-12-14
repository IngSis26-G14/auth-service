package com.snippetsearcher.authorization.services

import com.snippetsearcher.authorization.models.permission.PermissionType
import com.snippetsearcher.authorization.models.permission.SnippetPermission
import com.snippetsearcher.authorization.models.permission.dto.PermissionResponse
import com.snippetsearcher.authorization.models.permission.dto.SnippetPermissionInfo
import com.snippetsearcher.authorization.repositories.OwnershipLifecycleRepository
import com.snippetsearcher.authorization.repositories.SnippetPermissionRepository
import com.snippetsearcher.authorization.repositories.UserRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class PermissionService(
    private val userRepository: UserRepository,
    private val snippetPermissionRepository: SnippetPermissionRepository,
    private val lifecycle: OwnershipLifecycleRepository,
) {
    // Called by snippet service when a snippet is created
    @Transactional
    fun registerSnippet(
        snippetId: UUID,
        ownerId: String,
    ) {
        // DO NOT auto-create user - user MUST exist
        val owner =
            userRepository
                .findById(ownerId)
                .orElseThrow { IllegalArgumentException("User not found: $ownerId. User must be registered first.") }

        val created = lifecycle.initialize(snippetId, ownerId, "REGISTERED")
        val record = lifecycle.lock(snippetId)
        val permissions = snippetPermissionRepository.findBySnippetId(snippetId)
        val actualOwner = permissions.singleOrNull { it.permission == PermissionType.OWNER }
        if (record.state == "DELETED") {
            check(permissions.isEmpty()) { "Deleted snippet retains permissions: $snippetId" }
            throw org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Snippet was deleted")
        }
        check(!created || permissions.isEmpty()) { "Owner permission exists without lifecycle record: $snippetId" }
        check(actualOwner == null || actualOwner.user.id == record.ownerId) { "Contradictory snippet ownership: $snippetId" }
        if (actualOwner != null) {
            if (record.ownerId != ownerId) throw org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Snippet belongs to another owner")
            return
        }
        check(created && permissions.isEmpty()) { "Registered snippet has no consistent owner: $snippetId" }
        if (record.ownerId != ownerId) throw org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Snippet belongs to another owner")

        // Create owner permission entry
        val ownerPermission =
            SnippetPermission(
                snippetId = snippetId,
                user = owner,
                permission = PermissionType.OWNER,
            )
        snippetPermissionRepository.save(ownerPermission)
    }

    // Called by snippet service when a snippet is deleted
    @Transactional
    fun unregisterSnippet(
        snippetId: UUID,
        requesterId: String,
    ) {
        // Internal callers must authorize the human user before requesting deletion.
        userRepository.findById(requesterId).orElseThrow { IllegalArgumentException("User not found: $requesterId") }
        lifecycle.initialize(snippetId, requesterId, "DELETED")
        val record = lifecycle.lock(snippetId)
        if (record.ownerId != requesterId) throw IllegalAccessException("Only the owner can unregister this snippet")
        val permissions = snippetPermissionRepository.findBySnippetId(snippetId)
        if (record.state == "DELETED") {
            check(permissions.isEmpty()) { "Deleted snippet retains permissions: $snippetId" }
            return
        }
        val ownerPermission = snippetPermissionRepository.lockOwner(snippetId)
        check(ownerPermission?.user?.id == record.ownerId) { "Contradictory snippet ownership: $snippetId" }
        snippetPermissionRepository.deleteAll(permissions)
        snippetPermissionRepository.flush()
        lifecycle.markDeleted(snippetId)
    }

    @Transactional
    fun getInternalOwner(snippetId: UUID): String {
        val record = lifecycle.lockOrNull(snippetId) ?: throw NoSuchElementException("Snippet not found: $snippetId")
        val permissions = snippetPermissionRepository.findBySnippetId(snippetId)
        if (record.state == "DELETED") {
            check(permissions.isEmpty()) { "Deleted snippet retains permissions: $snippetId" }
            throw NoSuchElementException("Snippet not found: $snippetId")
        }
        check(permissions.singleOrNull { it.permission == PermissionType.OWNER }?.user?.id == record.ownerId) { "Contradictory snippet ownership: $snippetId" }
        return record.ownerId
    }

    // Check if user has specific permission on snippet
    fun hasPermission(
        userId: String,
        snippetId: UUID,
        requiredPermission: PermissionType,
    ): Boolean {
        val userPermission =
            snippetPermissionRepository
                .findBySnippetIdAndUserId(snippetId, userId)
                ?: return false


        return when (requiredPermission) {
            PermissionType.READ ->
                userPermission.permission in
                    listOf(
                        PermissionType.READ,
                        PermissionType.WRITE,
                        PermissionType.OWNER,
                    )
            PermissionType.WRITE ->
                userPermission.permission in
                    listOf(
                        PermissionType.WRITE,
                        PermissionType.OWNER,
                    )
            PermissionType.OWNER -> userPermission.permission == PermissionType.OWNER
        }
    }

    // Get user's permission level for a snippet
    fun getUserPermission(
        userId: String,
        snippetId: UUID,
    ): PermissionResponse {
        val permission =
            snippetPermissionRepository
                .findBySnippetIdAndUserId(snippetId, userId)

        if (permission == null) {
            return PermissionResponse(
                snippetId = snippetId,
                userId = userId,
                permission = null,
                canRead = false,
                canWrite = false,
                isOwner = false,
            )
        }

        return PermissionResponse(
            snippetId = snippetId,
            userId = userId,
            permission = permission.permission,
            canRead =
                permission.permission in
                    listOf(
                        PermissionType.READ,
                        PermissionType.WRITE,
                        PermissionType.OWNER,
                    ),
            canWrite =
                permission.permission in
                    listOf(
                        PermissionType.WRITE,
                        PermissionType.OWNER,
                    ),
            isOwner = permission.permission == PermissionType.OWNER,
        )
    }

    // Get all snippets a user can access
    fun getUserAccessibleSnippets(userId: String): List<SnippetPermissionInfo> =
        snippetPermissionRepository.findByUserId(userId).map { permission ->
            // Get the owner for this snippet
            val owner =
                snippetPermissionRepository
                    .findBySnippetId(permission.snippetId)
                    .find { it.permission == PermissionType.OWNER }
                    ?.user

            SnippetPermissionInfo(
                snippetId = permission.snippetId,
                ownerId = owner?.id ?: "unknown",
                ownerEmail = owner?.email,
                ownerName = owner?.name,
                permission = permission.permission,
            )
        }

    // Grant or update permission
    @Transactional
    fun grantPermission(
        requesterId: String,
        snippetId: UUID,
        targetUserEmail: String,
    ) {
        val record = lifecycle.lockOrNull(snippetId) ?: throw IllegalArgumentException("Snippet not found: $snippetId")
        if (record.state != "REGISTERED") throw IllegalArgumentException("Snippet not found: $snippetId")
        val ownerPermission =
            snippetPermissionRepository
                .lockOwner(snippetId)
                ?: throw IllegalArgumentException(
                    "Snippet not found: $snippetId"
                )
        check(ownerPermission.user.id == record.ownerId) { "Contradictory snippet ownership: $snippetId" }

        // Verify that the requester owns the snippet
        if (ownerPermission.user.id != requesterId) {
            throw IllegalAccessException(
                "Only the owner can grant permissions"
            )
        }

        val targetUser =
            userRepository.findByEmail(targetUserEmail)
                ?: throw IllegalArgumentException(
                    "Target user not found: $targetUserEmail"
                )

        if (targetUser.id == ownerPermission.user.id) {
            throw IllegalArgumentException(
                "Cannot grant permission to the owner"
            )
        }

        val existingPermission =
            snippetPermissionRepository
                .findBySnippetIdAndUserId(snippetId, targetUser.id)

        if (existingPermission == null) {
            val newPermission =
                SnippetPermission(
                    snippetId = snippetId,
                    user = targetUser,
                    permission = PermissionType.READ,
                )

            snippetPermissionRepository.save(newPermission)
        }
    }

    // Revoke permission
    @Transactional
    fun revokePermission(
        requesterId: String,
        snippetId: UUID,
        targetUserId: String,
    ) {
        val record = lifecycle.lockOrNull(snippetId) ?: throw IllegalArgumentException("Snippet not found: $snippetId")
        if (record.state != "REGISTERED") throw IllegalArgumentException("Snippet not found: $snippetId")
        val ownerPermission =
            snippetPermissionRepository
                .lockOwner(snippetId)
                ?: throw IllegalArgumentException(
                    "Snippet not found: $snippetId"
                )
        check(ownerPermission.user.id == record.ownerId) { "Contradictory snippet ownership: $snippetId" }

        if (ownerPermission.user.id != requesterId) {
            throw IllegalAccessException(
                "Only the owner can revoke permissions"
            )
        }

        val permission =
            snippetPermissionRepository
                .findBySnippetIdAndUserId(snippetId, targetUserId)
                ?: throw IllegalArgumentException(
                    "Permission not found"
                )

        // Prevent removal of snippet ownership
        if (permission.permission == PermissionType.OWNER) {
            throw IllegalArgumentException(
                "Cannot revoke snippet ownership"
            )
        }

        snippetPermissionRepository.delete(permission)
    }

    // Get all users who have access to a snippet
    fun getSnippetPermissions(
        requesterId: String,
        snippetId: UUID,
    ): List<SnippetPermissionInfo> {
        val ownerPermission =
            snippetPermissionRepository
                .findBySnippetId(snippetId)
                .find { it.permission == PermissionType.OWNER }
                ?: throw IllegalArgumentException("Snippet not found: $snippetId")

        if (ownerPermission.user.id != requesterId) {
            throw IllegalAccessException("Only the owner can view all permissions")
        }

        return snippetPermissionRepository
            .findBySnippetId(snippetId)
            .filter { it.permission != PermissionType.OWNER } // Don't include owner in shared list
            .map {
                SnippetPermissionInfo(
                    snippetId = it.snippetId,
                    ownerId = it.user.id,
                    ownerEmail = it.user.email,
                    ownerName = it.user.name,
                    permission = it.permission,
                )
            }
    }

    fun getUserOwnedSnippets(userId: String): List<SnippetPermissionInfo> =
        snippetPermissionRepository
            .findByUserId(userId)
            .filter { it.permission == PermissionType.OWNER }
            .map { permission ->
                SnippetPermissionInfo(
                    snippetId = permission.snippetId,
                    ownerId = permission.user.id,
                    ownerEmail = permission.user.email,
                    ownerName = permission.user.name,
                    permission = permission.permission,
                )
            }

    fun getUserReadSnippets(userId: String): List<SnippetPermissionInfo> =
        snippetPermissionRepository
            .findByUserId(userId)
            .filter { it.permission == PermissionType.READ }
            .map { permission ->
                val ownerPermission =
                    snippetPermissionRepository
                        .findBySnippetId(permission.snippetId)
                        .find { it.permission == PermissionType.OWNER }
                SnippetPermissionInfo(
                    snippetId = permission.snippetId,
                    ownerId = ownerPermission?.user?.id,
                    ownerEmail = ownerPermission?.user?.email,
                    ownerName = ownerPermission?.user?.name,
                    permission = permission.permission,
                )
            }

    fun getSnippetOwner(snippetId: UUID): SnippetPermissionInfo? {
        val ownerPermission =
            snippetPermissionRepository
                .findBySnippetId(snippetId)
                .find { it.permission == PermissionType.OWNER }
                ?: return null

        return SnippetPermissionInfo(
            snippetId = snippetId,
            ownerId = ownerPermission.user.id,
            ownerEmail = ownerPermission.user.email,
            ownerName = ownerPermission.user.name,
            permission = ownerPermission.permission,
        )
    }

}
