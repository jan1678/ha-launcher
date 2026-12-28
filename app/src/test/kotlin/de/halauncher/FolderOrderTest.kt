package de.halauncher

import org.junit.Assert.assertEquals
import org.junit.Test

class FolderOrderTest {
    private val layout = LayoutData.default().let {
        it.addCard(it.sections.first().id, Card.Folder("f", "Ordner", apps = listOf("a", "b", "c", "d")))
    }

    private fun LayoutData.folder() = (card("f") as Card.Folder).apps

    @Test
    fun `die gezogene App nimmt den Platz des Ziels ein`() {
        assertEquals(listOf("b", "c", "a", "d"), layout.moveInFolder("f", "a", "c").folder())
        assertEquals(listOf("d", "a", "b", "c"), layout.moveInFolder("f", "d", "a").folder())
    }

    @Test
    fun `unbekannte Apps aendern nichts`() {
        assertEquals(layout, layout.moveInFolder("f", "a", "x"))
        assertEquals(layout, layout.moveInFolder("g", "a", "b"))
    }
}
