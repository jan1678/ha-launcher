package de.halauncher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutFileTest {
    private val cards = listOf(
        Card.App("a", "a.pkg"),
        Card.Folder("f", "Medien: \"laut\" #1", "folder-play", listOf("b.pkg/b.Other\$Inner#10")),
        Card.Shortcut("s", "c.pkg", "neu", 0, "Neue Nachricht"),
        Card.Widget("w", "d.pkg/.Widget", 12, 3),
        Card.Latest("n"),
    )
    private val layout = LayoutData(
        pages = listOf(
            Page("p", "Zuhause", "home", listOf(ViewDef("v", "Start", listOf(Section("x", "Eins", "star", cards), Section("y", "Zwei"))))),
        ),
        apps = mapOf("a.pkg" to AppConfig("Ä: {Test}", "star", true)),
        settings = Settings(theme = ThemeMode.DARK, primaryColor = "#ff0000", startPage = "p", iconsPerRow = 3, showUser = false),
    )

    private fun read(text: String) = LayoutFile.decode(text.trimIndent()).layout

    private fun errorOf(text: String) = assertThrows(ConfigError::class.java) { read(text) }.message!!

    @Test
    fun encodedTextDecodesToTheSameText() {
        val text = LayoutFile.encode(layout)
        val again = LayoutFile.decode(text).layout
        assertEquals(text, LayoutFile.encode(again))
        assertEquals(layout.apps, again.apps)
        assertEquals(layout.settings, again.settings)
        assertEquals("w", again.cards.filterIsInstance<Card.Widget>().single().id)
        assertEquals(again, LayoutFile.decode(text).layout)
    }

    @Test
    fun handWrittenMinimalFileWithShortForm() {
        val data = read(
            """
            version: 3
            pages:
              - title: Start
                views:
                  - title: Eins
                    sections:
                      - title: Apps
                        cards:
                          - com.whatsapp   # Kommentar
                          - type: widget
                            provider: a/.B
            """,
        )
        assertEquals("com.whatsapp", data.cards.filterIsInstance<Card.App>().single().app)
        assertEquals(12, data.cards.filterIsInstance<Card.Widget>().single().columns)
    }

    @Test
    fun errorsNameTheLine() {
        val unknown = errorOf("version: 3\npages:\n  - title: A\n    veiws: []")
        assertTrue(unknown, unknown.startsWith("Zeile 4") && "veiws" in unknown)
        val syntax = errorOf("version: 3\npages: [")
        assertTrue(syntax, syntax.startsWith("Zeile"))
        val colour = errorOf("version: 3\nsettings:\n  primary_color: blau\npages:\n  - title: A\n    views:\n      - title: B")
        assertTrue(colour, colour.startsWith("Zeile 3"))
    }

    @Test
    fun emptyAndIncompleteFilesAreRejected() {
        errorOf("")
        errorOf("version: 3")
        errorOf("version: 3\npages: []")
        errorOf("version: 3\npages:\n  - title: A\n    views: []")
    }

    @Test
    fun migratesVersionTwoWithWidgetsAndAppSettings() {
        val old = """
            version: 2
            pages:
            - id: p
              title: Zuhause
              icon: home
              views:
              - id: start
                title: Start
                sections:
                - id: s
                  title: Widgets
                  icon: star
                  cards:
                  - {type: widget, id: k1, widget_id: 44, columns: 12, rows: 4}
                  - {type: app, id: k2, app: 'com.whatsapp/.Main#0', style: icon}
            hidden: ['x/.Y#0']
            names: {}
            icons: {}
        """.trimIndent()
        val result = LayoutFile.decode(
            old,
            widgetProvider = { if (it == 44) "a/.Widget" else null },
            appRef = { it.substringBefore("/.Y") },
        )
        assertEquals(mapOf("k1" to 44), result.widgetIds)
        assertEquals("a/.Widget", result.layout.cards.filterIsInstance<Card.Widget>().single().provider)
        assertEquals("com.whatsapp/.Main", result.layout.cards.filterIsInstance<Card.App>().single().app)
        assertTrue(result.layout.apps.getValue("x").hidden)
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

    @Test
    fun homeAssistantCardsAndPagesRoundTrip() {
        val text = """
            version: 3
            homeassistant:
              internal_url: http://ha.local:8123/
              external_url: https://example.org
            pages:
              - id: a
                title: A
                views:
                  - title: Eins
                    sections:
                      - title: Licht
                        cards:
                          - type: tile
                            entity: light.kueche
                            name: Küche
                          - type: gauge
                            entity: sensor.akku
                            max: 50.5
                          - type: entities
                            title: Mehr
                            entities:
                              - switch.pumpe
                              - entity: cover.tor
                                icon: mdi:gate
              - id: b
                title: Mobil
                path: /dashboard-mobil/start
        """.trimIndent()
        val data = LayoutFile.decode(text).layout
        assertEquals("http://ha.local:8123", data.homeAssistant.internalUrl)
        assertEquals(setOf("light.kueche", "sensor.akku", "switch.pumpe", "cover.tor"), data.entityIds)
        assertEquals("/dashboard-mobil/start", data.pages[1].path)
        assertEquals(data, LayoutFile.decode(LayoutFile.encode(data)).layout)
    }

    @Test
    fun unsafeHomeAssistantValuesAreRejected() {
        val page = "\npages:\n  - title: A\n    path: /a"
        errorOf("version: 3\nhomeassistant:\n  external_url: http://example.org$page")
        errorOf("version: 3\nhomeassistant:\n  internal_url: http://user@host$page")
        errorOf("version: 3\npages:\n  - title: A\n    path: //fremd.example")
    }

    @Test
    fun appSettingsAreFoundUnderAnySpelling() {
        val refs = appRefs("a.pkg", "a.pkg/.Main", 0, onlyActivity = false)
        assertEquals("a.pkg/.Main", refs.first())
        assertTrue(layout.appConfig(refs).hidden)
        val changed = layout.updateApp(refs) { it.copy(hidden = false) }
        assertEquals(setOf("a.pkg/.Main"), changed.apps.keys)
    }
}
