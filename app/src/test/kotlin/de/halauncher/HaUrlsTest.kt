package de.halauncher

import org.junit.Assert.assertEquals
import org.junit.Test

class HaUrlsTest {
    private val home = "http://homeassistant.local:8123"
    private val remote = "https://beispiel.ui.nabu.casa"

    @Test
    fun `https wird zuerst versucht`() {
        assertEquals(listOf(remote, home), connectOrder(listOf(home, remote)))
        assertEquals(listOf(home), connectOrder(listOf(home)))
    }

    @Test
    fun `das Refresh-Token geht nicht ueber http, wenn es https gibt`() {
        assertEquals(remote, refreshBase(home, setOf(home, remote)))
        assertEquals(remote, refreshBase(remote, setOf(home, remote)))
        assertEquals(home, refreshBase(home, setOf(home)))
    }
}
