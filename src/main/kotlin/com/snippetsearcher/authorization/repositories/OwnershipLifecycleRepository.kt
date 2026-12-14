package com.snippetsearcher.authorization.repositories

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository
import java.util.UUID

data class OwnershipLifecycle(val ownerId: String, val state: String)

@Repository
class OwnershipLifecycleRepository(private val jdbc: JdbcTemplate) {
    fun initialize(snippetId: UUID, ownerId: String, state: String): Boolean =
        jdbc.update("INSERT INTO snippet_ownership_lifecycle (snippet_id, owner_id, state) VALUES (?, ?, ?) ON CONFLICT (snippet_id) DO NOTHING", snippetId, ownerId, state) == 1

    fun lock(snippetId: UUID): OwnershipLifecycle =
        jdbc.queryForObject("SELECT owner_id, state FROM snippet_ownership_lifecycle WHERE snippet_id = ? FOR UPDATE", { rs, _ -> OwnershipLifecycle(rs.getString(1), rs.getString(2)) }, snippetId)

    fun lockOrNull(snippetId: UUID): OwnershipLifecycle? =
        jdbc.query("SELECT owner_id, state FROM snippet_ownership_lifecycle WHERE snippet_id = ? FOR UPDATE", { rs, _ -> OwnershipLifecycle(rs.getString(1), rs.getString(2)) }, snippetId).singleOrNull()

    fun find(snippetId: UUID): OwnershipLifecycle? =
        jdbc.query("SELECT owner_id, state FROM snippet_ownership_lifecycle WHERE snippet_id = ?", { rs, _ -> OwnershipLifecycle(rs.getString(1), rs.getString(2)) }, snippetId).singleOrNull()

    fun markDeleted(snippetId: UUID) {
        jdbc.update("UPDATE snippet_ownership_lifecycle SET state = 'DELETED' WHERE snippet_id = ?", snippetId)
    }
}
