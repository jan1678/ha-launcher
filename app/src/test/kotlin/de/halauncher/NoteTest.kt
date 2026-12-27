package de.halauncher

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteTest {
    private fun note(
        key: String,
        app: String = "a",
        summary: Boolean = false,
        ongoing: Boolean = false,
        badge: Boolean = true,
        user: Long = 0,
    ) = Note(key, app, user, "$app-$user-group", summary, "t", "x", 0, !ongoing, ongoing, badge)

    @Test
    fun summaryIsHiddenOnlyWhenChildrenExist() {
        val notes = listOf(note("s", summary = true), note("c"), note("lonely", app = "b", summary = true))
        assertEquals(listOf("c", "lonely"), withoutRedundantSummaries(notes).map { it.key })
    }

    @Test
    fun badgesSeparateProfilesAndIgnoreOngoingAndSilenced() {
        val notes = listOf(note("1"), note("2"), note("3", user = 10), note("4", ongoing = true), note("5", badge = false))
        assertEquals(mapOf("a#0" to 2, "a#10" to 1), badgeCounts(notes))
    }
}
