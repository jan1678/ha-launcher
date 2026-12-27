package de.halauncher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LayoutFileTest {
    private val cards = listOf(
        Card.App("a", "a.pkg/.Main#0", CardStyle.TILE),
        Card.Folder("f", "Medien: \"laut\" #1", "folder-play", listOf("b.pkg/b.Other\$Inner#10")),
        Card.Shortcut("s", "c.pkg", "neu", 0, "Neue Nachricht"),
        Card.Widget("w", 7, 12, 3),
        Card.Latest("n"),
    )
    private val layout = LayoutData(
        pages = listOf(
            Page("p", "Zuhause", "home", listOf(ViewDef("v", "Start", listOf(Section("x", "Eins", "star", cards), Section("y", "Zwei"))))),
        ),
        hidden = setOf("d.pkg/.Main#0"),
        names = mapOf("a.pkg/.Main#0" to "Ä: {Test}"),
        icons = mapOf("a.pkg/.Main#0" to "star"),
    )

    @Test
    fun roundTripKeepsEverything() {
        assertEquals(layout, LayoutFile.decode(LayoutFile.encode(layout)))
    }

    @Test
    fun emptyMapsAreWrittenWithoutAliases() {
        val text = LayoutFile.encode(LayoutData.default())
        assertEquals(false, "&id" in text)
    }

    @Test
    fun migratesVersionOneWithAppsAndWidgets() {
        val old = """
            version: 1
            views:
              zuhause/start:
                - "a.pkg/.Main#0"
              arbeit/buero:
            widgets:
              zuhause/start:
                - {id: 7, columns: 12, rows: 3}
        """.trimIndent()
        val migrated = LayoutFile.decode(old)
        assertEquals(listOf("Start", "Medien", "Unterwegs", "Büro"), migrated.views.map { it.title })
        assertEquals(setOf(7), migrated.widgetIds)
        assertEquals("a.pkg/.Main#0", migrated.cards.filterIsInstance<Card.App>().single().app)
    }

    @Test
    fun damagedFileIsRejected() {
        assertThrows(Exception::class.java) { LayoutFile.decode("version: 2\npages: [") }
        assertThrows(Exception::class.java) { LayoutFile.decode("") }
    }

    @Test
    fun dragReordersInBothDirectionsAndAcrossSections() {
        fun ids(data: LayoutData, section: String) = data.sections.first { it.id == section }.cards.map { it.id }
        assertEquals(listOf("f", "s", "a", "w", "n"), ids(layout.dropOnCard("a", "s"), "x"))
        assertEquals(listOf("w", "a", "f", "s", "n"), ids(layout.dropOnCard("w", "a"), "x"))
        val split = layout.moveCardToSection("w", "y").dropOnCard("a", "w")
        assertEquals(listOf("a", "w"), ids(split, "y"))
        assertEquals(listOf("f", "s", "n"), ids(split, "x"))
    }

    @Test
    fun lastPageAndViewCannotBeRemoved() {
        assertEquals(layout, layout.removePage("p").removeView("v"))
    }
}
