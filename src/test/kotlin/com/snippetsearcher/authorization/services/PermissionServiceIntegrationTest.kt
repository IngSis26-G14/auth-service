package com.snippetsearcher.authorization.services

import com.snippetsearcher.authorization.PostgreSqlIntegrationTest
import com.snippetsearcher.authorization.models.permission.PermissionType
import com.snippetsearcher.authorization.models.permission.SnippetPermission
import com.snippetsearcher.authorization.models.users.User
import com.snippetsearcher.authorization.repositories.SnippetPermissionRepository
import com.snippetsearcher.authorization.repositories.UserRepository
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID
import kotlin.test.*

class PermissionServiceIntegrationTest : PostgreSqlIntegrationTest() {
    @Autowired lateinit var service: PermissionService
    @Autowired lateinit var users: UserRepository
    @Autowired lateinit var permissions: SnippetPermissionRepository

    private val snippet = UUID.fromString("00000000-0000-0000-0000-000000000001")
    private val owner = "auth0|owner"
    private val reader = "auth0|reader"
    private val email = "reader@example.com"

    @BeforeEach
    fun createUsers() {
        users.saveAll(listOf(User(owner, "owner@example.com", "Owner"), User(reader, email, "Reader")))
    }

    private fun register() = service.registerSnippet(snippet, owner)
    private fun grant() = service.grantPermission(owner, snippet, email)

    @Test fun `registration persists exactly one owner`() {
        register()
        val stored = permissions.findBySnippetId(snippet).single()
        assertEquals(owner, stored.user.id)
        assertEquals(PermissionType.OWNER, stored.permission)
    }

    @Test fun `nonexistent owner cannot register`() {
        assertThrows<IllegalArgumentException> { service.registerSnippet(snippet, "missing") }
        assertEquals(0L, permissions.count())
    }

    @Test fun `duplicate registration preserves original owner`() {
        register()
        service.registerSnippet(snippet, owner)
        assertThrows<org.springframework.web.server.ResponseStatusException> { service.registerSnippet(snippet, reader) }
        assertEquals(owner, permissions.findBySnippetId(snippet).single().user.id)
    }

    @ParameterizedTest
    @EnumSource(PermissionType::class)
    fun `permission hierarchy and response flags agree`(level: PermissionType) {
        register()
        val user = if (level == PermissionType.OWNER) owner else reader
        if (level != PermissionType.OWNER) {
            permissions.saveAndFlush(SnippetPermission(snippetId = snippet, user = users.findById(reader).orElseThrow(), permission = level))
        }
        val response = service.getUserPermission(user, snippet)
        assertEquals(snippet, response.snippetId)
        assertEquals(user, response.userId)
        assertEquals(level, response.permission)
        assertTrue(response.canRead)
        assertEquals(level != PermissionType.READ, response.canWrite)
        assertEquals(level == PermissionType.OWNER, response.isOwner)
        assertTrue(service.hasPermission(user, snippet, PermissionType.READ))
        assertEquals(response.canWrite, service.hasPermission(user, snippet, PermissionType.WRITE))
        assertEquals(response.isOwner, service.hasPermission(user, snippet, PermissionType.OWNER))
    }

    @Test fun `missing permission denies every capability`() {
        register()
        val response = service.getUserPermission(reader, snippet)
        assertNull(response.permission)
        assertFalse(response.canRead)
        assertFalse(response.canWrite)
        assertFalse(response.isOwner)
        PermissionType.entries.forEach { assertFalse(service.hasPermission(reader, snippet, it)) }
    }

    @Test fun `owner grants READ and repeated grants do not duplicate records`() {
        register()
        grant()
        grant()
        assertEquals(2L, permissions.count())
        assertEquals(PermissionType.READ, service.getUserPermission(reader, snippet).permission)
    }

    @Test fun `repeated grant preserves WRITE access`() {
        register()
        permissions.saveAndFlush(SnippetPermission(snippetId = snippet, user = users.findById(reader).orElseThrow(), permission = PermissionType.WRITE))
        grant()
        assertEquals(PermissionType.WRITE, service.getUserPermission(reader, snippet).permission)
        assertEquals(2L, permissions.count())
    }

    @Test fun `non-owner cannot grant themselves access`() {
        register()
        assertThrows<IllegalAccessException> { service.grantPermission(reader, snippet, email) }
        assertEquals(1L, permissions.count())
    }

    @Test fun `unknown recipient and owner recipient are rejected`() {
        register()
        assertThrows<IllegalArgumentException> { service.grantPermission(owner, snippet, "missing@example.com") }
        assertThrows<IllegalArgumentException> { service.grantPermission(owner, snippet, "owner@example.com") }
        assertEquals(1L, permissions.count())
    }

    @Test fun `owner can revoke shared access`() {
        register()
        grant()
        service.revokePermission(owner, snippet, reader)
        assertNull(permissions.findBySnippetIdAndUserId(snippet, reader))
        assertEquals(PermissionType.OWNER, service.getUserPermission(owner, snippet).permission)
    }

    @Test fun `non-owner cannot revoke access`() {
        register()
        grant()
        assertThrows<IllegalAccessException> { service.revokePermission(reader, snippet, reader) }
        assertEquals(2L, permissions.count())
    }

    @Test fun `owner cannot revoke ownership`() {
        register()
        assertThrows<IllegalArgumentException> { service.revokePermission(owner, snippet, owner) }
        assertEquals(PermissionType.OWNER, permissions.findBySnippetId(snippet).single().permission)
    }

    @Test fun `only owner can list shared users and list excludes owner`() {
        register()
        grant()
        val shared = service.getSnippetPermissions(owner, snippet).single()
        // The established DTO uses ownerId and ownerEmail for the recipient here.
        assertEquals(reader, shared.ownerId)
        assertEquals(email, shared.ownerEmail)
        assertEquals(PermissionType.READ, shared.permission)
        assertThrows<IllegalAccessException> { service.getSnippetPermissions(reader, snippet) }
    }

    @Test fun `unregistration removes all permissions for only that snippet`() {
        register()
        grant()
        val otherSnippet = UUID.fromString("00000000-0000-0000-0000-000000000002")
        service.registerSnippet(otherSnippet, owner)
        service.unregisterSnippet(snippet, owner)
        assertTrue(permissions.findBySnippetId(snippet).isEmpty())
        assertEquals(1, permissions.findBySnippetId(otherSnippet).size)
        assertEquals(2L, users.count())
    }

    @Test fun `non-owner cannot unregister snippet`() {
        register()
        grant()
        assertThrows<IllegalAccessException> { service.unregisterSnippet(snippet, reader) }
        assertEquals(2L, permissions.count())
    }
    @Test fun `retry preserves sharing and deletion prevents resurrection`() {
        register()
        grant()
        register()
        assertEquals(2, permissions.findBySnippetId(snippet).size)
        assertEquals(owner, service.getInternalOwner(snippet))
        service.unregisterSnippet(snippet, owner)
        service.unregisterSnippet(snippet, owner)
        assertTrue(permissions.findBySnippetId(snippet).isEmpty())
        assertThrows<org.springframework.web.server.ResponseStatusException> { register() }
        assertThrows<IllegalAccessException> { service.unregisterSnippet(snippet, reader) }
        assertThrows<NoSuchElementException> { service.getInternalOwner(snippet) }
    }

    @Test fun `unknown deletion establishes tombstone`() {
        service.unregisterSnippet(snippet, owner)
        assertThrows<org.springframework.web.server.ResponseStatusException> { register() }
    }

    @Test fun `migrated owner supports retry and deletion`() {
        jdbc.update("insert into snippet_ownership_lifecycle(snippet_id, owner_id, state) values (?, ?, 'REGISTERED')", snippet, owner)
        jdbc.update("insert into snippet_permissions(id, snippet_id, user_id, permission) values (?, ?, ?, 'OWNER')", UUID.randomUUID(), snippet, owner)
        service.registerSnippet(snippet, owner)
        service.unregisterSnippet(snippet, owner)
        assertTrue(permissions.findBySnippetId(snippet).isEmpty())
        assertEquals("DELETED", jdbc.queryForObject("select state from snippet_ownership_lifecycle where snippet_id = ?", String::class.java, snippet))
    }

    @Test fun `contradictory ownership is reported and failed tombstone rolls back`() {
        jdbc.update("insert into snippet_ownership_lifecycle(snippet_id, owner_id, state) values (?, ?, 'REGISTERED')", snippet, reader)
        jdbc.update("insert into snippet_permissions(id, snippet_id, user_id, permission) values (?, ?, ?, 'OWNER')", UUID.randomUUID(), snippet, owner)
        assertThrows<IllegalStateException> { service.getInternalOwner(snippet) }
        assertThrows<IllegalStateException> { service.registerSnippet(snippet, owner) }
        assertEquals("REGISTERED", jdbc.queryForObject("select state from snippet_ownership_lifecycle where snippet_id = ?", String::class.java, snippet))
    }

    @Test fun `unknown deletion with contradictory permissions rolls back tombstone`() {
        jdbc.update("insert into snippet_permissions(id, snippet_id, user_id, permission) values (?, ?, ?, 'READ')", UUID.randomUUID(), snippet, reader)
        assertThrows<IllegalStateException> { service.unregisterSnippet(snippet, owner) }
        assertEquals(0, jdbc.queryForObject("select count(*) from snippet_ownership_lifecycle where snippet_id = ?", Int::class.java, snippet))
        assertEquals(1, permissions.findBySnippetId(snippet).size)
    }

    @Test fun `grant and revoke reject owner permission that disagrees with lifecycle`() {
        register()
        grant()
        jdbc.update("update snippet_ownership_lifecycle set owner_id = ? where snippet_id = ?", reader, snippet)

        assertThrows<IllegalStateException> { service.grantPermission(owner, snippet, email) }
        assertThrows<IllegalStateException> { service.revokePermission(owner, snippet, reader) }
        assertEquals(2, permissions.findBySnippetId(snippet).size)
        assertEquals(PermissionType.READ, permissions.findBySnippetIdAndUserId(snippet, reader)?.permission)
        assertEquals(owner, permissions.findBySnippetId(snippet).single { it.permission == PermissionType.OWNER }.user.id)
    }

    @Test fun `registration rejects orphaned owner permission and rolls back lifecycle initialization`() {
        jdbc.update("insert into snippet_permissions(id, snippet_id, user_id, permission) values (?, ?, ?, 'OWNER')", UUID.randomUUID(), snippet, owner)

        assertThrows<IllegalStateException> { register() }
        assertEquals(0, jdbc.queryForObject("select count(*) from snippet_ownership_lifecycle where snippet_id = ?", Int::class.java, snippet))
        assertEquals(1, permissions.findBySnippetId(snippet).size)
        assertEquals(owner, permissions.findBySnippetId(snippet).single().user.id)
    }

}
