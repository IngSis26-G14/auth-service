package com.snippetsearcher.authorization.services

import com.snippetsearcher.authorization.PostgreSqlIntegrationTest
import com.snippetsearcher.authorization.models.users.User
import com.snippetsearcher.authorization.repositories.UserRepository
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.server.ResponseStatusException
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.*

class OwnershipConcurrencyIntegrationTest : PostgreSqlIntegrationTest() {
    @Autowired lateinit var service: PermissionService
    @Autowired lateinit var users: UserRepository
    @Autowired lateinit var transactions: TransactionTemplate

    private val owner = "auth0|owner"
    private val other = "auth0|other"
    private val snippet = UUID.fromString("00000000-0000-0000-0000-000000000010")

    @BeforeEach fun seed() {
        users.saveAll(listOf(User(owner, "owner@example.com", "Owner"), User(other, "other@example.com", "Other")))
    }

    private fun assertState(id: UUID, expectedOwner: String, state: String, ownerRows: Int) {
        assertEquals(1, jdbc.queryForObject("select count(*) from snippet_ownership_lifecycle where snippet_id = ?", Int::class.java, id))
        assertEquals(expectedOwner, jdbc.queryForObject("select owner_id from snippet_ownership_lifecycle where snippet_id = ?", String::class.java, id))
        assertEquals(state, jdbc.queryForObject("select state from snippet_ownership_lifecycle where snippet_id = ?", String::class.java, id))
        assertEquals(ownerRows, jdbc.queryForObject("select count(*) from snippet_permissions where snippet_id = ? and permission = 'OWNER'", Int::class.java, id))
        assertEquals(ownerRows, jdbc.queryForObject("select count(*) from snippet_permissions where snippet_id = ?", Int::class.java, id))
    }

    @Test fun `concurrent same owner registrations converge`() {
        val pool = Executors.newFixedThreadPool(2)
        try {
            val start = CyclicBarrier(2)
            val tasks = (1..2).map { pool.submit(Callable {
                start.await(10, TimeUnit.SECONDS)
                service.registerSnippet(snippet, owner)
            }) }
            tasks.forEach { it.get(15, TimeUnit.SECONDS) }
            assertState(snippet, owner, "REGISTERED", 1)
        } finally { pool.shutdownNow() }
    }

    @Test fun `concurrent different owners have one winner`() {
        val pool = Executors.newFixedThreadPool(2)
        try {
            val start = CyclicBarrier(2)
            val results = listOf(owner, other).map { id -> pool.submit(Callable {
                start.await(10, TimeUnit.SECONDS)
                runCatching { service.registerSnippet(snippet, id) }.exceptionOrNull()
            }) }.map { it.get(15, TimeUnit.SECONDS) }
            assertEquals(1, results.count { it == null })
            assertEquals(1, results.count { it is ResponseStatusException && it.statusCode.value() == 409 })
            val winner = jdbc.queryForObject("select owner_id from snippet_ownership_lifecycle where snippet_id = ?", String::class.java, snippet)!!
            assertState(snippet, winner, "REGISTERED", 1)
            assertEquals(winner, jdbc.queryForObject("select user_id from snippet_permissions where snippet_id = ? and permission = 'OWNER'", String::class.java, snippet))
        } finally { pool.shutdownNow() }
    }

    private fun orderedRace(first: () -> Unit, second: () -> Unit): Throwable? {
        val pool = Executors.newFixedThreadPool(2)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        try {
            val firstTask = pool.submit(Callable {
                transactions.executeWithoutResult {
                    first()
                    entered.countDown()
                    check(release.await(10, TimeUnit.SECONDS))
                }
            })
            assertTrue(entered.await(10, TimeUnit.SECONDS))
            val secondTask = pool.submit(Callable { runCatching { second() }.exceptionOrNull() })
            release.countDown()
            firstTask.get(15, TimeUnit.SECONDS)
            return secondTask.get(15, TimeUnit.SECONDS)
        } finally {
            release.countDown()
            pool.shutdownNow()
        }
    }

    @Test fun `registration commits before deletion`() {
        assertNull(orderedRace({ service.registerSnippet(snippet, owner) }, { service.unregisterSnippet(snippet, owner) }))
        assertState(snippet, owner, "DELETED", 0)
        assertFailsWith<ResponseStatusException> { service.registerSnippet(snippet, owner) }
        assertFailsWith<NoSuchElementException> { service.getInternalOwner(snippet) }
    }

    @Test fun `deletion commits before registration`() {
        val failure = orderedRace({ service.unregisterSnippet(snippet, owner) }, { service.registerSnippet(snippet, owner) })
        assertTrue(failure is ResponseStatusException && failure.statusCode.value() == 409)
        assertState(snippet, owner, "DELETED", 0)
        assertFailsWith<NoSuchElementException> { service.getInternalOwner(snippet) }
    }

    @Test fun `grant racing deletion cannot leave shared permission`() {
        service.registerSnippet(snippet, owner)
        val failure = orderedRace({ service.unregisterSnippet(snippet, owner) }, { service.grantPermission(owner, snippet, "other@example.com") })
        assertTrue(failure is IllegalArgumentException)
        assertState(snippet, owner, "DELETED", 0)
    }
    @Test fun `deletion after committed grant removes sharing`() {
        service.registerSnippet(snippet, owner)
        assertNull(orderedRace(
            { service.grantPermission(owner, snippet, "other@example.com") },
            { service.unregisterSnippet(snippet, owner) },
        ))
        assertState(snippet, owner, "DELETED", 0)
    }

}
