package com.snippetsearcher.authorization.services

import com.snippetsearcher.authorization.PostgreSqlIntegrationTest
import com.snippetsearcher.authorization.repositories.UserRepository
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import kotlin.test.*

class UserServiceIntegrationTest : PostgreSqlIntegrationTest() {
    @Autowired lateinit var service: UserService
    @Autowired lateinit var users: UserRepository

    @Test fun `first authentication provisions user by subject`() {
        val response = service.getOrCreateUser("auth0|one", "one@example.com", "One")
        assertEquals("auth0|one", response.userId)
        assertEquals("one@example.com", response.email)
        assertEquals("One", response.name)
        assertEquals(response, service.getUserById("auth0|one"))
        assertEquals(1L, users.count())
    }

    @Test fun `repeated authentication does not duplicate user`() {
        val first = service.getOrCreateUser("auth0|one", "one@example.com", "One")
        assertEquals(first, service.getOrCreateUser("auth0|one", "one@example.com", "One"))
        assertEquals(1L, users.count())
    }

    @Test fun `authentication updates email and name for existing subject`() {
        service.getOrCreateUser("auth0|one", "old@example.com", "Old")
        service.getOrCreateUser("auth0|one", "new@example.com", "New")
        val stored = users.findById("auth0|one").orElseThrow()
        assertEquals("new@example.com", stored.email)
        assertEquals("New", stored.name)
        assertEquals(1L, users.count())
    }

    @Test fun `new user may have no optional claims`() {
        val result = service.getOrCreateUser("auth0|one", null, null)
        assertNull(result.email)
        assertNull(result.name)
        assertEquals(result, service.getUserById("auth0|one"))
    }

    @Test fun `missing optional claims preserve previously stored information`() {
        val original = service.getOrCreateUser("auth0|one", "one@example.com", "One")
        assertEquals(original, service.getOrCreateUser("auth0|one", null, null))
        assertEquals(original, service.getUserById("auth0|one"))
    }

    private fun searchFixtures() {
        service.getOrCreateUser("auth0|requester", "self@example.com", "Self")
        // Deliberately insert out of ID order to exercise the database sort.
        service.getOrCreateUser("auth0|c", "charlie@example.com", "C")
        service.getOrCreateUser("auth0|a", "alice@example.com", "A")
        service.getOrCreateUser("auth0|b", "bob@example.com", "B")
        service.getOrCreateUser("auth0|other", "other@elsewhere.test", "Other")
    }

    @Test fun `email filtering is case insensitive and excludes requester from count and results`() {
        searchFixtures()
        val result = service.searchUsersWithPagination("auth0|requester", "EXAMPLE.COM", 0, 10)
        assertEquals(3, result.totalCount)
        assertEquals(listOf("auth0|a", "auth0|b", "auth0|c"), result.users.map { it.id })
        val filtered = service.searchUsersWithPagination("auth0|requester", "alice@", 0, 10)
        assertEquals(1, filtered.totalCount)
        assertEquals("alice@example.com", filtered.users.single().email)
        val empty = service.searchUsersWithPagination("auth0|requester", "no-match", 0, 10)
        assertEquals(0, empty.totalCount)
        assertTrue(empty.users.isEmpty())
    }

    @Test fun `pagination is stable ordered and has no duplicates or omissions`() {
        searchFixtures()
        val first = service.searchUsersWithPagination("auth0|requester", "example.com", 0, 2)
        val second = service.searchUsersWithPagination("auth0|requester", "example.com", 1, 2)
        assertEquals(3, first.totalCount)
        assertEquals(3, second.totalCount)
        assertEquals(listOf("auth0|a", "auth0|b"), first.users.map { it.id })
        assertEquals(listOf("auth0|c"), second.users.map { it.id })
        assertEquals(first, service.searchUsersWithPagination("auth0|requester", "example.com", 0, 2))
        val beyond = service.searchUsersWithPagination("auth0|requester", "example.com", 2, 2)
        assertTrue(beyond.users.isEmpty())
        assertEquals(3, beyond.totalCount)
    }
}
