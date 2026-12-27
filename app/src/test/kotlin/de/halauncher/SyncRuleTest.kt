package de.halauncher

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncRuleTest {
    private val base = hashOf("alt")

    @Test
    fun directionDependsOnWhichSideChanged() {
        assertEquals(SyncAction.NONE, decideSync(base, null, "alt", "alt"))
        assertEquals(SyncAction.PUSH, decideSync(base, null, "neu", "alt"))
        assertEquals(SyncAction.PULL, decideSync(base, null, "alt", "neu"))
        assertEquals(SyncAction.CONFLICT, decideSync(base, null, "handy", "drive"))
    }

    @Test
    fun firstLinkAsksUnlessTheFileIsEmpty() {
        assertEquals(SyncAction.PUSH, decideSync(null, null, "handy", ""))
        assertEquals(SyncAction.CONFLICT, decideSync(null, null, "handy", "drive"))
    }

    @Test
    fun staleCopyFromTheProviderIsIgnored() {
        assertEquals(SyncAction.NONE, decideSync(base, hashOf("älter"), "alt", "älter"))
    }
}
