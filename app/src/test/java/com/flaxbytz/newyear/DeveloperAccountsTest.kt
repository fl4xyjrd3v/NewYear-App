package com.flaxbytz.newyear

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeveloperAccountsTest {

    @Test
    fun listedAccountsAreDevelopers() {
        assertTrue(DeveloperAccounts.isDeveloper("syaamilmaulana2755@gmail.com"))
        assertTrue(DeveloperAccounts.isDeveloper(" RobloxCatCraft35@gmail.com "))
    }

    @Test
    fun otherAccountsAreNot() {
        assertFalse(DeveloperAccounts.isDeveloper("c@example.com"))
        assertFalse(DeveloperAccounts.isDeveloper(""))
        assertFalse(DeveloperAccounts.isDeveloper(null))
    }
}
