package de.halauncher

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HaImportTest {
    private val dashboard = JSONObject(
        """
        {"views": [
          {"title": "Start", "path": "start", "type": "sections",
           "badges": ["sensor.aussen"],
           "sections": [{"type": "grid", "cards": [
             {"type": "heading", "heading": "Wohnen"},
             {"type": "horizontal-stack", "cards": [
               {"type": "custom:mushroom-light-card", "entity": "light.a", "show_brightness_control": true},
               {"type": "tile", "entity": "switch.b", "name": {"type": "entity"}}]},
             {"type": "conditional", "conditions": [{"condition": "state", "entity": "light.a", "state": "on"}],
              "card": {"type": "gauge", "entity": "sensor.c", "min": 0, "max": 50, "severity": {"green": 0, "yellow": 20, "red": 30}}},
             {"type": "button", "name": "ARD", "tap_action": {"action": "call-service", "service": "media_player.play_media",
              "target": {"entity_id": "media_player.tv"}, "data": {"media_content_id": "1", "media_content_type": "channel"}}},
             {"type": "custom:mushroom-chips-card", "chips": [
               {"type": "back"},
               {"type": "entity", "entity": "sensor.aussen", "tap_action": {"action": "navigate", "navigation_path": "wetter"}}]},
             {"type": "custom:mini-graph-card", "entities": [{"entity": "sensor.c"}], "hours_to_show": 48},
             {"type": "picture-entity", "entity": "camera.d"}
           ]}]},
          {"title": "Wetter", "path": "wetter", "cards": [{"type": "weather-forecast", "entity": "weather.home"}]}
        ]}
        """,
    )

    private fun layout(views: List<ViewDef>) = LayoutData(listOf(Page("p", "P", "home", views)))

    @Test
    fun convertsCardsAndCountsWhatIsMissing() {
        val import = HaImport("mobil")
        val views = import.views(dashboard)
        assertEquals(listOf("/mobil/start", "/mobil/wetter"), views.map { it.path })
        assertEquals(mapOf("picture-entity" to 1), import.skipped.toMap())

        // Die Abzeichen stehen als Chips vor den Karten des ersten Abschnitts.
        val section = views[0].sections.single { it.title == "Wohnen" }.cards
        assertEquals("sensor.aussen", (section.first() as Card.Chips).chips.single().entity)
        val living = section.drop(1)
        val light = living[0] as Card.Placed
        assertEquals(6, light.columns)
        assertEquals(listOf("light-brightness"), (light.content as Card.Entity).features)
        val gauge = living[2] as Card.Placed
        assertEquals(listOf(Condition("light.a", "on")), gauge.visibility)
        val button = living[3] as Card.Entity
        assertEquals("", button.entity)
        assertEquals("media_player.tv", button.tap?.target)
        val chips = living[4] as Card.Chips
        assertEquals("/mobil/wetter", chips.chips.single().tap?.path)
        assertEquals(48, (living[5] as Card.History).hours)
    }

    /** Was importiert wird, muss die Konfigurationsdatei auch wieder lesen können. */
    private fun assertSurvivesYaml(views: List<ViewDef>) {
        val text = LayoutFile.encode(layout(views))
        val read = LayoutFile.decode(text).layout
        // Kennungen entstehen beim Lesen neu; der Text selbst muss gleich bleiben.
        assertEquals(text, LayoutFile.encode(read))
    }

    @Test
    fun importedViewsSurviveYaml() = assertSurvivesYaml(HaImport("mobil").views(dashboard))

    /** Nur auf dem eigenen Rechner: HALAUNCHER_DASHBOARD=<Datei mit einer Dashboard-Antwort>. */
    @Test
    fun realDashboardIfGiven() {
        val file = System.getenv("HALAUNCHER_DASHBOARD")?.let(::File) ?: return
        val config = JSONObject(file.readText()).getJSONObject("config")
        val import = HaImport("test")
        val views = import.views(config)
        assertSurvivesYaml(views)
        assertTrue(views.isNotEmpty())
        val cards = layout(views).cards
        println("Ansichten ${views.size}, Karten ${cards.size}: " + cards.groupingBy { it.content.javaClass.simpleName }.eachCount())
        println("Nicht übernommen: ${import.skipped}")
    }
}
