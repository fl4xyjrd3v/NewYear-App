package com.flaxbytz.newyear

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeveloperAccountsTest {

    private val owner = "owner@example.com"
    private val hashes = listOf("a@example.com", "b@example.com").joinToString(",", transform = DeveloperAccounts::hash)

    @Test
    fun ownerAndListedAccountsAreDevelopers() {
        assertTrue(DeveloperAccounts.isDeveloper("OWNER@example.com", owner, ""))
        assertTrue(DeveloperAccounts.isDeveloper(" B@Example.com ", owner, hashes))
    }

    @Test
    fun builtInAccountIsDeveloperWithoutSecret() {
        assertTrue(DeveloperAccounts.isDeveloper("RobloxCatCraft@gmail.com", owner, ""))
    }

    @Test
    fun otherAccountsAreNot() {
        assertFalse(DeveloperAccounts.isDeveloper("c@example.com", owner, hashes))
        assertFalse(DeveloperAccounts.isDeveloper("", owner, ""))
        assertFalse(DeveloperAccounts.isDeveloper(null, owner, hashes))
    }
}
