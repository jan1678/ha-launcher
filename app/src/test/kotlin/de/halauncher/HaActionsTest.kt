package de.halauncher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HaActionsTest {
    @Test
    fun everyOfferedDomainHasActionsOfItsOwn() {
        ACTION_DOMAINS.forEach { domain ->
            val choices = actionChoices(domain)
            assertTrue(domain, choices.isNotEmpty())
            assertTrue(domain, choices.all { it.service.startsWith("$domain.") })
            assertEquals(domain, choices.size, choices.distinctBy { it.service }.size)
        }
    }
}
